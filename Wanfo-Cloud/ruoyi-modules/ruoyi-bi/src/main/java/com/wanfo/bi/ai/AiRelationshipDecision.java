package com.wanfo.bi.ai;

import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.mapper.*;
import com.wanfo.bi.security.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.dao.DuplicateKeyException;
import tools.jackson.databind.ObjectMapper;

/** Independent, actor-scoped opinions. Owner evidence and reviewer data never cross account boundaries. */
@Service
public class AiRelationshipDecision {
 private final AiRelationshipReview reviews;private final AiRelationshipContracts contracts;private final AiRelationshipObservation observations;
 private final AiRelationshipDecisionMapper mapper;private final AiRelationshipReviewMapper evidence;
 private final CurrentActorProvider actors;private final CapabilityProvider caps;private final CredentialCipher cipher;private final AiSecretFilter secrets;
 private final TransactionTemplate writes;private final Clock clock;private final ObjectMapper json=new ObjectMapper();
 @org.springframework.beans.factory.annotation.Autowired
 public AiRelationshipDecision(AiRelationshipReview reviews,AiRelationshipContracts contracts,AiRelationshipObservation observations,AiRelationshipDecisionMapper mapper,AiRelationshipReviewMapper evidence,CurrentActorProvider actors,CapabilityProvider caps,CredentialCipher cipher,AiSecretFilter secrets,PlatformTransactionManager transactions){this(reviews,contracts,observations,mapper,evidence,actors,caps,cipher,secrets,transactions,Clock.systemUTC());}
 AiRelationshipDecision(AiRelationshipReview reviews,AiRelationshipContracts contracts,AiRelationshipObservation observations,AiRelationshipDecisionMapper mapper,AiRelationshipReviewMapper evidence,CurrentActorProvider actors,CapabilityProvider caps,CredentialCipher cipher,AiSecretFilter secrets,PlatformTransactionManager transactions,Clock clock){this.reviews=reviews;this.contracts=contracts;this.observations=observations;this.mapper=mapper;this.evidence=evidence;this.actors=actors;this.caps=caps;this.cipher=cipher;this.secrets=secrets;this.clock=clock;writes=new TransactionTemplate(transactions);writes.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);}
 public record Assign(int expectedVersion,long reviewerId,boolean confirmed){}
 public record Decide(String outcome,String note,boolean confirmed){}
 public record Decision(String reviewId,String source,long reviewerId,String outcome,String note,String proof,Map<String,Object> observation,String decidedAt){}
 private record Scope(BiActor actor,String id,long owner,String contract,int version,AiRelationshipContracts.ObservationContext context,String proof,String expiresAt){}
 private BiActor actor(){return actor(false);}
 private BiActor actor(boolean reviewer){caps.require("bi:ai:use");if(!reviewer||!caps.has("bi:ai:review"))caps.require("bi:ai:manage");return actors.currentActor();}
 private boolean exists(Map<String,Object> value){return value!=null&&!value.isEmpty();}
 public List<Map<String,Object>> candidates(String query){var actor=actor();if(query==null||query.isBlank()||query.length()>100)throw new IllegalArgumentException("请输入100字以内的审核人名称");return mapper.candidates(actor.source(),actor.userId(),query.strip());}
 public Map<String,Object> assign(String contract,String id,Assign command){
  var actor=actor();if(command==null||!command.confirmed()||command.reviewerId()<1)throw new IllegalArgumentException("请明确确认指派审核人");
  if(actor.userId()==command.reviewerId())throw new BiAccessException(403,"提交者不能审核自己的声明");
  if(mapper.userExists(actor.source(),command.reviewerId())!=1)throw new IllegalArgumentException("请选择当前账号来源下的用户");
  var pending=reviews.ownerPending(contract,id,command.expectedVersion());if(!actor.equals(pending.context().actor()))throw new BiAccessException(403,"登录身份已变化");
  try{return writes.execute(tx->{
   if(!Integer.valueOf(command.expectedVersion()).equals(evidence.lockReview(id,actor.source(),actor.userId())))throw new BiAccessException(409,"提交状态已变化");
   reviews.ownerPending(contract,id,command.expectedVersion());var prior=mapper.owned(id,actor.source(),actor.userId());
   if(exists(prior)){if(((Number)prior.get("reviewerId")).longValue()!=command.reviewerId())throw new BiAccessException(409,"该提交已指派其他审核人，请另建提交");}
   else if(mapper.assign(id,actor.source(),actor.userId(),command.reviewerId(),contract,command.expectedVersion())!=1)throw new IllegalStateException("指派未完成");
   if(!pending.equals(reviews.ownerPending(contract,id,command.expectedVersion())))throw new BiAccessException(403,"权限或声明已变化");
   return Map.<String,Object>of("id",id,"reviewerId",command.reviewerId(),"status","ASSIGNED","notice","仅指派本次声明复核，不授予数据、功能或编辑权限；不向审核人提供提交者的私有说明和历史计数。");
  });}catch(DuplicateKeyException conflict){throw new BiAccessException(409,"指派状态已变化，请重新加载");}
 }
 private Scope scope(String id){
  var actor=actor(true);var assignment=mapper.assigned(id,actor.source(),actor.userId());if(!exists(assignment))throw new BiAccessException(404,"审核任务不存在或无权访问");
  long owner=((Number)assignment.get("ownerId")).longValue();if(owner==actor.userId())throw new BiAccessException(403,"提交者不能审核自己的声明");
  String contract=(String)assignment.get("contractId");int version=((Number)assignment.get("version")).intValue();
  var row=evidence.get(id,actor.source(),owner);if(!exists(row)||!contract.equals(row.get("contractId"))||version!=((Number)row.get("version")).intValue())throw new BiAccessException(404,"审核任务不存在或无权访问");
  String encrypted=Objects.toString(row.get("payload"),"");if(!encrypted.startsWith("encgv:"))throw new IllegalStateException("审核任务不可读");
  var saved=json.readValue(cipher.decrypt(encrypted),AiRelationshipReview.Stored.class);
  if(((Number)row.get("withdrawn")).intValue()!=0||!clock.instant().isBefore(Instant.parse(saved.expiresAt())))throw new BiAccessException(409,"提交已撤回或过期");
  var context=contracts.reviewerContext(contract,version,owner);if(!actor.equals(context.actor())||!saved.declaration().equals(context.declaration()))throw new BiAccessException(403,"声明或身份已变化");
  return new Scope(actor,id,owner,contract,version,context,observations.reviewerProof(contract,version,owner),saved.expiresAt());
 }
 private void requireSame(Scope before){if(!before.equals(scope(before.id())))throw new BiAccessException(403,"审核范围、声明或身份已变化，请重新加载");}
 private Map<String,Object> technical(AiRelationshipContracts.Declaration d){return Map.of("leftDatasetId",d.leftDatasetId(),"rightDatasetId",d.rightDatasetId(),"leftKey",d.leftKey(),"rightKey",d.rightKey(),"leftGrain",d.leftGrain(),"rightGrain",d.rightGrain(),"joinType",d.joinType(),"cardinality",d.cardinality());}
 private Decision decision(Map<String,Object> row){String text=Objects.toString(row.get("decisionPayload"),"");if(!text.startsWith("encgv:"))throw new IllegalStateException("审核决定不可读");var saved=json.readValue(cipher.decrypt(text),Decision.class);if(!saved.reviewId().equals(row.get("id"))||!saved.source().equals(row.get("source"))||saved.reviewerId()!=((Number)row.get("reviewerId")).longValue()||!saved.outcome().equals(row.get("outcome")))throw new IllegalStateException("审核决定绑定无效");return saved;}
 public Map<String,Object> detail(String id){
  var before=scope(id);var assignment=mapper.assigned(id,before.actor().source(),before.actor().userId());
  var out=new LinkedHashMap<String,Object>();out.put("id",id);out.put("contractId",before.contract());out.put("version",before.version());out.put("declaration",technical(before.context().declaration()));out.put("expiresAt",before.expiresAt());
  out.put("status","ASSIGNED");if(assignment.get("outcome")!=null){var saved=decision(assignment);boolean valid=observations.reviewerProofValid(before.contract(),before.version(),before.owner(),saved.proof());out.put("status",valid?saved.outcome():"STALE_DECISION");if(valid){out.put("note",saved.note());out.put("decidedAt",saved.decidedAt());}}
  out.put("cardinalityVerified",false);out.put("grainVerified",false);out.put("automaticExpansionAllowed",false);out.put("notice","仅展示本账号有权编辑和查询的技术声明；不包含提交者的私有说明或历史计数。复核通过会在本账号授权范围重新取数，只形成历史审核意见，不认证全局唯一性、业务粒度或关联基数，不执行联表。");requireSame(before);return Collections.unmodifiableMap(out);
 }
 public List<Map<String,Object>> inbox(){var actor=actor(true);var out=new ArrayList<Map<String,Object>>();var scopes=new ArrayList<Scope>();for(var row:mapper.inbox(actor.source(),actor.userId()))try{String id=(String)row.get("id");var before=scope(id);out.add(detail(id));scopes.add(before);}catch(BiAccessException denied){if(!Set.of(403,404,409).contains(denied.getCode()))throw denied;}for(var scope:scopes)requireSame(scope);if(!actor.equals(actor(true)))throw new BiAccessException(403,"登录身份已变化");return List.copyOf(out);}
 public Map<String,Object> decide(String id,Decide command){
  if(command==null||!command.confirmed()||!Set.of("APPROVE_DECLARATION","REQUEST_CHANGES","REJECT").contains(Objects.toString(command.outcome(),""))||command.note()==null||command.note().isBlank()||command.note().length()>1000)throw new IllegalArgumentException("请确认复核意见并填写1000字以内说明");
  var before=scope(id);String note=(String)secrets.sanitize(command.note().strip());var existing=mapper.assigned(id,before.actor().source(),before.actor().userId());
  if(existing.get("outcome")!=null)return replay(id,existing,command.outcome(),note);
  Map<String,Object> observed=Map.of();String proof=before.proof();
  if(command.outcome().equals("APPROVE_DECLARATION")){
   var captured=observations.reviewerCapture(before.contract(),before.version(),before.owner());observed=captured.result();proof=captured.proof();
   if(!proof.equals(before.proof()))throw new BiAccessException(403,"复核范围已变化，请重新加载");
   if(!unique(observed.get("right"))||before.context().declaration().cardinality().equals("ONE_TO_ONE")&&!unique(observed.get("left")))throw new IllegalArgumentException("要求唯一的一侧存在空键、重复或可见范围为空，不能复核通过；可退回修改或拒绝");
  }
  requireSame(before);var saved=new Decision(id,before.actor().source(),before.actor().userId(),command.outcome(),note,proof,observed,clock.instant().toString());String payload=cipher.encrypt(json.writeValueAsString(saved));
  try{return writes.execute(tx->{
   if(!Integer.valueOf(before.version()).equals(evidence.lockReview(id,before.actor().source(),before.owner())))throw new BiAccessException(409,"提交状态已变化");requireSame(before);
   var concurrent=mapper.assigned(id,before.actor().source(),before.actor().userId());if(concurrent.get("outcome")!=null)return replay(id,concurrent,command.outcome(),note);
   if(mapper.decide(id,before.actor().source(),before.actor().userId(),command.outcome(),payload)!=1)throw new IllegalStateException("审核意见保存失败");requireSame(before);
   return Map.<String,Object>of("id",id,"status",command.outcome(),"decidedAt",saved.decidedAt(),"cardinalityVerified",false,"grainVerified",false,"automaticExpansionAllowed",false);
  });}catch(DuplicateKeyException conflict){throw new BiAccessException(409,"已存在审核意见，请重新加载");}
 }
 private Map<String,Object> replay(String id,Map<String,Object> row,String outcome,String note){var saved=decision(row);if(!saved.outcome().equals(outcome)||!saved.note().equals(note))throw new BiAccessException(409,"审核意见不可覆盖，请新建提交复核");return detail(id);}
 private boolean unique(Object value){return value instanceof Map<?,?> row&&"0".equals(row.get("nullKeyRows"))&&"0".equals(row.get("duplicateExcessRows"))&&row.get("visibleRows") instanceof String text&&text.matches("[1-9][0-9]*");}
 public Map<String,Object> ownerStatus(String contract,String id,int version){
  var pending=reviews.ownerPending(contract,id,version);var actor=pending.context().actor();var assignment=mapper.owned(id,actor.source(),actor.userId());
  var out=new LinkedHashMap<String,Object>();out.put("id",id);out.put("status",!exists(assignment)?"NOT_ASSIGNED":assignment.get("outcome")==null?"ASSIGNED":assignment.get("outcome"));if(exists(assignment))out.put("reviewerId",assignment.get("reviewerId"));
  if(exists(assignment)&&assignment.get("outcome")!=null){var saved=decision(assignment);out.put("status",saved.outcome());out.put("decidedAt",saved.decidedAt());}
  out.put("notice","仅为本次声明的历史复核状态，不包含审核人的私有意见说明、计数或范围证明；不代表审核人当前权限或数据未变化，不是认证或联表许可。");out.put("cardinalityVerified",false);out.put("grainVerified",false);out.put("automaticExpansionAllowed",false);
  if(!pending.equals(reviews.ownerPending(contract,id,version)))throw new BiAccessException(403,"证据已失效");return Collections.unmodifiableMap(out);
 }
}
