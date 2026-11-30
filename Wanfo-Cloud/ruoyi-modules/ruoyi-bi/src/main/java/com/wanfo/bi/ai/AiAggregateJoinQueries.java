package com.wanfo.bi.ai;
import com.wanfo.bi.security.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
/** Explicit aggregate association: two authorized plans, no inferred keys, no raw fact join. */
@Service
public class AiAggregateJoinQueries {
 private final AiRelationshipContracts contracts;private final AiQueryExecution queries;private final CurrentActorProvider actors;
 private final Map<String,Ticket> tickets=new ConcurrentHashMap<>();
 private record Ticket(AiRelationshipContracts.ObservationContext context,AiQueryExecution.PreparedPlan left,AiQueryExecution.PreparedPlan right,long expires){}
 public record Side(String measure,String aggregation,List<AiQueryPlanner.Filter> filters){}
 public record Plan(String contractId,int contractVersion,Side left,Side right){}
 public record Execute(String ticket,boolean confirmed){}
 public record Completed(Map<String,Object> artifact,List<String> proofs){}
 public AiAggregateJoinQueries(AiRelationshipContracts contracts,AiQueryExecution queries,CurrentActorProvider actors){this.contracts=contracts;this.queries=queries;this.actors=actors;}
 private AiQueryExecution.PreparedPlan side(long dataset,String key,Side side){
  if(side==null)throw new IllegalArgumentException("请分别选择两侧度量口径");
  var request=new AiQueryPlanner.Request(dataset,key,side.measure(),side.aggregation(),100,side.filters());
  var preview=queries.prepare(request);return queries.takeCheckpoint((String)preview.get("ticket"));
 }
 private void check(Ticket ticket){
  if(!ticket.context().actor().equals(actors.currentActor()))throw new BiAccessException(404,"关联计划不存在或无权访问");
  if(System.nanoTime()>=ticket.expires())throw new BiAccessException(409,"关联计划已失效，请重新校验");
  if(!ticket.context().equals(contracts.observationContext(ticket.context().id(),ticket.context().version())))throw new BiAccessException(403,"关联声明、定义或权限已变化");
  queries.previewCheckpoint(ticket.left());queries.previewCheckpoint(ticket.right());
 }
 public synchronized Map<String,Object> plan(Plan command){
  if(command==null)throw new IllegalArgumentException("请选择明确关联声明");
  var context=contracts.observationContext(command.contractId(),command.contractVersion());var declaration=context.declaration();
  if(!Set.of("LEFT","INNER").contains(declaration.joinType()))throw new IllegalArgumentException("仅支持LEFT或INNER聚合关联");
  var ticket=new Ticket(context,side(declaration.leftDatasetId(),declaration.leftKey(),command.left()),side(declaration.rightDatasetId(),declaration.rightKey(),command.right()),System.nanoTime()+120_000_000_000L);
  check(ticket);tickets.entrySet().removeIf(e->System.nanoTime()>=e.getValue().expires());if(tickets.size()>=100)throw new IllegalStateException("待确认关联计划过多");
  String id=UUID.randomUUID().toString();tickets.put(id,ticket);
  var output=new LinkedHashMap<String,Object>();output.put("executionRequestId",AiConversationDelivery.executionId("aj:"+id));output.putAll(Map.of("ticket",id,"expiresInSeconds",120,"executed",false,"contractId",context.id(),"contractVersion",context.version(),"joinType",declaration.joinType(),"left",queries.previewCheckpoint(ticket.left()),"right",queries.previewCheckpoint(ticket.right()),"notice","两侧分别按声明键聚合后关联，不连接明细、不认证草稿粒度或业务可加性；确认后分别读取两个授权结果。每侧必须少于100组，否则拒绝返回。该单次计划不保存到统一会话。"));return output;
 }
 public Map<String,Object> execute(Execute command){return complete(command).artifact();}
 @SuppressWarnings("unchecked") Completed complete(Execute command){
  if(command==null||!command.confirmed())throw new IllegalArgumentException("请明确确认分别取数并按键关联");
  if(command.ticket()==null||!command.ticket().matches("[0-9a-f-]{36}"))throw new IllegalArgumentException("关联计划编号无效");
  var ticket=tickets.get(command.ticket());if(ticket==null)throw new BiAccessException(404,"关联计划不存在或已处理，不会重新执行");check(ticket);
  if(!tickets.remove(command.ticket(),ticket))throw new BiAccessException(409,"关联计划已处理");
  // Any error after consumption stops this plan; no partial data and no automatic re-query.
  var left=queries.execute(queries.resumeCheckpoint(ticket.left()));check(ticket);
  var right=queries.execute(queries.resumeCheckpoint(ticket.right()));check(ticket);
  var joined=AiAggregateJoin.combine((List<Map<String,Object>>)left.get("rows"),(List<Map<String,Object>>)right.get("rows"),ticket.context().declaration().joinType());
  check(ticket);
  var artifact=new LinkedHashMap<String,Object>();artifact.put("datasetId",ticket.context().declaration().leftDatasetId());artifact.put("reference",left.get("reference"));artifact.put("kind","aggregate_join");artifact.put("limitReached",false);artifact.put("columnLabels",Map.of("join_key","声明关联键","left_measure","左侧聚合值","right_measure","右侧聚合值","matched","是否匹配"));artifact.put("queryPlan",Map.of("left",ticket.left().request(),"right",ticket.right().request(),"joinType",ticket.context().declaration().joinType()));artifact.putAll(Map.of("columns",joined.columns(),"rows",joined.rows(),"rowCount",joined.rows().size(),"unmatchedLeft",joined.unmatchedLeft(),"unmatchedRight",joined.unmatchedRight(),"references",List.of(left.get("reference"),right.get("reference")),"contractId",ticket.context().id(),"contractVersion",ticket.context().version(),"notice","两侧各自按授权范围聚合后按同类型键匹配；NULL键不匹配，缺失度量不补零。未匹配计数是授权分组数，不是明细记录数。两次取数不是同一事务快照，可能来自各自缓存；不证明原数据集内部粒度或总额可加性。此结果不自动发送模型。"));
  var proofs=List.of(queries.associatedConversationProof((String)left.get("snapshotId"),ticket.context().id(),ticket.context().version()),queries.associatedConversationProof((String)right.get("snapshotId"),ticket.context().id(),ticket.context().version()));check(ticket);return new Completed(Collections.unmodifiableMap(artifact),proofs);
 }
}
