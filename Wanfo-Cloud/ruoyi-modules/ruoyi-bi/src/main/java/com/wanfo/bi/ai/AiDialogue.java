package com.wanfo.bi.ai;

import com.wanfo.bi.security.BiAccessException;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Bounded tool routing: no arbitrary tools/SQL, no query execution before explicit confirmation. */
@Service
public class AiDialogue {
 private final AiConversationService conversations;
 private final AiAssetRouter router;
 private final AiNaturalQueryPlan planning;
 private AiQueryRefinement refinement;
 private AiConversationDelivery delivery;
 private AiPendingPlans pendingPlans;
 @org.springframework.beans.factory.annotation.Autowired public void configurePendingPlans(AiPendingPlans pendingPlans){this.pendingPlans=pendingPlans;}
 @org.springframework.beans.factory.annotation.Autowired public void configureDelivery(AiConversationDelivery delivery){this.delivery=delivery;}
 @org.springframework.beans.factory.annotation.Autowired public void configureRefinement(AiQueryRefinement refinement){this.refinement=refinement;}
 public AiDialogue(AiConversationService conversations,AiAssetRouter router,AiNaturalQueryPlan planning){this.conversations=conversations;this.router=router;this.planning=planning;}
 public record Message(int expectedVersion,String id,long providerId,String question,String intent,String assetType,Long assetId,Boolean useKnowledge,Boolean useMemory,Boolean useSharedKnowledge,String knowledgeSpaceId){
  public Message(int expectedVersion,String id,long providerId,String question,String intent,String assetType,Long assetId,Boolean useKnowledge,Boolean useMemory,Boolean useSharedKnowledge){this(expectedVersion,id,providerId,question,intent,assetType,assetId,useKnowledge,useMemory,useSharedKnowledge,null);}
 }
 public record Execute(int expectedVersion,String ticket,String question){}
 private static final Pattern QUERY=Pattern.compile("(?i)(查询|取数|统计|求和|平均|排名|排序|前[0-9一二三四五六七八九十]+|top\\s*[0-9]+|画图|图表|柱状图)");
 @SuppressWarnings("unchecked")
 public Map<String,Object> message(String id,Message command){
  if(command==null||command.question()==null||command.question().isBlank()||command.question().length()>2000)throw new IllegalArgumentException("问题为1～2000字");
  var state=conversations.get(id);if(((Number)state.get("version")).intValue()!=command.expectedVersion())throw new BiAccessException(409,"会话已变化，请刷新后重试");
  String intent=command.intent()==null?"auto":command.intent();if(!Set.of("auto","explain","query","refine").contains(intent))throw new IllegalArgumentException("不支持的对话意图");
  if(command.knowledgeSpaceId()!=null){
   AiKnowledgeSpaceReferences.requireId(command.knowledgeSpaceId());
   if(!Boolean.TRUE.equals(command.useSharedKnowledge()))throw new IllegalArgumentException("请明确开启本轮空间知识使用");
   if(Set.of("query","refine").contains(intent)||command.assetType()!=null&&!"personal".equals(command.assetType())||command.assetId()!=null&&command.assetId()!=1)return Map.of("status","clarify","notice","空间模式只解释有权查看的资料，不执行取数或修改查询计划；请退出空间模式后重新指定资产。","items",List.of());
   var request=new AiRunService.Request(command.id(),command.providerId(),command.question(),0L,"personal",1L,command.useKnowledge(),command.useMemory(),true,command.knowledgeSpaceId());
   var result=new LinkedHashMap<String,Object>(conversations.send(id,new AiConversationService.Send(command.expectedVersion(),request)));result.put("status","answered");return result;
  }
  if(command.assetType()==null){var turns=(List<Map<String,Object>>)state.get("turns");if(!turns.isEmpty()&&turns.get(turns.size()-1).get("sources") instanceof List<?> sources&&sources.stream().anyMatch(source->source instanceof AiPersonalContext.Source ref?AiKnowledgeSpaceReferences.isSpaceSource(ref):source instanceof Map<?,?> m&&"shared".equals(m.get("kind"))&&m.get("id") instanceof String value&&AiKnowledgeSpaceReferences.spaceId(value)!=null))return Map.of("status","clarify","notice","上一轮使用知识空间，请显式选择并开启该空间，或新建会话、指定其他资产；不会自动沿用空间。","items",List.of());}
  if("refine".equals(intent)||"auto".equals(intent)&&AiQueryRefinement.recognizes(command.question())){
   if(command.assetType()!=null||command.assetId()!=null)return Map.of("status","clarify","items",List.of(),"notice","调整上轮计划时请清除本轮指定资产；切换资产需要重新生成完整分析计划。");
   if(refinement==null)throw new IllegalStateException("计划调整组件不可用");
   if(pendingPlans==null||delivery==null){var result=refinement.propose(state,command.question());if(!state.equals(conversations.get(id)))throw new BiAccessException(409,"会话来源、权限或版本已变化，请刷新后重试");return result;}
   delivery.claimOperation(id,command.id(),Map.of("operation","refine","command",command));try{delivery.phase(id,command.id(),"planning");var result=refinement.propose(state,command.question());if(!state.equals(conversations.get(id)))throw new BiAccessException(409,"会话来源已变化");return persistProposal(id,command.id(),state,command.question(),result);}catch(RuntimeException failure){try{delivery.failed(id,command.id());}catch(RuntimeException ignored){}throw failure;}
  }
  String type=command.assetType();Long assetId=command.assetId();String analysisQuestion=command.question();
  // Quoted names always trigger fresh routing rather than silently reusing a previous asset.
  boolean named=Pattern.compile("[「“\"]").matcher(command.question()).find();
  if(type==null&&!named){var turns=(List<Map<String,Object>>)state.get("turns");if(!turns.isEmpty()&&!Boolean.TRUE.equals(turns.get(turns.size()-1).get("available")))return Map.of("status","clarify","notice","上一轮来源已不可用，请重新指定有权访问的资产；不会改用更早结果回答。","items",List.of());for(int i=turns.size()-1;i>=0;i--){var turn=turns.get(i);if(Boolean.TRUE.equals(turn.get("available"))){type=(String)turn.get("assetType");assetId=((Number)turn.get("assetId")).longValue();break;}}}
  if(type==null){var resolved=router.resolve(new AiAssetRouter.Question(command.question()));if(!"resolved".equals(resolved.get("status")))return Map.of("status","clarify","notice",resolved.get("notice"),"items",resolved.get("items"));var selected=(Map<String,Object>)resolved.get("selected");type=(String)selected.get("type");assetId=((Number)selected.get("id")).longValue();analysisQuestion=planningQuestion(command.question(),Objects.toString(selected.get("name"),""));}
  if(assetId==null||assetId<1)throw new IllegalArgumentException("请选择有效资产");
  boolean query="query".equals(intent)||"auto".equals(intent)&&automaticQuery(command.question());
  if(query){
   if(!"dataset".equals(type))return Map.of("status","clarify","notice","对话内自然语言取数目前支持数据集。指标请使用高级工具中的已发布指标取数，不能替换为原始字段聚合。","items",List.of());
   if(command.question().length()>500)return Map.of("status","clarify","notice","请将分析问题缩短到500字以内，并明确分组、度量和筛选。","items",List.of());
   Map<String,Object> proposal;
   if(delivery==null)proposal=planning.propose(new AiNaturalQueryPlan.Request(command.providerId(),assetId,analysisQuestion));
   else{delivery.claimOperation(id,command.id(),Map.of("operation","plan","command",command,"datasetId",assetId,"analysisQuestion",analysisQuestion));try{delivery.phase(id,command.id(),"planning");proposal=planning.propose(new AiNaturalQueryPlan.Request(command.providerId(),assetId,analysisQuestion,command.id()));if(!state.equals(conversations.get(id)))throw new BiAccessException(409,"会话或历史权限已变化，计划不可用");proposal=persistProposal(id,command.id(),state,command.question(),proposal);}catch(RuntimeException failure){try{delivery.failed(id,command.id());}catch(RuntimeException ignored){}throw failure;}}
   var result=new LinkedHashMap<String,Object>(proposal);
   result.put("assetType",type);result.put("assetId",assetId);result.put("question",command.question());
   result.put("status",Set.of("validated","plan").contains(result.get("status"))?"plan":"clarify");return result;
  }
  var request=new AiRunService.Request(command.id(),command.providerId(),command.question(),0L,type,assetId,command.useKnowledge(),command.useMemory(),command.useSharedKnowledge());
  var result=new LinkedHashMap<String,Object>(conversations.send(id,new AiConversationService.Send(command.expectedVersion(),request)));result.put("status","answered");return result;
 }
 static boolean automaticQuery(String question){
  String positive=question.replaceAll("[「“\\x22][^」”\\x22]*[」”\\x22]","当前资产")
   .replaceAll("(?:暂不|先不|不要|无需|禁止|不)(?:再|重新)?(?:执行)?(?:查询|取数|统计|画图|生成图表)","");
  boolean explanation=Pattern.compile("(?:解释|说明|介绍).*(?:来源|字段|口径|含义|关系|影响|定义)").matcher(positive).find();
  boolean operation=Pattern.compile("^(?:请|请帮我|帮我)?(?:查询|取数|统计|求和|平均|排名|排序|画图)|(?:重新|再|另外|同时|并|还要|然后)(?:查询|取数|统计|画图)").matcher(positive.strip()).find();
  return QUERY.matcher(positive).find()&&!historyExplanation(positive)&&(!explanation||operation);
 }
 static boolean historyExplanation(String question){
  if(!Pattern.compile("^(?:请)?(?:只|仅)?(?:解释|分析|说明)(?:最近一次|上一轮|上轮|历史|当前|这份|已有)").matcher(question.strip()).find())return false;
  String positive=question.replaceAll("(?:不要|无需|禁止|不)(?:再|重新)?(?:查询|取数|统计)","");
  return !Pattern.compile("(?:重新|再|另外|同时|并|还要|然后)(?:查询|取数|统计)|新增(?:查询|统计)").matcher(positive).find();
 }
 static String planningQuestion(String question,String verifiedName){if(verifiedName.isBlank())return question;return question.replace("「"+verifiedName+"」","当前资产").replace("“"+verifiedName+"”","当前资产").replace("\""+verifiedName+"\"","当前资产");}
 private Map<String,Object> persistProposal(String session,String planId,Map<String,Object> state,String question,Map<String,Object> proposal){if(pendingPlans!=null&&Set.of("plan","validated").contains(proposal.get("status"))&&proposal.get("ticket") instanceof String ticket)return pendingPlans.save(session,planId,state,ticket,question,()->delivery.planned(session,planId));delivery.planned(session,planId);return proposal;}
 public record SavePlan(int expectedVersion,String id,String ticket,String question){}
 public Map<String,Object> savePlan(String session,SavePlan command){if(command==null)throw new IllegalArgumentException("缺少计划");var state=conversations.get(session);if(((Number)state.get("version")).intValue()!=command.expectedVersion())throw new BiAccessException(409,"会话已变化");delivery.claimOperation(session,command.id(),Map.of("operation","manual-plan","command",command));try{delivery.phase(session,command.id(),"planning");return pendingPlans.save(session,command.id(),state,command.ticket(),command.question(),()->delivery.planned(session,command.id()));}catch(RuntimeException failure){try{delivery.failed(session,command.id());}catch(RuntimeException ignored){}throw failure;}}
 public List<Map<String,Object>> plans(String session){conversations.get(session);return pendingPlans.list(session);}
 public Map<String,Object> restorePlan(String session,String planId){return pendingPlans.restore(session,planId,conversations.get(session));}
 public Map<String,Object> cancelPlan(String session,String planId){conversations.get(session);return pendingPlans.cancel(session,planId);}
 public Map<String,Object> execute(String id,Execute command){if(command==null||command.ticket()==null||command.ticket().length()>100)throw new IllegalArgumentException("缺少有效计划");if(command.ticket().startsWith("pp:")){var state=conversations.get(id);if(((Number)state.get("version")).intValue()!=command.expectedVersion())throw new BiAccessException(409,"会话已变化");return pendingPlans.execute(id,command.ticket().substring(3),state,(ready,commit)->conversations.queryPrepared(id,command.expectedVersion(),ready.ticket(),ready.question(),ready.executionId(),commit));}return conversations.query(id,command.expectedVersion(),command.ticket(),command.question());}
}
