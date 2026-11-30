package com.wanfo.bi.ai;

import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.mapper.*;
import com.wanfo.bi.security.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Owner-scoped declarations only: structural checks cannot certify data cardinality or authorize a join. */
@Service
public class AiRelationshipContracts {
 private final AiRelationshipContractMapper mapper;private final AiQueryPlanner planner;private final BiDatasetTableMapper datasets;
 private final CapabilityProvider caps;private final BiResourceAuthorizer resources;private final CurrentActorProvider actors;private final CredentialCipher cipher;private final AiSecretFilter secrets;
 private final ObjectMapper json=new ObjectMapper();
 public AiRelationshipContracts(AiRelationshipContractMapper mapper,AiQueryPlanner planner,BiDatasetTableMapper datasets,CapabilityProvider caps,BiResourceAuthorizer resources,CurrentActorProvider actors,CredentialCipher cipher,AiSecretFilter secrets){this.mapper=mapper;this.planner=planner;this.datasets=datasets;this.caps=caps;this.resources=resources;this.actors=actors;this.cipher=cipher;this.secrets=secrets;}
 public record Declaration(String title,long leftDatasetId,long rightDatasetId,String leftKey,String rightKey,String leftGrain,String rightGrain,String joinType,String cardinality,String rationale){}
 public record Save(int expectedVersion,boolean confirmed,Declaration declaration){}
 public record Stored(Declaration declaration,String leftDefinition,String rightDefinition){}
 record ObservationContext(BiActor actor,String id,int version,Declaration declaration,String leftDefinition,String rightDefinition){}
 /** Re-read owner/version and both scopes; observations cannot repair stale drafts implicitly. */
 ObservationContext observationContext(String id,int version){
  return context(id,version,null);
 }
 ObservationContext reviewerContext(String id,int version,long owner){return context(id,version,owner);}
 private ObservationContext context(String id,int version,Long owner){
  if(owner==null)check();else checkReviewer();var actor=actors.currentActor();if(owner!=null&&owner.equals(actor.userId()))throw new BiAccessException(403,"提交者不能审核自己的声明");
  var row=mapper.get(id,actor.source(),owner==null?actor.userId():owner);
  if(row==null||row.isEmpty())throw new BiAccessException(404,"契约不存在或无权访问");
  if(version<1||((Number)row.get("version")).intValue()!=version)throw new BiAccessException(409,"契约版本已变化，请刷新");
  var saved=stored(row);var d=saved.declaration();
  if(d.leftDatasetId()!=((Number)row.get("leftId")).longValue()||d.rightDatasetId()!=((Number)row.get("rightId")).longValue())throw new IllegalStateException("契约绑定不可读");
  var left=scope(d.leftDatasetId(),owner!=null,owner!=null);var right=scope(d.rightDatasetId(),owner!=null,owner!=null);validate(d,left,right);
  if(!saved.leftDefinition().equals(left.fingerprint())||!saved.rightDefinition().equals(right.fingerprint()))throw new BiAccessException(409,"契约定义已变化，请编辑并重新核对草稿");
  if(!same(actor,actors.currentActor()))throw new BiAccessException(403,"登录身份已变化");
  return new ObservationContext(actor,id,version,d,left.fingerprint(),right.fingerprint());
 }
 private record Scope(List<Map<String,Object>> fields,String fingerprint){}
 private void check(){caps.require("bi:ai:use");caps.require("bi:ai:manage");}
 private Object stable(Object value){if(value instanceof Map<?,?> map){var sorted=new TreeMap<String,Object>();map.forEach((k,v)->sorted.put(String.valueOf(k),stable(v)));return sorted;}if(value instanceof List<?> list)return list.stream().map(this::stable).toList();return value;}
 private void checkReviewer(){caps.require("bi:ai:use");if(!caps.has("bi:ai:review"))caps.require("bi:ai:manage");}
 private Scope scope(long id,boolean edit){return scope(id,edit,false);}
 private Scope scope(long id,boolean edit,boolean reviewer){if(reviewer)checkReviewer();else check();if(id<1)throw new IllegalArgumentException("请选择有效数据集");resources.require("dataset",id,"view");resources.require("dataset",id,"query");if(edit)resources.require("dataset",id,"edit");var fields=planner.fields(id);var row=datasets.selectById(id);if(row==null)throw new BiAccessException(404,"数据集不存在或无权访问");try{String canonical=json.writeValueAsString(stable(json.readValue(json.writeValueAsString(Map.of("dataset",row,"fields",fields)),Object.class)));return new Scope(fields,HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8))));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("定义校验不可用");}}
 private boolean same(BiActor a,BiActor b){return a.source().equals(b.source())&&a.userId().equals(b.userId());}
 private String type(Scope scope,String name){if(AiSecretFilter.sensitiveName(Objects.toString(name,"")))throw new BiAccessException(403,"契约字段不可用");return scope.fields().stream().filter(f->name!=null&&name.equals(f.get("name"))).map(f->Objects.toString(f.get("type"),"").strip().toUpperCase(Locale.ROOT)).findFirst().orElseThrow(()->new BiAccessException(403,"契约字段不可用"));}
 private String family(String type){if(type.matches("(?:TINYINT|SMALLINT|MEDIUMINT|BIGINT|INT|INTEGER|DECIMAL|NUMERIC|DOUBLE|FLOAT|REAL|NUMBER)(?:\\([^)]*\\))?(?: UNSIGNED)?"))return "NUMBER";if(type.matches("(?:VARCHAR|CHAR|NVARCHAR|NCHAR|TEXT|TINYTEXT|MEDIUMTEXT|LONGTEXT|STRING)(?:\\([^)]*\\))?"))return "TEXT";if(type.equals("DATE"))return "DATE";return "UNSUPPORTED";}
 private Declaration validate(Declaration d,Scope left,Scope right){if(d==null||d.title()==null||d.title().isBlank()||d.title().length()>100||d.leftDatasetId()==d.rightDatasetId()||d.rationale()==null||d.rationale().isBlank()||d.rationale().length()>1000)throw new IllegalArgumentException("请输入100字以内名称、1000字以内粒度说明，并选择两个不同数据集");if(!Set.of("LEFT","INNER").contains(Objects.toString(d.joinType(),""))||!Set.of("ONE_TO_ONE","MANY_TO_ONE").contains(Objects.toString(d.cardinality(),"")))throw new IllegalArgumentException("当前仅登记LEFT/INNER及一对一/多对一声明；多对多或一对多需另行设计预聚合");String l=family(type(left,d.leftKey())),r=family(type(right,d.rightKey()));if(l.equals("UNSUPPORTED")||!l.equals(r))throw new IllegalArgumentException("关联键类型族不兼容或暂不支持；精度、排序规则和值域需另行验证");type(left,d.leftGrain());type(right,d.rightGrain());if(!d.rightKey().equals(d.rightGrain())||d.cardinality().equals("ONE_TO_ONE")&&!d.leftKey().equals(d.leftGrain()))throw new IllegalArgumentException("一侧唯一键必须与该侧声明粒度一致；复合粒度暂不支持");return new Declaration((String)secrets.sanitize(d.title().strip()),d.leftDatasetId(),d.rightDatasetId(),d.leftKey(),d.rightKey(),d.leftGrain(),d.rightGrain(),d.joinType(),d.cardinality(),(String)secrets.sanitize(d.rationale().strip()));}
 private Stored stored(Map<String,Object> row){String payload=(String)row.get("payload");if(payload==null||!payload.startsWith("encgv:"))throw new IllegalStateException("契约内容不可读");return json.readValue(cipher.decrypt(payload),Stored.class);}
 private Map<String,Object> view(Map<String,Object> row,Stored stored,boolean stale){return Map.of("id",row.get("id"),"version",row.get("version"),"declaration",stored.declaration(),"status",stale?"STALE_DEFINITION":"DRAFT","structuralValidation",stale?"RECHECK_REQUIRED":"PASSED","cardinalityVerified",false,"grainVerified",false,"automaticExpansionAllowed",false,"notice","仅为当前账号的契约声明；结构检查不验证数据唯一性、实际基数或业务可加性，不生成联表、不授予其他资产权限。");}
 public List<Map<String,Object>> list(long datasetId){check();var actor=actors.currentActor();var requested=scope(datasetId,false);var checks=new LinkedHashMap<Long,Scope>();checks.put(datasetId,requested);var result=new ArrayList<Map<String,Object>>();for(var row:mapper.list(actor.source(),actor.userId(),datasetId)){try{var saved=stored(row);var d=saved.declaration();var l=scope(d.leftDatasetId(),false);var r=scope(d.rightDatasetId(),false);checks.put(d.leftDatasetId(),l);checks.put(d.rightDatasetId(),r);if(d.leftDatasetId()!=((Number)row.get("leftId")).longValue()||d.rightDatasetId()!=((Number)row.get("rightId")).longValue())throw new IllegalStateException("契约绑定不可读");validate(d,l,r);result.add(view(row,saved,!saved.leftDefinition().equals(l.fingerprint())||!saved.rightDefinition().equals(r.fingerprint())));}catch(BiAccessException denied){if(denied.getCode()!=403&&denied.getCode()!=404)throw denied;}catch(IllegalArgumentException invalid){/* hidden or incompatible stale declarations are not exposed */}}for(var entry:checks.entrySet())if(!entry.getValue().equals(scope(entry.getKey(),false)))throw new BiAccessException(403,"权限或定义已变化，请刷新");if(!same(actor,actors.currentActor()))throw new BiAccessException(403,"权限或定义已变化，请刷新");return List.copyOf(result);}
 @Transactional(rollbackFor=Exception.class,isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
 public Map<String,Object> save(String id,Save command){check();if(command==null||!command.confirmed()||command.declaration()==null)throw new IllegalArgumentException("请确认仅保存未认证的契约草稿");var actor=actors.currentActor();var d=command.declaration();var left=scope(d.leftDatasetId(),true);var right=scope(d.rightDatasetId(),true);d=validate(d,left,right);int version;
 if(id==null){if(command.expectedVersion()!=0)throw new IllegalArgumentException("新草稿版本须为0");if(mapper.list(actor.source(),actor.userId(),d.leftDatasetId()).size()>=50||mapper.list(actor.source(),actor.userId(),d.rightDatasetId()).size()>=50)throw new IllegalArgumentException("每项数据集的个人契约草稿最多50条");version=1;}else{var row=mapper.get(id,actor.source(),actor.userId());if(row==null||row.isEmpty())throw new BiAccessException(404,"契约不存在或无权访问");if(((Number)row.get("leftId")).longValue()!=d.leftDatasetId()||((Number)row.get("rightId")).longValue()!=d.rightDatasetId())throw new IllegalArgumentException("契约两侧资产不可替换，请另建草稿");if(command.expectedVersion()<1||((Number)row.get("version")).intValue()!=command.expectedVersion())throw new BiAccessException(409,"契约版本已变化，请刷新");version=command.expectedVersion()+1;}
 if(!left.equals(scope(d.leftDatasetId(),true))||!right.equals(scope(d.rightDatasetId(),true))||!same(actor,actors.currentActor()))throw new BiAccessException(403,"权限或定义已变化，请重新确认");String payload=cipher.encrypt(json.writeValueAsString(new Stored(d,left.fingerprint(),right.fingerprint())));
 if(id==null){id=UUID.randomUUID().toString();if(mapper.create(id,actor.source(),actor.userId(),d.leftDatasetId(),d.rightDatasetId(),payload)!=1)throw new IllegalStateException("契约保存失败");}else if(mapper.update(id,actor.source(),actor.userId(),command.expectedVersion(),d.leftDatasetId(),d.rightDatasetId(),payload)!=1)throw new BiAccessException(409,"契约版本已变化，请刷新");
 if(!left.equals(scope(d.leftDatasetId(),true))||!right.equals(scope(d.rightDatasetId(),true))||!same(actor,actors.currentActor()))throw new BiAccessException(403,"权限或定义已变化，契约未保存");return Map.of("id",id,"version",version,"status","DRAFT","cardinalityVerified",false,"grainVerified",false,"automaticExpansionAllowed",false);}
}
