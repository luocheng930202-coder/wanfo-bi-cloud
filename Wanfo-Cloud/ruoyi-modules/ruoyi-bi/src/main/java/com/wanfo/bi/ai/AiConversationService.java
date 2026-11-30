package com.wanfo.bi.ai;



import com.wanfo.bi.mapper.AiConversationMapper;

import com.wanfo.bi.datasource.CredentialCipher;

import com.wanfo.bi.security.*;

import java.util.*;import java.nio.charset.StandardCharsets;import java.security.MessageDigest;

import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;



/** Personal encrypted conversation; every historical asset turn is reauthorized. */

@Service

public class AiConversationService {

 private final AiConversationMapper mapper;private final AiRunService runs;private final AiAssetTools assets;

 private final CredentialCipher cipher;private final CapabilityProvider caps;private final CurrentActorProvider actors;private final AiSecretFilter secrets;

 private AiPersonalContext personal;

 private com.wanfo.bi.mapper.AiPendingPlanMapper pendingPlanRecords;

 @org.springframework.beans.factory.annotation.Autowired public void configurePendingPlanRecords(com.wanfo.bi.mapper.AiPendingPlanMapper records){this.pendingPlanRecords=records;}

 private AiConversationDelivery delivery;

 @org.springframework.beans.factory.annotation.Autowired public void configureDelivery(AiConversationDelivery delivery){this.delivery=delivery;}

 public Map<String,Object> deliveryEvents(String id,String requestId,int after){var a=actor();owned(id,a);return delivery.events(id,requestId,after);}

 public Map<String,Object> cancelDelivery(String id,String requestId){var a=actor();owned(id,a);var state=delivery.cancel(id,requestId);if("RUNNING".equals(state.get("status"))&&Boolean.TRUE.equals(state.get("cancelRequested")))runs.cancel(requestId);return delivery.status(id,requestId);}

 public Map<String,Object> deliveryStatus(String id,String requestId){var current=get(id);if(delivery==null)throw new IllegalStateException("请求记录尚未就绪");var status=new LinkedHashMap<String,Object>(delivery.status(id,requestId));if("CANCELLED".equals(status.get("status")))runs.reconcileCancelled(requestId);if("COMMITTED".equals(status.get("status")))status.put("conversation",get(id));return status;}

 private AiQueryExecution queries;

 private AiPeriodComparison comparisons;

 @org.springframework.beans.factory.annotation.Autowired public void configureComparisons(AiPeriodComparison comparisons){this.comparisons=comparisons;}

 @org.springframework.beans.factory.annotation.Autowired public void configureQueries(AiQueryExecution queries){this.queries=queries;}

 @org.springframework.beans.factory.annotation.Autowired public void configurePersonalContext(AiPersonalContext personal){this.personal=personal;}

 private org.springframework.transaction.support.TransactionTemplate transactions;

 @org.springframework.beans.factory.annotation.Autowired public void configureTransactions(org.springframework.transaction.PlatformTransactionManager manager){this.transactions=new org.springframework.transaction.support.TransactionTemplate(manager);}

 private final ObjectMapper json=new ObjectMapper();

 public record EvidenceRef(String assetType,long assetId,String evidenceHash) {}

 public record Turn(String runId,String assetType,long assetId,String evidenceHash,String question,String answer,boolean simulated,long inputTokens,long outputTokens,List<AiExecutionPlan.Receipt> steps,List<AiPersonalContext.Source> sources,List<EvidenceRef> dependencies,Boolean dependencyTracked,Map<String,Object> artifact) {

  @com.fasterxml.jackson.annotation.JsonCreator public Turn {steps=steps==null?List.of():List.copyOf(steps);sources=sources==null?List.of():List.copyOf(sources);dependencies=dependencies==null?List.of():List.copyOf(dependencies);}

  public Turn(String runId,String assetType,long assetId,String evidenceHash,String question,String answer,boolean simulated,long inputTokens,long outputTokens,List<AiExecutionPlan.Receipt> steps,List<AiPersonalContext.Source> sources,List<EvidenceRef> dependencies,Boolean dependencyTracked){this(runId,assetType,assetId,evidenceHash,question,answer,simulated,inputTokens,outputTokens,steps,sources,dependencies,dependencyTracked,null);}

  public Turn(String runId,String assetType,long assetId,String evidenceHash,String question,String answer,boolean simulated,long inputTokens,long outputTokens,List<AiExecutionPlan.Receipt> steps,List<AiPersonalContext.Source> sources){this(runId,assetType,assetId,evidenceHash,question,answer,simulated,inputTokens,outputTokens,steps,sources,List.of(),false);}

  public Turn(String runId,String assetType,long assetId,String evidenceHash,String question,String answer,boolean simulated,long inputTokens,long outputTokens){this(runId,assetType,assetId,evidenceHash,question,answer,simulated,inputTokens,outputTokens,List.of(),List.of(),List.of(),false);}

 }

 public record State(List<Turn> turns) {}

 private com.wanfo.bi.mapper.AiWorkflowRetentionMapper workflowRecords;

 @org.springframework.beans.factory.annotation.Autowired public void configureWorkflowRecords(com.wanfo.bi.mapper.AiWorkflowRetentionMapper records){this.workflowRecords=records;}

 public record Send(int expectedVersion,AiRunService.Request request) {}

 public AiConversationService(AiConversationMapper mapper,AiRunService runs,AiAssetTools assets,CredentialCipher cipher,CapabilityProvider caps,CurrentActorProvider actors,AiSecretFilter secrets){this.mapper=mapper;this.runs=runs;this.assets=assets;this.cipher=cipher;this.caps=caps;this.actors=actors;this.secrets=secrets;}

 private BiActor actor(){caps.require("bi:ai:use");return actors.currentActor();}

 public List<Map<String,Object>> list(){var a=actor();return mapper.list(a.source(),a.userId());}

 public Map<String,Object> create(){var a=actor();String id=UUID.randomUUID().toString();if(mapper.create(id,a.source(),a.userId(),cipher.encrypt(json.writeValueAsString(new State(List.of()))))!=1)throw new IllegalStateException("会话创建失败");return Map.of("id",id,"version",0,"turns",List.of());}

 private Map<String,Object> owned(String id,BiActor a){var row=mapper.get(id,a.source(),a.userId());if(row==null||row.isEmpty())throw new BiAccessException(404,"会话不存在或无权访问");return row;}

 private State state(Map<String,Object> row){try{if(!(row.get("payload") instanceof String payload)||!payload.startsWith("encgv:"))throw new IllegalStateException();var result=json.readValue(cipher.decrypt((String)row.get("payload")),State.class);if(result.turns()==null||result.turns().size()>20)throw new IllegalStateException();return normalize(result);}catch(Exception e){throw new IllegalStateException("会话暂不可读，请新建会话");}}

 private <T> List<T> merge(List<T> a,List<T> b){var all=new LinkedHashSet<T>(a);all.addAll(b);return List.copyOf(all);}

 private EvidenceRef reference(Turn turn){return new EvidenceRef(turn.assetType(),turn.assetId(),turn.evidenceHash());}

 private State normalize(State input){var out=new ArrayList<Turn>();List<EvidenceRef> preceding=List.of();List<AiPersonalContext.Source> sources=List.of();for(var turn:input.turns()){if(!Boolean.TRUE.equals(turn.dependencyTracked()))turn=new Turn(turn.runId(),turn.assetType(),turn.assetId(),turn.evidenceHash(),turn.question(),turn.answer(),turn.simulated(),turn.inputTokens(),turn.outputTokens(),turn.steps(),merge(turn.sources(),sources),merge(turn.dependencies(),preceding),true,turn.artifact());out.add(turn);preceding=merge(preceding,merge(List.of(reference(turn)),turn.dependencies()));sources=merge(sources,turn.sources());}return new State(List.copyOf(out));}

 private Object canonical(Object value){if(value instanceof Map<?,?> map){var sorted=new TreeMap<String,Object>();for(var e:map.entrySet())sorted.put(String.valueOf(e.getKey()),canonical(e.getValue()));return sorted;}if(value instanceof List<?> list)return list.stream().map(this::canonical).toList();return value;}

 private String hash(Object evidence){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsString(canonical(evidence)).getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException("证据校验失败");}}

 private String currentHash(String type,long id){try{var evidence=assets.evidence(type,id);String current=hash(evidence);if("dataset".equals(type)&&evidence.get("definition") instanceof Map<?,?> metadata&&Integer.valueOf(1).equals(metadata.get("metadataSchemaVersion"))){var legacy=new LinkedHashMap<>(evidence);legacy.remove("definition");return current+":"+hash(legacy);}return current;}catch(BiAccessException e){if(e.getCode()!=403&&e.getCode()!=404)throw e;return "";}catch(IllegalArgumentException e){return "";}}

 private boolean evidenceMatches(String saved,String current){return saved!=null&&saved.matches("[a-f0-9]{64}")&&Arrays.asList(current.split(":" )).contains(saved);}

 private boolean dependenciesAvailable(List<EvidenceRef> dependencies,List<AiPersonalContext.Source> sources,Map<String,String> cache){for(var source:sources){if(personal==null||!"1".equals(cache.computeIfAbsent("personal:"+source.id()+":"+source.version()+":"+source.kind(),ignored->personal.valid(List.of(source))?"1":"0")))return false;}for(var ref:dependencies)if("query".equals(ref.assetType())?queries==null||!queries.conversationProofValid(ref.evidenceHash()):!evidenceMatches(ref.evidenceHash(),cache.computeIfAbsent(ref.assetType()+":"+ref.assetId(),ignored->currentHash(ref.assetType(),ref.assetId()))))return false;return true;}

 private boolean available(Turn turn,Map<String,String> cache){return dependenciesAvailable(merge(List.of(reference(turn)),turn.dependencies()),turn.sources(),cache);}

 private Map<String,Object> view(String id,int version,State state){var turns=new ArrayList<Object>();var cache=new HashMap<String,String>();for(var turn:state.turns()){if(available(turn,cache))turns.add(visibleTurn(turn));else turns.add(Map.of("available",false,"notice","原资料权限或版本已变化，此条消息不可用。"));}var fresh=new HashMap<AiPersonalContext.Source,Boolean>();for(var turn:state.turns())for(var source:turn.sources())if(AiKnowledgeSpaceReferences.isSpaceSource(source))fresh.computeIfAbsent(source,key->personal!=null&&personal.valid(List.of(key)));for(int i=0;i<state.turns().size();i++)if(state.turns().get(i).sources().stream().anyMatch(source->Boolean.FALSE.equals(fresh.get(source))))turns.set(i,Map.of("available",false,"notice","原空间或资料权限已变化，此条消息不可用。"));return Map.of("id",id,"version",version,"turns",turns);}

 private Map<String,Object> publicArtifact(Map<String,Object> artifact){

  if(artifact!=null&&artifact.get("queryPlan")!=null){var withRules=new LinkedHashMap<>(artifact);withRules.put("querySemantics",AiQueryPlanner.semantics());artifact=withRules;}

  if(artifact==null||!"comparison".equals(artifact.get("kind"))||!(artifact.get("comparison") instanceof Map<?,?> comparison)||!(comparison.get("notice") instanceof String notice)||!notice.contains("尚未取数，不调用模型。"))return artifact;

  var meta=new LinkedHashMap<String,Object>();comparison.forEach((key,value)->meta.put(String.valueOf(key),value));meta.put("notice",notice.replace("尚未取数，不调用模型。","本次比较不调用模型。"));var view=new LinkedHashMap<>(artifact);view.put("comparison",meta);return view;

 }

 private Map<String,Object> visibleTurn(Turn turn){var view=new LinkedHashMap<String,Object>(Map.of("available",true,"runId",turn.runId(),"assetType",turn.assetType(),"assetId",turn.assetId(),"question",turn.question(),"answer",turn.answer(),"simulated",turn.simulated(),"inputTokens",turn.inputTokens(),"outputTokens",turn.outputTokens(),"steps",turn.steps()));if(turn.artifact()!=null)view.put("artifact",publicArtifact(turn.artifact()));view.put("sources",turn.sources());view.put("contextReferences",turn.dependencies().stream().filter(ref->!"query".equals(ref.assetType())&&!"personal".equals(ref.assetType())&&!(ref.assetType().equals(turn.assetType())&&ref.assetId()==turn.assetId())).map(ref->Map.of("type",ref.assetType(),"id",ref.assetId(),"href","/bi-admin/asset-evidence/"+ref.assetType()+"/"+ref.assetId())).distinct().toList());return view;}

 public Map<String,Object> get(String id){var a=actor();var row=owned(id,a);return view(id,((Number)row.get("version")).intValue(),state(row));}

 private AiAggregateJoinQueries aggregateJoins;

 @org.springframework.beans.factory.annotation.Autowired public void configureAggregateJoins(AiAggregateJoinQueries queries){this.aggregateJoins=queries;}

 public Map<String,Object> query(String id,int expectedVersion,String ticket,String question){return queryPrepared(id,expectedVersion,ticket,question,AiConversationDelivery.executionId(ticket),()->{});}

 Map<String,Object> queryPrepared(String id,int expectedVersion,String ticket,String question,String fixedId,Runnable commitPlan){

  if(delivery==null)return queryClaimed(id,expectedVersion,ticket,question,null,commitPlan);

  var a=actor();var row=owned(id,a);if(((Number)row.get("version")).intValue()!=expectedVersion)throw new BiAccessException(409,"会话已变化，请检查原请求或刷新，不会重复取数");

  if(question==null||question.isBlank()||question.length()>2000)throw new IllegalArgumentException("问题为1～2000字");

  String requestId=fixedId;delivery.claimOperation(id,requestId,Map.of("operation","query","expectedVersion",expectedVersion,"ticket",ticket,"question",question));

  try{delivery.phase(id,requestId,"querying");return queryClaimed(id,expectedVersion,ticket,question,requestId,commitPlan);}catch(RuntimeException failure){try{delivery.failed(id,requestId);}catch(RuntimeException ignored){}throw failure;}

 }

 private Map<String,Object> queryClaimed(String id,int expectedVersion,String ticket,String question,String requestId,Runnable commitPlan){

  var a=actor();var row=owned(id,a);int version=((Number)row.get("version")).intValue();

  if(version!=expectedVersion)throw new IllegalArgumentException("会话已变化，请刷新后重试");

  if(question==null||question.isBlank()||question.length()>2000)throw new IllegalArgumentException("问题为1～2000字");

  var previous=state(row);if(previous.turns().size()>=20)throw new IllegalArgumentException("本会话已达20轮，请新建会话");

  if(queries==null||transactions==null)throw new IllegalStateException("查询会话组件不可用");

  boolean comparison=AiPeriodComparison.owns(ticket);Map<String,Object> result;List<String> proofs;

  if(ticket.startsWith("aj:")){if(aggregateJoins==null)throw new IllegalStateException("聚合关联组件不可用");var completed=aggregateJoins.complete(new AiAggregateJoinQueries.Execute(ticket.substring(3),true));result=new LinkedHashMap<>(completed.artifact());proofs=completed.proofs();}

  else if(comparison){if(comparisons==null)throw new IllegalStateException("两期比较组件不可用");var completed=comparisons.execute(ticket);result=new LinkedHashMap<>(completed.artifact());proofs=completed.proofs();}

  else{result=new LinkedHashMap<>(queries.execute(ticket));String proof=queries.conversationProof((String)result.get("snapshotId"));result.remove("snapshotId");result.put("queryPlan",json.readValue(proof,AiQueryExecution.ConversationProof.class).request());proofs=List.of(proof);}

  long datasetId=((Number)result.get("datasetId")).longValue();result.put("capturedAt",java.time.Instant.now().toString());

  result.put("notice",("aggregate_join".equals(result.get("kind"))?Objects.toString(result.get("notice"),"")+" ":"")+"这是当时授权查询的历史结果，可能来自缓存；会话恢复会重新校验权限及定义，不自动重新取数。不代表完整业务总额。继续追问时会将可用历史结果提供给所选模型。");

  if(json.writeValueAsString(result).length()>6000)throw new IllegalArgumentException("结果过大，不能存入会话，请缩小查询范围");

  var refs=proofs.stream().map(proof->new EvidenceRef("query",datasetId,proof)).toList();var evidence=assets.evidence("dataset",datasetId);

  if(!dependenciesAvailable(refs,List.of(),new HashMap<>()))throw new BiAccessException(403,"查询权限或定义已变化");

  var turns=new ArrayList<>(previous.turns());turns.add(new Turn(requestId==null?UUID.randomUUID().toString():requestId,"dataset",datasetId,hash(evidence),(String)secrets.sanitize(question),comparison?"已完成两期只读比较。请核对本期、对照期日期及空值/基数说明；不会把前几名相加作为总额。":"已完成只读查询，返回"+result.get("rowCount")+"行。图表与表格使用同一批返回值，请查看引用证据。",false,0,0,List.of(new AiExecutionPlan.Receipt("EXECUTE_AUTHORIZED_QUERY","SUCCEEDED",0)),List.of(),refs,true,Collections.unmodifiableMap(result)));

  String payload=json.writeValueAsString(new State(turns));if(payload.length()>131072)throw new IllegalArgumentException("会话内容过长，请新建会话");String encrypted=cipher.encrypt(payload);

  if(delivery!=null&&requestId!=null)delivery.phase(id,requestId,"saving");

  transactions.executeWithoutResult(status->{if(!dependenciesAvailable(refs,List.of(),new HashMap<>()))throw new BiAccessException(403,"查询权限或定义已变化");if(mapper.save(id,a.source(),a.userId(),version,encrypted)!=1)throw new IllegalStateException("会话发生并行更新或已删除，请刷新核对，不会自动重试查询");commitPlan.run();if(delivery!=null&&requestId!=null)delivery.committed(id,requestId);});

  return view(id,version+1,new State(turns));

 }

 private AiCheckpointProtection enterpriseOperations;

 @org.springframework.beans.factory.annotation.Autowired public void configureEnterpriseOperations(AiCheckpointProtection value){enterpriseOperations=value;}

 public Map<String,Object> delete(String id){var a=actor();owned(id,a);return transactions.execute(tx->{if(enterpriseOperations!=null)enterpriseOperations.beforeConversationDelete(a.source(),a.userId(),id);boolean deleted=mapper.delete(id,a.source(),a.userId())==1;if(deleted&&pendingPlanRecords!=null)pendingPlanRecords.erase(a.source(),a.userId(),id);if(deleted&&workflowRecords!=null)workflowRecords.erase(a.source(),a.userId(),id);return Map.of("deleted",deleted);});}

 public Map<String,Object> send(String id,Send command){return sendWithEvents(id,command,phase->{});}

 public Map<String,Object> sendWithEvents(String id,Send command,java.util.function.Consumer<String> events){

  if(delivery==null)return sendClaimed(id,command,events);

  if(command==null||command.request()==null)throw new IllegalArgumentException("缺少会话消息");

  var a=actor();var row=owned(id,a);if(((Number)row.get("version")).intValue()!=command.expectedVersion())throw new BiAccessException(409,"会话已变化，请检查上次请求或刷新，不会重复执行");

  delivery.claim(id,command);

  try{return sendClaimed(id,command,phase->{delivery.phase(id,command.request().id(),phase);events.accept(phase);});}

  catch(RuntimeException error){try{delivery.failed(id,command.request().id());}catch(RuntimeException ignored){}throw error;}

 }

 private Map<String,Object> sendClaimed(String id,Send command,java.util.function.Consumer<String> events){var a=actor();if(command==null||command.request()==null)throw new IllegalArgumentException("缺少会话消息");var row=owned(id,a);int version=((Number)row.get("version")).intValue();if(version!=command.expectedVersion())throw new IllegalArgumentException("会话已变化，请刷新后重试");var state=state(row);events.accept("accepted");if(state.turns().size()>=20)throw new IllegalArgumentException("本会话已达20轮，请新建会话");var request=command.request();if(request.assetType()==null&&(request.metricId()==null||request.metricId()<1))throw new IllegalArgumentException("请选择有效资产");String type=request.assetType()==null?"metric":request.assetType();if(request.assetType()!=null&&(request.assetId()==null||request.assetId()<1))throw new IllegalArgumentException("资产ID无效");long assetId=request.assetType()==null?request.metricId():request.assetId();var normalized=new AiRunService.Request(request.id(),request.providerId(),request.question(),Long.valueOf(0),type,assetId,request.useKnowledge(),request.useMemory(),request.useSharedKnowledge(),request.knowledgeSpaceId());

  var contextDependencies=new ArrayList<EvidenceRef>();var contextSources=new ArrayList<AiPersonalContext.Source>();StringBuilder context=new StringBuilder();var cache=new HashMap<String,String>();var previous=state.turns();for(int historyIndex=previous.size()-1;historyIndex>=Math.max(0,previous.size()-4);historyIndex--){var turn=previous.get(historyIndex);if((request.knowledgeSpaceId()==null||"personal".equals(turn.assetType())&&turn.sources().stream().anyMatch(source->Objects.equals(AiKnowledgeSpaceReferences.spaceId(source.id()),request.knowledgeSpaceId())))&&available(turn,cache)&&turn.sources().stream().allMatch(source->source.kind().equals("shared")?AiKnowledgeSpaceReferences.historyAllowed(source,request.knowledgeSpaceId(),Boolean.TRUE.equals(request.useSharedKnowledge())):source.kind().equals("knowledge")?Boolean.TRUE.equals(request.useKnowledge()):Boolean.TRUE.equals(request.useMemory()))){String piece="用户："+turn.question()+"\n助手："+turn.answer()+(turn.artifact()==null?"":"\n授权查询快照（历史结果，不代表当前实时数据）："+json.writeValueAsString(publicArtifact(turn.artifact())))+"\n";if(context.length()+piece.length()<=10000){context.insert(0,piece);contextDependencies.add(reference(turn));contextDependencies.addAll(turn.dependencies());contextSources.addAll(turn.sources());}}}

  if(transactions==null)throw new IllegalStateException("会话事务组件不可用");

  var saved=new java.util.concurrent.atomic.AtomicReference<Map<String,Object>>();events.accept("context_ready");events.accept("answering");

  var answer=runs.executeWithContext(normalized,context.toString(),events,(value,commitAudit)->{

   if(!dependenciesAvailable(contextDependencies,contextSources,new HashMap<>()))throw new BiAccessException(403,"历史来源权限或版本已变化，回答不可用");events.accept("saving");

   var turns=new ArrayList<>(previous);turns.add(new Turn(value.id(),type,assetId,hash(value.evidence()),(String)secrets.sanitize(request.question()),(String)secrets.sanitize(value.text()),value.simulated(),value.inputTokens(),value.outputTokens(),value.steps(),merge(value.sources(),contextSources),merge(contextDependencies,List.of()),true));

   String payload=json.writeValueAsString(new State(turns));if(payload.length()>131072)throw new IllegalStateException("会话内容过长，请新建会话");String encrypted=cipher.encrypt(payload);

   transactions.executeWithoutResult(status->{if(mapper.save(id,a.source(),a.userId(),version,encrypted)!=1)throw new IllegalStateException("会话发生并行更新或已删除，请刷新后重试；回答未保存");if(request.knowledgeSpaceId()!=null&&!dependenciesAvailable(contextDependencies,merge(value.sources(),contextSources),new HashMap<>()))throw new BiAccessException(403,"空间或历史来源已变化，回答未保存");if(delivery!=null)delivery.committed(id,request.id());commitAudit.run();});

   var display=view(id,version+1,new State(turns));var shown=(List<?>)display.get("turns");if(shown.isEmpty()||!Boolean.TRUE.equals(((Map<?,?>)shown.get(shown.size()-1)).get("available")))throw new BiAccessException(403,"资产权限或证据已变化，回答不再可用");saved.set(display);

  });if(saved.get()==null)throw new IllegalStateException("会话消息未提交");return Map.of("conversation",saved.get(),"answer",answer);

 }

}

