package com.wanfo.bi.ai;

import com.wanfo.bi.mapper.*;
import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.security.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import java.util.*;
import java.util.concurrent.*;
import tools.jackson.databind.ObjectMapper;

/** Server-controlled read-only evidence plan; no model-selected SQL or identity. */
@Service
public class AiRunService {
 private final AiProviderMapper providers; private final AiRunMapper runs;
 private final AiAssetTools assets; private final AiReadTools tools; private final AiModelClient client; private final CredentialCipher cipher;
 private final CapabilityProvider caps; private final CurrentActorProvider actors; private final AiSecretFilter secrets;
 private AiPersonalContext personal;
 private AiConversationDelivery delivery;
 @org.springframework.beans.factory.annotation.Autowired public void configureDelivery(AiConversationDelivery delivery){this.delivery=delivery;}
 private AiKnowledgeEvidence shared;
 private AiKnowledgeSpaceEvidence spaces;
 @org.springframework.beans.factory.annotation.Autowired(required=false) public void configureSpaces(AiKnowledgeSpaceEvidence spaces){this.spaces=spaces;}
 @org.springframework.beans.factory.annotation.Autowired(required=false) public void configureSharedKnowledge(AiKnowledgeEvidence shared){this.shared=shared;}
 @org.springframework.beans.factory.annotation.Autowired public void configurePersonalContext(AiPersonalContext personal){this.personal=personal;}
 private final boolean enabled; private final Semaphore slots=new Semaphore(2);
 private final ConcurrentMap<String,Active> active=new ConcurrentHashMap<>();
 private static final class Active {
  final BiActor actor; final Thread thread; volatile boolean cancelled;volatile boolean created;
  Active(BiActor actor) {this.actor=actor;this.thread=Thread.currentThread();}
 }
 public record Request(String id,long providerId,String question,Long metricId,String assetType,Long assetId,Boolean useKnowledge,Boolean useMemory,Boolean useSharedKnowledge,String knowledgeSpaceId) {
  @com.fasterxml.jackson.annotation.JsonCreator public Request {}
  public Request(String id,long providerId,String question,Long metricId,String assetType,Long assetId,Boolean useKnowledge,Boolean useMemory,Boolean useSharedKnowledge){this(id,providerId,question,metricId,assetType,assetId,useKnowledge,useMemory,useSharedKnowledge,null);}
  public Request(String id,long providerId,String question,Long metricId,String assetType,Long assetId,Boolean useKnowledge,Boolean useMemory){this(id,providerId,question,metricId,assetType,assetId,useKnowledge,useMemory,false);}
  public Request(String id,long providerId,String question,long metricId,String assetType,Long assetId){this(id,providerId,question,Long.valueOf(metricId),assetType,assetId,false,false);}
  public Request(String id,long providerId,String question,long metricId){this(id,providerId,question,metricId,null,null);}
 }
 public record Answer(String id,String text,boolean simulated,Object evidence,long inputTokens,long outputTokens,List<AiExecutionPlan.Receipt> steps,List<AiPersonalContext.Source> sources) {
  public Answer(String id,String text,boolean simulated,Object evidence,long inputTokens,long outputTokens,List<AiExecutionPlan.Receipt> steps){this(id,text,simulated,evidence,inputTokens,outputTokens,steps,List.of());}
  public Answer(String id,String text,boolean simulated,Object evidence,long inputTokens,long outputTokens){this(id,text,simulated,evidence,inputTokens,outputTokens,List.of(),List.of());}
 }
 public AiRunService(AiProviderMapper providers,AiRunMapper runs,AiReadTools tools,AiModelClient client,
 CredentialCipher cipher,CapabilityProvider caps,CurrentActorProvider actors,AiSecretFilter secrets,AiAssetTools assets,
 @Value("${bi.ai.enabled:false}") boolean enabled) {
  this.providers=providers;this.runs=runs;this.tools=tools;this.client=client;this.cipher=cipher;
  this.caps=caps;this.actors=actors;this.secrets=secrets;this.enabled=enabled;this.assets=assets;
 }
 private Object evidence(Request request){return request.assetType()==null?tools.execute(new AiReadTools.Request("getMetricDefinition",null,request.metricId())):assets.evidence(request.assetType(),request.assetId());}
 private BiActor actor() {caps.require("bi:ai:use");return actors.currentActor();}
 private boolean same(BiActor a,BiActor b) {return Objects.equals(a.source(),b.source())&&Objects.equals(a.userId(),b.userId());}
 public void reconcileCancelled(String id){var a=actor();runs.reconcileCancelled(id,a.source(),a.userId());}
 public List<Map<String,Object>> history() {var a=actor();runs.expire(a.source(),a.userId());return runs.list(a.source(),a.userId());}
 public Map<String,Object> providers() {
  actor(); if(!enabled) throw new BiAccessException(403,"AI业务尚未启用");
  return Map.of("providers",providers.list().stream().filter(r->Boolean.TRUE.equals(r.get("enabled")) || r.get("enabled") instanceof Number n && n.intValue()==1)
   .map(r->Map.of("id",r.get("id"),"name",r.get("name"),"model",r.get("model"),"protocol",r.get("protocol"))).toList());
 }
 public Map<String,Object> cancel(String id) {
  var a=actor();var task=active.get(id);
  if(task==null)return Map.of("cancelled",runs.requestCancel(id,a.source(),a.userId())==1||runs.cancellationRequested(id,a.source(),a.userId())>0);
  if(!same(task.actor,a))return Map.of("cancelled",false);
  synchronized(task) {if(active.get(id)!=task)return Map.of("cancelled",false);runs.requestCancel(id,a.source(),a.userId());if(!task.cancelled){task.cancelled=true;task.thread.interrupt();}}
  return Map.of("cancelled",true);
 }
 @FunctionalInterface interface Completion {void complete(Answer answer,Runnable commitAudit);}
 public Answer execute(Request request) {return executeWithContext(request,"");}
 Answer executeWithContext(Request request,String context) {return executeWithContext(request,context,phase->{});}
 Answer executeWithContext(Request request,String context,java.util.function.Consumer<String> events) {return executeWithEvidence(request,context,events,()->evidence(request));}
 Answer executeWithContext(Request request,String context,java.util.function.Consumer<String> events,Completion completion){return executeWithEvidence(request,context,events,()->evidence(request),completion);}
 Answer executeWithEvidence(Request request,String context,java.util.function.Consumer<String> events,java.util.function.Supplier<Object> evidenceSource) {return executeWithEvidence(request,context,events,evidenceSource,(answer,commit)->commit.run());}
 private Answer executeWithEvidence(Request request,String context,java.util.function.Consumer<String> events,java.util.function.Supplier<Object> evidenceSource,Completion completion) {
  var a=actor();if(!enabled)throw new BiAccessException(403,"AI业务尚未启用");
  if(request==null || request.question()==null || request.question().isBlank() || request.question().length()>2000 || (request.assetType()==null?(request.metricId()==null||request.metricId()<1):request.assetId()==null||request.assetId()<1))
   throw new IllegalArgumentException("请输入2000字以内的问题并选择资产");
  if(request.knowledgeSpaceId()!=null){AiKnowledgeSpaceReferences.requireId(request.knowledgeSpaceId());if(!Boolean.TRUE.equals(request.useSharedKnowledge())||!"personal".equals(request.assetType())||!Long.valueOf(1).equals(request.assetId()))throw new IllegalArgumentException("空间解释需显式开启共享知识并使用知识对话模式，不执行资产取数");if(spaces==null)throw new IllegalStateException("空间对话尚未就绪");}
  try {if(!UUID.fromString(request.id()).toString().equals(request.id()))throw new IllegalArgumentException();}
  catch(Exception e){throw new IllegalArgumentException("运行ID必须为标准UUID");}
  if(!slots.tryAcquire())throw new IllegalStateException("AI服务繁忙，请稍后重试");
  var task=new Active(a);boolean created=false;long start=System.nanoTime();
  try {
   if(active.putIfAbsent(request.id(),task)!=null)throw new IllegalArgumentException("运行ID已存在");
   var row=providers.find(request.providerId());if(row==null)throw new IllegalArgumentException("模型配置不存在");
   var config=new AiProviderConfig(request.providerId(),(String)row.get("name"),(String)row.get("protocol"),(String)row.get("endpoint"),(String)row.get("model"),
    Boolean.TRUE.equals(row.get("enabled")) || row.get("enabled") instanceof Number n && n.intValue()==1,
    ((Number)row.get("timeoutSeconds")).intValue(),((Number)row.get("maxOutputTokens")).intValue(),((Number)row.get("version")).intValue());
   config.validated();if(!config.enabled())throw new IllegalArgumentException("模型配置未启用");
   var plan=new AiExecutionPlan(()->{if(delivery!=null&&delivery.modelCancelled(request.id()))task.cancelled=true;if(task.created&&runs.cancellationRequested(request.id(),a.source(),a.userId())>0)task.cancelled=true;if(task.cancelled)throw new IllegalStateException("已取消");caps.require("bi:ai:use");if(!same(a,actors.currentActor()))throw new BiAccessException(403,"执行身份已变化");});
   events.accept("reading_evidence");
   Object evidence=plan.execute(AiExecutionPlan.Step.READ_AUTHORIZED_EVIDENCE,()->secrets.sanitize(evidenceSource.get()));
   String question=(String)secrets.sanitize(request.question());
   if(personal==null&&(Boolean.TRUE.equals(request.useKnowledge())||Boolean.TRUE.equals(request.useMemory())))throw new IllegalStateException("个人资料功能尚不可用");
   var bundle=personal==null?new AiPersonalContext.Bundle("",List.of()):personal.retrieve(question,Boolean.TRUE.equals(request.useKnowledge()),Boolean.TRUE.equals(request.useMemory()));
   if(request.knowledgeSpaceId()!=null){var extra=spaces.conversation(request.knowledgeSpaceId(),question);var sources=new ArrayList<>(bundle.sources());sources.addAll(extra.sources());bundle=new AiPersonalContext.Bundle(bundle.text()+extra.text(),List.copyOf(sources),bundle.conflict()||extra.conflict());}
   else if(Boolean.TRUE.equals(request.useSharedKnowledge())){if(shared==null)throw new IllegalStateException("共享知识尚不可用");var extra=shared.retrieve(request.assetType()==null?"metric":request.assetType(),request.assetId()==null?(request.metricId()==null?0:request.metricId()):request.assetId(),question);var sources=new ArrayList<>(bundle.sources());sources.addAll(extra.sources());bundle=new AiPersonalContext.Bundle(bundle.text()+extra.text(),List.copyOf(sources),bundle.conflict()||extra.conflict());}
   final var finalBundle=bundle;
   if(context==null || context.length()>12000)throw new IllegalArgumentException("会话上下文过长");
   String prompt=AiKnowledgePrompt.build("personal".equals(request.assetType()),question,Objects.toString(secrets.sanitize(context),""),finalBundle,evidence);
   if(runs.create(request.id(),a.source(),a.userId(),config.id(),config.version())!=1)throw new IllegalStateException("运行记录创建失败");created=true;task.created=true;
   synchronized(task){if(task.cancelled)throw new IllegalStateException("已取消");}
   String encrypted=(String)row.get("keyCipher");
   if(runs.phase(request.id(),"generating_answer")!=1)throw new IllegalStateException("运行状态已变化");
   events.accept("generating_answer");
   var result=plan.execute(AiExecutionPlan.Step.GENERATE_ANSWER,()->finalBundle.conflict()?new AiModelClient.Result("系统校验提示：知识资料对同一标题或术语存在不同表述，当前不能将其合并成确定口径。请核对引用资料的适用范围、版本和内容后再提问。本次澄清未调用模型。",0,0,"MOCK".equals(config.protocol())):client.complete(config,encrypted==null?null:cipher.decrypt(encrypted),prompt));
   // Recheck resource rights and version after the external round trip.
   if(runs.phase(request.id(),"rechecking_evidence")!=1)throw new IllegalStateException("运行状态已变化");
   events.accept("rechecking_evidence");
   Object current=plan.execute(AiExecutionPlan.Step.RECHECK_AUTHORIZED_EVIDENCE,()->secrets.sanitize(evidenceSource.get()));
   if(!evidence.equals(current))throw new IllegalArgumentException("资产权限或版本已变化，请重新提问");
   var latest=providers.find(request.providerId());
   if(latest==null || ((Number)latest.get("version")).intValue()!=config.version()
     || !(Boolean.TRUE.equals(latest.get("enabled")) || latest.get("enabled") instanceof Number n && n.intValue()==1))
    throw new IllegalArgumentException("模型配置已变化，请重新提问");
   String text=(String)secrets.sanitize(result.text());
   if(request.knowledgeSpaceId()!=null)for(var source:finalBundle.sources())if(AiKnowledgeSpaceReferences.isSpaceSource(source)&&!spaces.valid(source))throw new BiAccessException(403,"空间、成员或文档权限已变化，回答不可用");
   if(personal!=null&&!personal.valid(finalBundle.sources()))throw new BiAccessException(403,"个人资料权限或版本已变化");
   var completedSteps=plan.completed();
   synchronized(task){
    if(task.cancelled)throw new IllegalStateException("已取消");
    var answer=new Answer(request.id(),text,result.simulated(),evidence,result.inputTokens(),result.outputTokens(),completedSteps,finalBundle.sources());
    var committed=new java.util.concurrent.atomic.AtomicBoolean();completion.complete(answer,()->{if(runs.finish(request.id(),"SUCCEEDED",result.simulated(),Math.max(0,result.inputTokens()),Math.max(0,result.outputTokens()),(System.nanoTime()-start)/1000000)!=1)throw new IllegalStateException("运行状态已变化，回答不再可用");committed.set(true);});
    if(!committed.get())throw new IllegalStateException("运行状态未提交，回答不可用");
    active.remove(request.id(),task);
    return answer;
   }
  } catch(RuntimeException e) {
   // JDBC cleanup must run with the cancellation interrupt cleared.
   if(task.cancelled||Thread.currentThread().isInterrupted()){task.cancelled=true;Thread.interrupted();}
   if(created&&runs.cancellationRequested(request.id(),a.source(),a.userId())>0)task.cancelled=true;
   if(task.cancelled)Thread.interrupted();
   if(created)runs.finish(request.id(),task.cancelled?"CANCELLED":"FAILED",false,0,0,(System.nanoTime()-start)/1000000);
   if(task.cancelled)throw new IllegalStateException("AI请求已取消");
   // Never expose upstream payloads, database errors or credential material.
   if(e instanceof BiAccessException)throw e;
   if(e instanceof AiModelClient.Failure failure)throw new IllegalStateException("AI请求失败（"+failure.code()+"），请检查模型连接或稍后重试");
   throw new IllegalStateException("AI请求未完成，请检查模型状态、指标权限或稍后重试");
  } finally {active.remove(request.id(),task);slots.release();if(task.cancelled)Thread.interrupted();}
 }
}
