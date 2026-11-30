package com.wanfo.bi.ai;

import com.wanfo.bi.security.*;
import com.wanfo.bi.service.ChartQueryService;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Ephemeral aggregate observations, scoped to the current actor. No samples, certification or persistence. */
@Service
public class AiRelationshipObservation {
    private final AiRelationshipContracts contracts;
    private final ChartQueryService queries;
    private final DatasetDataPolicy policies;
    private final ObjectMapper json=new ObjectMapper();
    private final Semaphore slots=new Semaphore(2);
    public AiRelationshipObservation(AiRelationshipContracts contracts,ChartQueryService queries,DatasetDataPolicy policies){
        this.contracts=contracts;this.queries=queries;this.policies=policies;
    }
    public record Request(int expectedVersion,boolean confirmed){}
    private record State(AiRelationshipContracts.ObservationContext contract,String leftPolicy,String rightPolicy,String leftSql,String rightSql,Long owner){}
    private Object stable(Object value){
        if(value instanceof Map<?,?> map){var out=new TreeMap<String,Object>();map.forEach((k,v)->out.put(String.valueOf(k),stable(v)));return out;}
        if(value instanceof Collection<?> values){var out=values.stream().map(this::stable).toList();return value instanceof Set<?>?out.stream().sorted(Comparator.comparing(json::writeValueAsString)).toList():out;}
        return value;
    }
    private String policy(long id){
        var p=policies.resolve(id);var allowed=new TreeMap<String,Object>();p.allowedValues().forEach((k,v)->allowed.put(k,new TreeSet<>(v)));
        return json.writeValueAsString(stable(Map.of("rows",p.rows(),"denied",p.denied(),"masked",p.masked(),"allowed",allowed)));
    }
    private State state(String id,int version){
        return state(id,version,null);
    }
    private State state(String id,int version,Long owner){
        var c=owner==null?contracts.observationContext(id,version):contracts.reviewerContext(id,version,owner);var d=c.declaration();
        return new State(c,policy(d.leftDatasetId()),policy(d.rightDatasetId()),
            queries.compileOnly(ChartQueryService.keyStatisticsModel(d.leftDatasetId(),d.leftKey())),
            queries.compileOnly(ChartQueryService.keyStatisticsModel(d.rightDatasetId(),d.rightKey())),owner);
    }
    private void requireSame(State original){if(!original.equals(state(original.contract().id(),original.contract().version(),original.owner())))throw new BiAccessException(403,"权限、定义或契约已变化，检查结果不可用，请重新核对");}
    record Evidence(Map<String,Object> result,String proof){}
    private String signature(State state){
        var c=state.contract();var a=c.actor();
        var identity=Arrays.asList(a.source(),a.userId(),a.username(),a.organizationId(),new TreeSet<>(a.roleIds()));
        var content=Map.of("contract",c.id(),"version",c.version(),"declaration",c.declaration(),"left",c.leftDefinition(),"right",c.rightDefinition(),"actor",identity,"leftPolicy",state.leftPolicy(),"rightPolicy",state.rightPolicy(),"sql",List.of(state.leftSql(),state.rightSql()));
        var bound=new LinkedHashMap<String,Object>(content);if(state.owner()!=null)bound.put("owner",state.owner());
        String canonical=json.writeValueAsString(stable(json.readValue(json.writeValueAsString(bound),Object.class)));
        try{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("证据校验不可用");}
    }
    boolean evidenceValid(String id,int version,String proof){return proof!=null&&proof.equals(signature(state(id,version)));}
    String scopeProof(String id,int version){return signature(state(id,version));}
    String reviewerProof(String id,int version,long owner){return signature(state(id,version,owner));}
    boolean reviewerProofValid(String id,int version,long owner,String proof){return proof!=null&&proof.equals(reviewerProof(id,version,owner));}
    Evidence reviewerCapture(String id,int version,long owner){return capture(id,new Request(version,true),owner);}
    public Map<String,Object> observe(String id,Request request){return capture(id,request).result();}
    Evidence capture(String id,Request request){
        return capture(id,request,null);
    }
    private Evidence capture(String id,Request request,Long owner){
        if(request==null||!request.confirmed())throw new IllegalArgumentException("请确认对两侧当前授权范围各执行一次只读汇总检查");
        if(!slots.tryAcquire())throw new IllegalStateException("检查繁忙，请稍后重试");
        try{
            var before=state(id,request.expectedVersion(),owner);requireSame(before);var d=before.contract().declaration();
            var left=side(d.leftDatasetId(),d.leftKey());requireSame(before);
            var right=side(d.rightDatasetId(),d.rightKey());requireSame(before);
            var result=Map.<String,Object>of("contractId",id,"version",request.expectedVersion(),"left",left,"right",right,
                "cardinalityVerified",false,"grainVerified",false,"automaticExpansionAllowed",false,
                "notice","仅观察当前账号在各数据集查询结果中的可见行，已应用原行列权限；两侧分别取数，不是同一数据库快照。检查绕过查询结果缓存，但外部数据源本身可能为快照。重复超额行数=非空键行数−不同非空键数，不是重复键组数。空范围不证明唯一性；非空键未见重复不代表全局唯一、非空约束、业务粒度或关联基数已认证。仅当前页面展示，不发送模型、不保存观察记录、不执行跨资产联表。");
            return new Evidence(result,signature(before));
        }catch(BiAccessException denied){throw denied;}
        catch(Exception failure){throw new IllegalStateException("关联键检查未完成，未返回部分结果；请检查数据源或重新核对草稿");}
        finally{slots.release();}
    }
    private Map<String,Object> side(long dataset,String key) throws Exception{
        String started=Instant.now().toString();var raw=queries.keyStatistics(dataset,key);
        var out=new LinkedHashMap<String,Object>(decode(raw));out.put("datasetId",dataset);out.put("field",key);
        out.put("reference","/bi-admin/asset-evidence/dataset/"+dataset);out.put("startedAt",started);out.put("completedAt",Instant.now().toString());return Collections.unmodifiableMap(out);
    }
    static Map<String,Object> decode(Map<String,Object> raw){
        if(raw==null||!List.of("total_count","non_null_count","distinct_count").equals(raw.get("columns"))||!(raw.get("rows") instanceof List<?> rows)||rows.size()!=1||!(rows.get(0) instanceof Map<?,?> row))throw new IllegalStateException("检查结果格式无效");
        var total=count(row.get("total_count"));var nonNull=count(row.get("non_null_count"));var distinct=count(row.get("distinct_count"));
        if(nonNull.compareTo(total)>0||distinct.compareTo(nonNull)>0||nonNull.signum()>0&&distinct.signum()==0)throw new IllegalStateException("检查计数不一致");
        var excess=nonNull.subtract(distinct);
        return Map.of("visibleRows",total.toString(),"nullKeyRows",total.subtract(nonNull).toString(),"nonNullKeyRows",nonNull.toString(),
            "distinctNonNullKeys",distinct.toString(),"duplicateExcessRows",excess.toString(),
            "status",total.signum()==0?"EMPTY_SCOPE":excess.signum()>0?"DUPLICATES_FOUND":nonNull.signum()==0?"NO_NON_NULL_KEYS":"NO_DUPLICATES_IN_VISIBLE_NON_NULL_KEYS");
    }
    private static BigInteger count(Object value){
        if(!(value instanceof Number)||value instanceof Double||value instanceof Float)throw new IllegalStateException("检查计数无效");
        try{var n=new BigDecimal(value.toString()).toBigIntegerExact();if(n.signum()<0)throw new ArithmeticException();return n;}
        catch(ArithmeticException|NumberFormatException invalid){throw new IllegalStateException("检查计数无效");}
    }
}
