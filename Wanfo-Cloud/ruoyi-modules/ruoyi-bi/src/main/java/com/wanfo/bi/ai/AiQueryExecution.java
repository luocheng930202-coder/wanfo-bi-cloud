package com.wanfo.bi.ai;

import com.wanfo.bi.domain.query.QueryModel;
import com.wanfo.bi.mapper.BiDatasetTableMapper;
import com.wanfo.bi.security.*;
import com.wanfo.bi.service.ChartQueryService;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import tools.jackson.databind.ObjectMapper;

/** Actor-bound preview tickets and short-lived query snapshots; explanations are explicit. */
@Service
public class AiQueryExecution {
 private final AiQueryPlanner planner;private final ChartQueryService queries;private final DatasetDataPolicy policies;
 private final BiDatasetTableMapper datasets;private final CurrentActorProvider actors;private final LongSupplier clock;
 private final ObjectMapper json=new ObjectMapper();private final Map<String,Ticket> tickets=new ConcurrentHashMap<>();
 private AiRunService runs;
 @org.springframework.beans.factory.annotation.Autowired public void configureRuns(AiRunService runs){this.runs=runs;}
 private com.wanfo.bi.service.MetricDefinitionService metrics;private CapabilityProvider caps;private BiResourceAuthorizer resources;
 @org.springframework.beans.factory.annotation.Autowired public void configureMetrics(com.wanfo.bi.service.MetricDefinitionService metrics,CapabilityProvider caps,BiResourceAuthorizer resources){this.metrics=metrics;this.caps=caps;this.resources=resources;}
 private final Map<String,Result> results=new ConcurrentHashMap<>();
 private record Result(BiActor actor,Ticket ticket,Map<String,Object> data,long expires){}
 public record Explain(String id,long providerId,String question){}
 private final Semaphore slots=new Semaphore(2);
 private record Snapshot(String definition,String policy,String fields,String sql){}
 private record Ticket(BiActor actor,AiQueryPlanner.Request request,Snapshot snapshot,long expires,Long metricId){Ticket(BiActor actor,AiQueryPlanner.Request request,Snapshot snapshot,long expires){this(actor,request,snapshot,expires,null);}}
 public record MetricPlan(String dimension,Integer limit,List<AiQueryPlanner.Filter> filters){
  @com.fasterxml.jackson.annotation.JsonCreator public MetricPlan {filters=filters==null?List.of():List.copyOf(filters);}
  public MetricPlan(String dimension,Integer limit){this(dimension,limit,List.of());}
 }
 @org.springframework.beans.factory.annotation.Autowired
 public AiQueryExecution(AiQueryPlanner planner,ChartQueryService queries,DatasetDataPolicy policies,BiDatasetTableMapper datasets,CurrentActorProvider actors){this(planner,queries,policies,datasets,actors,System::nanoTime);}
 AiQueryExecution(AiQueryPlanner planner,ChartQueryService queries,DatasetDataPolicy policies,BiDatasetTableMapper datasets,CurrentActorProvider actors,LongSupplier clock){this.planner=planner;this.queries=queries;this.policies=policies;this.datasets=datasets;this.actors=actors;this.clock=clock;}
 private boolean same(BiActor a,BiActor b){return a.source().equals(b.source())&&a.userId().equals(b.userId());}
 private QueryModel model(AiQueryPlanner.Request r){return AiQueryPlanner.model(r);}
 @SuppressWarnings("unchecked")
 private Map<String,Object> relationshipAssessment(Snapshot state,Long metricId){var raw=json.readTree(state.definition());String definition=metricId==null?state.definition():json.writeValueAsString(raw.path("dataset"));return AiDatasetRelations.inspect(json.readValue(definition,com.wanfo.bi.domain.BiDatasetTableDO.class),json.readValue(state.fields(),List.class));}
 private Object stableValue(Object value){if(value instanceof Map<?,?> map){var out=new TreeMap<String,Object>();map.forEach((key,item)->out.put(String.valueOf(key),stableValue(item)));return out;}if(value instanceof List<?> list)return list.stream().map(this::stableValue).toList();return value;}
 private String stableJson(Object value){return stableJsonText(json.writeValueAsString(value));}
 private String stableJsonText(String text){return json.writeValueAsString(stableValue(json.readValue(text,Object.class)));}
 private String policySnapshot(long id){var scope=policies.resolve(id);var values=new TreeMap<String,Object>();scope.allowedValues().forEach((field,allowed)->values.put(field,new TreeSet<>(allowed)));return stableJson(Map.of("rows",scope.rows(),"denied",new TreeSet<>(scope.denied()),"masked",new TreeSet<>(scope.masked()),"allowedValues",values));}
 private Snapshot snapshot(AiQueryPlanner.Request r){try{return new Snapshot(stableJson(datasets.selectById(r.datasetId())),policySnapshot(r.datasetId()),stableJson(planner.fields(r.datasetId())),queries.compileOnly(model(r)));}catch(BiAccessException denied){throw denied;}catch(RuntimeException failure){throw new IllegalStateException("计划状态不可用，请重新校验");}}
 private Map<String,Object> metricContext(long id){if(metrics==null)throw new IllegalStateException("指标查询不可用");caps.require("bi:ai:use");caps.require("bi:metric:query");resources.require("metric",id,"view");resources.require("metric",id,"query");var context=metrics.consumerContext(id);if(!"published".equals(context.get("publishStatus"))||!"atomic".equals(context.get("kind")))throw new IllegalArgumentException("当前仅支持已发布原子指标的受控取数");return context;}
 public Map<String,Object> metricOptions(long id){var c=metricContext(id);var fields=planner.fields(((Number)c.get("datasetId")).longValue());var visible=fields.stream().map(f->f.get("name")).toList();var out=new LinkedHashMap<String,Object>();for(String key:List.of("id","name","publishedVersion","allowedDimensions","grain","unit","pinNote"))if(c.get(key)!=null)out.put(key,c.get(key));if(c.get("allowedDimensions") instanceof List<?> dims)out.put("allowedDimensions",dims.stream().filter(visible::contains).toList());out.put("filterFields",fields);return out;}
 private Snapshot snapshot(AiQueryPlanner.Request request,Long metricId){var base=snapshot(request);if(metricId==null)return base;return new Snapshot(stableJson(Map.of("dataset",json.readValue(base.definition(),Object.class),"metric",metricContext(metricId))),base.policy(),base.fields(),base.sql());}
 public synchronized Map<String,Object> prepareMetric(long id,MetricPlan command){
  var actor=actors.currentActor();var context=metricContext(id);if(command==null)throw new IllegalArgumentException("缺少指标计划");String dimension=command.dimension();int limit=command.limit()==null?100:command.limit();if(dimension!=null&&!dimension.isBlank()&&(!(context.get("allowedDimensions") instanceof List<?> allowed)||!allowed.contains(dimension)))throw new IllegalArgumentException("维度不在已发布指标允许范围内");
  if(!(context.get("measure") instanceof com.wanfo.bi.service.MetricDefinitionService.MeasureSpec measure))throw new IllegalArgumentException("指标口径不可用");
  var request=new AiQueryPlanner.Request(((Number)context.get("datasetId")).longValue(),dimension,measure.field(),measure.agg(),limit,command.filters());var plan=new LinkedHashMap<>(planner.plan(request));var state=snapshot(request,id);plan.put("relationshipAssessment",relationshipAssessment(state,id));if(!same(actor,actors.currentActor())||!json.writeValueAsString(context).equals(json.writeValueAsString(metricContext(id))))throw new BiAccessException(403,"指标口径已变化，请重新校验");
  tickets.entrySet().removeIf(e->clock.getAsLong()>=e.getValue().expires());if(tickets.size()>=100)throw new IllegalStateException("待执行计划较多，请稍后重试");String ticket=UUID.randomUUID().toString();tickets.put(ticket,new Ticket(actor,request,state,clock.getAsLong()+120_000_000_000L,id));plan.put("ticket",ticket);plan.put("executionRequestId",AiConversationDelivery.executionId(ticket));plan.put("metricId",id);plan.put("publishedVersion",context.get("publishedVersion"));plan.put("notice",AiQueryPlanner.filterNotice(request)+"已按冻结的已发布指标口径规划，固定筛选由指标服务注入，不能用原始字段聚合替代。确认后取数。");return plan;
 }
 public synchronized Map<String,Object> prepare(AiQueryPlanner.Request request){
  var actor=actors.currentActor();var plan=new LinkedHashMap<>(planner.plan(request));
  tickets.entrySet().removeIf(e->clock.getAsLong()>=e.getValue().expires());if(tickets.size()>=100)throw new IllegalStateException("待执行计划较多，请稍后重试");
  var state=snapshot(request);plan.put("relationshipAssessment",relationshipAssessment(state,null));if(!same(actor,actors.currentActor()))throw new BiAccessException(403,"登录身份已变化");
  String id=UUID.randomUUID().toString();tickets.put(id,new Ticket(actor,request,state,clock.getAsLong()+120_000_000_000L));plan.put("ticket",id);plan.put("executionRequestId",AiConversationDelivery.executionId(id));plan.put("expiresInSeconds",120);return plan;
 }
 public record PreparedPlan(AiQueryPlanner.Request request,String definition,String policy,String fields,String sql,Long metricId){public PreparedPlan(AiQueryPlanner.Request request,String definition,String policy,String fields,String sql){this(request,definition,policy,fields,sql,null);}}
 private PreparedPlan prepared(Ticket ticket){var s=ticket.snapshot();return new PreparedPlan(ticket.request(),s.definition(),s.policy(),s.fields(),s.sql(),ticket.metricId());}
 PreparedPlan takeCheckpoint(String id){var actor=actors.currentActor();var ticket=tickets.get(id);if(ticket==null||!same(actor,ticket.actor())||clock.getAsLong()>=ticket.expires())throw new BiAccessException(404,"计划不存在或不支持持久恢复");previewCheckpoint(prepared(ticket));if(!tickets.remove(id,ticket))throw new BiAccessException(409,"计划已变化");return prepared(ticket);}
 Map<String,Object> previewCheckpoint(PreparedPlan saved){if(saved==null||saved.request()==null)throw new IllegalArgumentException("计划内容无效");var actor=actors.currentActor();var out=new LinkedHashMap<String,Object>(planner.plan(saved.request()));var current=snapshot(saved.request(),saved.metricId());var expected=new Snapshot(saved.definition(),saved.policy(),saved.fields(),saved.sql());if(!expected.equals(current)||!same(actor,actors.currentActor()))throw new BiAccessException(403,"计划权限、字段或定义已变化，请重新规划");out.put("relationshipAssessment",relationshipAssessment(current,saved.metricId()));if(saved.metricId()!=null){var context=metricContext(saved.metricId());out.put("metricId",saved.metricId());out.put("publishedVersion",context.get("publishedVersion"));}if(!expected.equals(snapshot(saved.request(),saved.metricId())))throw new BiAccessException(403,"计划来源已变化");return out;}
 String resumeCheckpoint(PreparedPlan saved){previewCheckpoint(saved);var out=saved.metricId()==null?prepare(saved.request()):prepareMetric(saved.metricId(),new MetricPlan(saved.request().dimension(),saved.request().limit(),saved.request().filters()));String id=(String)out.get("ticket");var ticket=tickets.get(id);if(ticket==null||!prepared(ticket).equals(saved)){tickets.remove(id);throw new BiAccessException(403,"计划来源已变化");}return id;}
 public Map<String,Object> execute(String id){
  var actor=actors.currentActor();var ticket=tickets.get(id);
  if(ticket==null||!same(actor,ticket.actor())||clock.getAsLong()>=ticket.expires())throw new BiAccessException(404,"计划不存在或已失效，请重新校验");
  if(!slots.tryAcquire())throw new IllegalStateException("查询繁忙，请稍后重试");
  try{
   if(!tickets.remove(id,ticket))throw new BiAccessException(409,"计划已执行，请重新校验");
   planner.plan(ticket.request());if(!ticket.snapshot().equals(snapshot(ticket.request(),ticket.metricId())))throw new BiAccessException(403,"权限或数据集定义已变化，请重新校验");
   Map<String,Object> result;if(ticket.metricId()==null)result=queries.query(model(ticket.request()));else{var dimensions=ticket.request().dimension()==null||ticket.request().dimension().isBlank()?List.<QueryModel.Dimension>of():List.of(new QueryModel.Dimension(ticket.request().dimension(),"group_value"));result=metrics.dataPage(ticket.metricId(),1,ticket.request().limit(),100,15,new com.wanfo.bi.service.MetricDefinitionService.MetricQueryRequest(dimensions,new ArrayList<>(model(ticket.request()).getFilters()),ticket.request().limit(),15));var rawColumns=(List<?>)result.get("columns");if(rawColumns==null||rawColumns.size()!=(dimensions.isEmpty()?1:2))throw new IllegalStateException("指标结果列无效");var measureColumns=rawColumns.stream().filter(c->!"group_value".equals(c)).toList();if(measureColumns.size()!=1)throw new IllegalStateException("指标结果列无效");Object valueColumn=measureColumns.get(0);var mapped=new ArrayList<Map<String,Object>>();for(Object row:(List<?>)result.get("rows")){var original=(Map<?,?>)row;if(!original.containsKey(valueColumn)||!dimensions.isEmpty()&&!original.containsKey("group_value"))throw new IllegalStateException("指标结果缺少字段");var normalized=new LinkedHashMap<String,Object>();if(!dimensions.isEmpty())normalized.put("group_value",original.get("group_value"));normalized.put("measure_value",original.get(valueColumn));mapped.add(normalized);}result=Map.of("columns",dimensions.isEmpty()?List.of("measure_value"):List.of("group_value","measure_value"),"rows",mapped);}
   if(!same(actor,actors.currentActor())||!ticket.snapshot().equals(snapshot(ticket.request(),ticket.metricId())))throw new BiAccessException(403,"权限或数据集定义已变化，结果不可用");
   var columns=AiQueryPlanner.columns(ticket.request());
   if(!columns.equals(result.get("columns"))||!(result.get("rows") instanceof List<?> raw)||raw.size()>ticket.request().limit())throw new IllegalStateException("查询结果格式无效");
   var rows=new ArrayList<Map<String,Object>>();for(Object value:raw){if(!(value instanceof Map<?,?> row))throw new IllegalStateException("查询结果格式无效");var safe=new LinkedHashMap<String,Object>();for(var column:columns){if(!row.containsKey(column))throw new IllegalStateException("查询结果缺少字段");Object cell=row.get(column);if(cell!=null&&!(cell instanceof String||cell instanceof Number||cell instanceof Boolean||cell instanceof java.util.Date||cell instanceof java.time.temporal.TemporalAccessor))throw new IllegalStateException("查询单元格类型无效");if(cell instanceof java.math.BigDecimal decimal&&decimal.stripTrailingZeros().precision()>15)cell=decimal.toPlainString();else if(cell instanceof java.math.BigInteger integer&&integer.abs().compareTo(java.math.BigInteger.valueOf(9007199254740991L))>0)cell=integer.toString();else if(cell instanceof Long integer&&(integer>9007199254740991L||integer< -9007199254740991L))cell=integer.toString();safe.put(column,cell);}rows.add(Collections.unmodifiableMap(safe));}
   if(json.writeValueAsString(rows).length()>524288)throw new IllegalStateException("查询结果过大，请缩小范围");
   String snapshotId=UUID.randomUUID().toString();var data=Map.<String,Object>of("snapshotId",snapshotId,"datasetId",ticket.request().datasetId(),"columns",columns,"rows",List.copyOf(rows),"rowCount",rows.size(),"limitReached",rows.size()>=ticket.request().limit(),"reference",ticket.metricId()==null?"/bi-admin/asset-evidence/dataset/"+ticket.request().datasetId():"/bi-admin/asset-evidence/metric/"+ticket.metricId(),"notice","本次授权查询结果，仅在当前页面显示；可能来自系统缓存。行数上限及关联粒度会影响解释，默认不发送模型、不保存到会话；可在五分钟内主动请求模型解释当前快照。");
   if(ticket.request().multi()){var labeled=new LinkedHashMap<String,Object>(data);var labels=new LinkedHashMap<String,String>();for(int i=0;i<ticket.request().dimensions().size();i++)labels.put(AiQueryPlanner.dimensionAlias(ticket.request(),i),ticket.request().dimensions().get(i));for(int i=0;i<ticket.request().measures().size();i++){var spec=ticket.request().measures().get(i);labels.put(AiQueryPlanner.measureAlias(ticket.request(),i),spec.aggregation()+" "+spec.field());}labeled.put("columnLabels",labels);data=Collections.unmodifiableMap(labeled);}
   var enriched=new LinkedHashMap<String,Object>(data);enriched.put("relationshipAssessment",relationshipAssessment(ticket.snapshot(),ticket.metricId()));data=Collections.unmodifiableMap(enriched);
   remember(snapshotId,new Result(actor,ticket,data,clock.getAsLong()+300_000_000_000L));return data;
  }catch(BiAccessException denied){throw denied;}catch(Exception failure){throw new IllegalStateException("查询未完成，请检查权限、数据源或重新校验计划");}finally{slots.release();}
 }

 private synchronized void remember(String id,Result result){results.entrySet().removeIf(e->clock.getAsLong()>=e.getValue().expires());if(results.size()>=20)results.entrySet().stream().min(Comparator.comparingLong(e->e.getValue().expires())).ifPresent(e->results.remove(e.getKey(),e.getValue()));results.put(id,result);}
 /** Stored only inside the owner-encrypted conversation, never accepted from an HTTP client. */
 public record AssociationProof(String id,int version,String context){}
 private String associationContext(AiRelationshipContracts.ObservationContext c){var a=c.actor();return stableJson(Map.of("id",c.id(),"version",c.version(),"declaration",c.declaration(),"left",c.leftDefinition(),"right",c.rightDefinition(),"actor",Arrays.asList(a.source(),a.userId(),a.organizationId(),new TreeSet<>(a.roleIds()))));}

 private AiRelationshipContracts associationContracts;
 @org.springframework.beans.factory.annotation.Autowired public void configureAssociationContracts(AiRelationshipContracts contracts){this.associationContracts=contracts;}
 public record ConversationProof(AiQueryPlanner.Request request,String definition,String policy,String fields,String sql,Long metricId,AssociationProof association){public ConversationProof(AiQueryPlanner.Request request,String definition,String policy,String fields,String sql,Long metricId){this(request,definition,policy,fields,sql,metricId,null);}}
 String associatedConversationProof(String snapshotId,String id,int version){
  if(associationContracts==null)throw new IllegalStateException("关联声明组件不可用");
  var context=associationContracts.observationContext(id,version);var proof=json.readValue(conversationProof(snapshotId),ConversationProof.class);
  return json.writeValueAsString(new ConversationProof(proof.request(),proof.definition(),proof.policy(),proof.fields(),proof.sql(),proof.metricId(),new AssociationProof(id,version,associationContext(context))));
 }
 String conversationProof(String snapshotId){
  var result=results.get(snapshotId);if(result==null)throw new BiAccessException(404,"结果已失效，请重新取数");requireSnapshot(result);
  var s=result.ticket().snapshot();return json.writeValueAsString(new ConversationProof(result.ticket().request(),s.definition(),s.policy(),s.fields(),s.sql(),result.ticket().metricId()));
 }
 boolean conversationProofValid(String proof){
  try{var p=json.readValue(proof,ConversationProof.class);if(p.association()!=null){var a=p.association();if(associationContracts==null||!a.context().equals(associationContext(associationContracts.observationContext(a.id(),a.version()))))return false;}planner.plan(p.request());return new Snapshot(stableJsonText(p.definition()),stableJsonText(p.policy()),stableJsonText(p.fields()),p.sql()).equals(snapshot(p.request(),p.metricId()));}
  catch(BiAccessException denied){if(denied.getCode()!=403&&denied.getCode()!=404&&denied.getCode()!=409)throw denied;return false;}
  catch(RuntimeException invalid){return false;}
 }
 private void requireSnapshot(Result result){if(!same(actors.currentActor(),result.actor())||clock.getAsLong()>=result.expires()||!result.ticket().snapshot().equals(snapshot(result.ticket().request(),result.ticket().metricId())))throw new BiAccessException(403,"快照权限、定义或有效期已变化，请重新取数");}
 static Map<String,Object> statistics(List<?> rows){java.math.BigDecimal sum=java.math.BigDecimal.ZERO,min=null,max=null;int count=0;for(Object raw:rows){if(raw instanceof Map<?,?> row&&row.get("measure_value")!=null){Object value=row.get("measure_value");if(!(value instanceof Number||value instanceof String text&&text.matches("[+-]?[0-9]+(?:\\.[0-9]+)?(?:[Ee][+-]?[0-9]+)?")))continue;try{var number=new java.math.BigDecimal(value.toString());sum=sum.add(number);min=min==null?number:min.min(number);max=max==null?number:max.max(number);count++;}catch(NumberFormatException unsupported){}}}var out=new LinkedHashMap<String,Object>();out.put("returnedRows",rows.size());out.put("numericValues",count);if(count>0){out.put("sumOfReturnedValues",sum.toPlainString());out.put("minimumReturnedValue",min.toPlainString());out.put("maximumReturnedValue",max.toPlainString());}out.put("notice","仅对返回行中的分析值统计，不代表完整业务总额或原始记录数量，聚合值不可重复解释为原始业务口径。");return out;}
 public AiRunService.Answer explain(String snapshotId,Explain command){
  var actor=actors.currentActor();var result=results.get(snapshotId);if(result==null||!same(actor,result.actor()))throw new BiAccessException(404,"快照不存在或无权访问");
  if(command==null||command.question()==null||command.question().isBlank()||command.question().length()>500)throw new IllegalArgumentException("追问为1～500字");
  requireSnapshot(result);if(json.writeValueAsString(result.data()).length()>10000)throw new IllegalArgumentException("快照过大，请缩小查询范围后再解释");if(runs==null)throw new IllegalStateException("解释服务不可用");
  long datasetId=result.ticket().request().datasetId();var reference=Map.of("type","dataset","id",datasetId,"name","查询数据集 #"+datasetId,"href","/bi-admin/asset-evidence/dataset/"+datasetId);
  var evidence=new LinkedHashMap<String,Object>(Map.of("assetType","dataset","assetId",datasetId,"references",List.of(reference),"querySnapshot",result.data(),"queryPlan",result.ticket().request(),"statistics",result.ticket().request().multi()?Map.of("notice","多度量仅依据各列及其原聚合口径解释，不跨度量求和"):statistics((List<?>)result.data().get("rows"))));if(result.ticket().metricId()!=null){long metricId=result.ticket().metricId();evidence.put("publishedMetric",metricOptions(metricId));evidence.put("references",List.of(reference,Map.of("type","metric","id",metricId,"name","已发布指标 #"+metricId,"href","/bi-admin/asset-evidence/metric/"+metricId)));}
  evidence.put("querySemantics",AiQueryPlanner.semantics());
  var request=new AiRunService.Request(command.id(),command.providerId(),"解释当前授权快照，引用snapshotId。只依据证据及返回值统计，不编造额外数据、完整总额或原因。问题："+command.question(),0,"dataset",datasetId);
  var answer=runs.executeWithEvidence(request,"",phase->{},()->{requireSnapshot(result);return evidence;});requireSnapshot(result);return answer;
 }
}
