package com.wanfo.bi.ai;

import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.mapper.AiRelationshipReviewMapper;
import com.wanfo.bi.security.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.dao.DuplicateKeyException;
import tools.jackson.databind.ObjectMapper;

/** Owner-private review submissions. Immutable observations are not a certification or a grant. */
@Service
public class AiRelationshipReview {
    private final AiRelationshipContracts contracts;
    private final AiRelationshipObservation observations;
    private final AiRelationshipReviewMapper mapper;
    private final CredentialCipher cipher;
    private final AiSecretFilter secrets;
    private final TransactionTemplate writes;
    private final Clock clock;
    private final ObjectMapper json=new ObjectMapper();
    @org.springframework.beans.factory.annotation.Autowired
    public AiRelationshipReview(AiRelationshipContracts contracts,AiRelationshipObservation observations,AiRelationshipReviewMapper mapper,CredentialCipher cipher,AiSecretFilter secrets,PlatformTransactionManager transactions){this(contracts,observations,mapper,cipher,secrets,transactions,Clock.systemUTC());}
    AiRelationshipReview(AiRelationshipContracts contracts,AiRelationshipObservation observations,AiRelationshipReviewMapper mapper,CredentialCipher cipher,AiSecretFilter secrets,PlatformTransactionManager transactions,Clock clock){
        this.contracts=contracts;this.observations=observations;this.mapper=mapper;this.cipher=cipher;this.secrets=secrets;this.clock=clock;
        writes=new TransactionTemplate(transactions);writes.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public record Submit(String requestId,int expectedVersion,boolean confirmed,String note){}
    public record Withdraw(int expectedVersion,boolean confirmed){}
    public record Stored(AiRelationshipContracts.Declaration declaration,Map<String,Object> observation,String proof,String note,String submittedAt,String expiresAt){}
    record Pending(AiRelationshipContracts.ObservationContext context,Stored stored){}
    Pending ownerPending(String contract,String id,int version){
        var context=contracts.observationContext(contract,version);var row=row(id,context.actor());
        if(!exists(row)||!contract.equals(row.get("contractId"))||version!=((Number)row.get("version")).intValue())throw new BiAccessException(404,"提交不存在或无权访问");
        var saved=stored(row);if(((Number)row.get("withdrawn")).intValue()!=0||!clock.instant().isBefore(Instant.parse(saved.expiresAt())))throw new BiAccessException(409,"提交已撤回或过期，请重新提交");
        requireProof(contract,version,saved.proof());return new Pending(context,saved);
    }
    private String uuid(String id){try{if(id==null||!UUID.fromString(id).toString().equals(id))throw new IllegalArgumentException();return id;}catch(IllegalArgumentException invalid){throw new IllegalArgumentException("请提供有效提交编号");}}
    private Stored stored(Map<String,Object> row){String text=Objects.toString(row.get("payload"),"");if(!text.startsWith("encgv:"))throw new IllegalStateException("审核证据不可读");return json.readValue(cipher.decrypt(text),Stored.class);}
    private Map<String,Object> row(String id,BiActor actor){return mapper.get(id,actor.source(),actor.userId());}
    private boolean exists(Map<String,Object> row){return row!=null&&!row.isEmpty();}
    private void requireProof(String contract,int version,String proof){if(!observations.evidenceValid(contract,version,proof))throw new BiAccessException(403,"权限或定义已变化，证据不可用，请重新提交");}
    private Map<String,Object> view(Map<String,Object> row){
        var saved=stored(row);String contract=String.valueOf(row.get("contractId"));int version=((Number)row.get("version")).intValue();
        boolean withdrawn=((Number)row.get("withdrawn")).intValue()!=0;
        String status=withdrawn?"WITHDRAWN":!clock.instant().isBefore(Instant.parse(saved.expiresAt()))?"EXPIRED":"PENDING_REVIEW";
        if(status.equals("PENDING_REVIEW"))try{if(!observations.evidenceValid(contract,version,saved.proof()))status="STALE";}catch(BiAccessException denied){if(!Set.of(403,404,409).contains(denied.getCode()))throw denied;status="STALE";}
        var out=new LinkedHashMap<String,Object>();out.put("id",row.get("id"));out.put("version",version);out.put("status",status);out.put("submittedAt",saved.submittedAt());out.put("expiresAt",saved.expiresAt());
        if(status.equals("PENDING_REVIEW")){out.put("declaration",saved.declaration());out.put("observation",saved.observation());out.put("note",saved.note());}
        out.put("cardinalityVerified",false);out.put("grainVerified",false);out.put("automaticExpansionAllowed",false);
        out.put("notice","此处仅展示当前账号的私有说明和历史计数；独立复核状态另行查询，证据留存本身不代表认证。留存的是提交时分别取数的历史观察，不保证当前数据未变化；一小时后过期。草稿、身份或授权范围变化时隐藏旧证据；撤回追加记录，不覆盖或删除原证据。");return Collections.unmodifiableMap(out);
    }
    public List<Map<String,Object>> list(String contract,int currentVersion){
        var context=contracts.observationContext(contract,currentVersion);var actor=context.actor();String proof=observations.scopeProof(contract,currentVersion);
        var result=new ArrayList<Map<String,Object>>();for(var row:mapper.list(contract,actor.source(),actor.userId()))result.add(view(row));
        requireProof(contract,currentVersion,proof);return List.copyOf(result);
    }
    public Map<String,Object> submit(String contract,Submit command){
        if(command==null||!command.confirmed()||command.note()==null||command.note().isBlank()||command.note().length()>1000)throw new IllegalArgumentException("请确认重新检查并加密留存本次证据，填写1000字以内审核说明");
        String id=uuid(command.requestId());var context=contracts.observationContext(contract,command.expectedVersion());var actor=context.actor();
        String note=(String)secrets.sanitize(command.note().strip());var prior=row(id,actor);
        if(exists(prior))return replay(prior,contract,command.expectedVersion(),note);
        if(mapper.list(contract,actor.source(),actor.userId()).size()>=50)throw new IllegalArgumentException("每份草稿最多保留50条审核提交");
        // Source queries run before the short database write transaction.
        var captured=observations.capture(contract,new AiRelationshipObservation.Request(command.expectedVersion(),true));
        if(!context.equals(contracts.observationContext(contract,command.expectedVersion())))throw new BiAccessException(403,"身份或草稿已变化，请重新核对");
        Instant now=clock.instant();var result=new LinkedHashMap<>(captured.result());result.put("notice","提交时的历史授权范围观察；两侧非同一数据快照，未认证。此份证据加密留存，不自动取数、不发送模型。");
        var saved=new Stored(context.declaration(),Collections.unmodifiableMap(result),captured.proof(),note,now.toString(),now.plusSeconds(3600).toString());
        String payload=cipher.encrypt(json.writeValueAsString(saved));
        try{
            return writes.execute(tx->{
                if(!Integer.valueOf(command.expectedVersion()).equals(mapper.lockContract(contract,actor.source(),actor.userId())))throw new BiAccessException(409,"草稿版本已变化，请重新加载");
                requireProof(contract,command.expectedVersion(),captured.proof());
                var concurrent=row(id,actor);if(exists(concurrent))return replay(concurrent,contract,command.expectedVersion(),note);
                if(mapper.list(contract,actor.source(),actor.userId()).size()>=50)throw new IllegalArgumentException("每份草稿最多保留50条审核提交");
                if(mapper.create(id,actor.source(),actor.userId(),contract,command.expectedVersion(),payload)!=1)throw new IllegalStateException("证据保存失败");
                requireProof(contract,command.expectedVersion(),captured.proof());
                var view=view(Map.of("id",id,"contractId",contract,"version",command.expectedVersion(),"withdrawn",0,"payload",payload));
                requireProof(contract,command.expectedVersion(),captured.proof());return view;
            });
        }catch(DuplicateKeyException conflict){var existing=row(id,actor);if(!exists(existing))throw new BiAccessException(409,"提交编号已使用，请重新加载");return replay(existing,contract,command.expectedVersion(),note);}
    }
    private Map<String,Object> replay(Map<String,Object> row,String contract,int version,String note){
        if(!contract.equals(row.get("contractId"))||version!=((Number)row.get("version")).intValue()||!note.equals(stored(row).note()))throw new BiAccessException(409,"提交编号已绑定其他内容，请加载记录核对");
        String proof=observations.scopeProof(contract,version);var result=view(row);requireProof(contract,version,proof);return result;
    }
    public Map<String,Object> withdraw(String contract,String id,Withdraw command){
        if(command==null||!command.confirmed())throw new IllegalArgumentException("请确认撤回本次待审核提交");uuid(id);
        var context=contracts.observationContext(contract,command.expectedVersion());var actor=context.actor();String proof=observations.scopeProof(contract,command.expectedVersion());
        var original=row(id,actor);if(!exists(original)||!contract.equals(original.get("contractId")))throw new BiAccessException(404,"提交不存在或无权访问");
        if(((Number)original.get("withdrawn")).intValue()!=0){var result=view(original);requireProof(contract,command.expectedVersion(),proof);return result;}
        try{return writes.execute(tx->{if(!Integer.valueOf(((Number)original.get("version")).intValue()).equals(mapper.lockReview(id,actor.source(),actor.userId())))throw new BiAccessException(409,"提交状态已变化，请加载记录核对");requireProof(contract,command.expectedVersion(),proof);if(mapper.withdraw(id,actor.source(),actor.userId())!=1)throw new BiAccessException(409,"提交状态已变化，请加载记录核对");requireProof(contract,command.expectedVersion(),proof);var withdrawn=new HashMap<>(original);withdrawn.put("withdrawn",1);return view(withdrawn);});}
        catch(DuplicateKeyException already){requireProof(contract,command.expectedVersion(),proof);var latest=row(id,actor);if(!exists(latest)||((Number)latest.get("withdrawn")).intValue()==0)throw new BiAccessException(409,"提交状态已变化，请加载记录核对");return view(latest);}
    }
}
