package com.wanfo.bi.ai;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Small, explicit edits to the latest reauthorized executed plan. Never runs a query or model. */
@Service
public class AiQueryRefinement {
 private final AiQueryExecution execution;
 private final ObjectMapper json=new ObjectMapper();
 private AiDateRange dates;
 private AiPeriodComparison comparisons;
 @org.springframework.beans.factory.annotation.Autowired public void configureComparisons(AiPeriodComparison comparisons){this.comparisons=comparisons;}
 @org.springframework.beans.factory.annotation.Autowired public void configureDates(AiDateRange dates){this.dates=dates;}
 public AiQueryRefinement(AiQueryExecution execution){this.execution=execution;}
 private record Target(String field,String value,boolean clear,Integer measureIndex,String sort,Integer limit){}
 private record Edit(Integer limit,String sort,boolean resetSort,String group,boolean clearGroup){}
 public static boolean recognizes(String question){
  if(question==null)return false;
  return AiPeriodComparison.recognizes(question)||AiDateRange.recognizes(question)||Pattern.compile("^(?:请)?(?:改为|改成|调整为|只看分组|仅看分组|取消分组)").matcher(question.strip()).find()||target(question)!=null||Pattern.compile("^(?:请)?(?:筛选分组|取消分组筛选|按度量)").matcher(question.strip()).find()||parse(question)!=null;
 }
 private Map<String,Object> clarify(){return Map.of("status","clarify","items",List.of(),"notice","请基于最近一次仍可用的数据集查询调整：例如‘改为升序，前1项’、‘只看分组 School A’或‘取消分组等值筛选’。也支持‘筛选分组 channel = 「TMALL」’、‘取消分组筛选 channel’、‘按度量2降序，前2项’（度量按预览顺序编号）。分组筛选请单独调整；其他筛选、日期、口径和资产不自动改动。请先确认并执行计划，再继续调整。");}
 @SuppressWarnings("unchecked")
 public Map<String,Object> propose(Map<String,Object> state,String question){
  boolean comparison=AiPeriodComparison.recognizes(question),dateEdit=AiDateRange.recognizes(question);Target target=target(question);Edit edit=dateEdit||comparison||target!=null?null:parse(question);if(edit==null&&target==null&&!dateEdit&&!comparison)return clarify();
  if(!(state.get("turns") instanceof List<?> turns)||turns.isEmpty())return clarify();
  var latest=(Map<String,Object>)turns.get(turns.size()-1);
  if(!Boolean.TRUE.equals(latest.get("available"))||!"dataset".equals(latest.get("assetType"))||!(latest.get("assetId") instanceof Number asset))return clarify();
  Map<String,Object> artifact=null;
  for(int i=turns.size()-1;i>=0;i--){
   var turn=(Map<String,Object>)turns.get(i);
   if(!Boolean.TRUE.equals(turn.get("available"))||!"dataset".equals(turn.get("assetType"))||!(turn.get("assetId") instanceof Number id)||id.longValue()!=asset.longValue())return clarify();
   if(turn.get("artifact") instanceof Map<?,?> saved){artifact=(Map<String,Object>)saved;break;}
  }
  if(artifact==null||artifact.get("queryPlan")==null)return clarify();
  AiQueryPlanner.Request base;
  try{base=json.readValue(json.writeValueAsString(artifact.get("queryPlan")),AiQueryPlanner.Request.class);}catch(RuntimeException invalid){return clarify();}
  if(base.datasetId()==null||base.datasetId()!=asset.longValue())return clarify();
  if(comparison&&base.multi())return Map.of("status","clarify","items",List.of(),"notice","多维多度量暂不支持两期比较；不会缩减原口径，请重新规划。");
  if(comparison){if(comparisons==null)throw new IllegalStateException("两期比较组件不可用");return comparisons.prepare(base,question);}
  if("comparison".equals(artifact.get("kind")))return Map.of("status","clarify","items",List.of(),"notice","上轮是两期比较，请重新生成普通查询后调整分组、日期或排序；不会默默只修改其中一期。");
  AiQueryPlanner.Request command;String dateNotice="";
  if(target!=null){
   var filters=new ArrayList<>(base.filters());
   if(target.field()!=null){
    if(!AiQueryPlanner.dimensionFields(base).contains(target.field()))return clarify();
    filters.removeIf(f->target.field().equals(f.field())&&"EQ".equals(f.operator()));
    if(!target.clear())filters.add(new AiQueryPlanner.Filter(target.field(),"EQ",target.value()));
    if(filters.size()>5)return clarify();
   }
   Integer index=target.measureIndex()==null?base.sortMeasureIndex():target.measureIndex();
   if(index!=null&&(index<0||index>=AiQueryPlanner.measureFields(base).size()))return clarify();
   command=new AiQueryPlanner.Request(base.datasetId(),base.dimension(),base.measure(),base.aggregation(),target.limit()==null?base.limit():target.limit(),filters,target.sort()==null?base.sortOrder():target.sort(),base.dimensions(),base.measures(),index);
  }else if(dateEdit){
   if(dates==null)throw new IllegalStateException("日期范围组件不可用");
   var adjusted=dates.adjust(base,question);
   if(adjusted==null)return Map.of("status","clarify","items",List.of(),"notice","日期调整仅支持可见DATE字段，例如‘日期范围 order_date 2026-01-01 至 2026-01-31’、‘日期范围 order_date 本月至今’、‘取消日期范围 order_date’。不推测时间戳时区；最近天数为1～366，最多5个筛选。日期调整请单独提出，不忽略附加要求。");
   command=adjusted.request();dateNotice=adjusted.notice();
  }else{
  var filters=new ArrayList<>(base.filters());
  if(edit.group()!=null||edit.clearGroup()){
   if(base.multi())return Map.of("status","clarify","items",List.of(),"notice","多维分组筛选请在字段计划中指定字段和值；不会猜测要修改哪个分组。");
   if(base.dimension()==null||base.dimension().isBlank())return clarify();
   filters.removeIf(f->base.dimension().equals(f.field())&&"EQ".equals(f.operator()));
   if(edit.group()!=null)filters.add(new AiQueryPlanner.Filter(base.dimension(),"EQ",edit.group()));
   if(filters.size()>5)return clarify();
  }
  command=new AiQueryPlanner.Request(base.datasetId(),base.dimension(),base.measure(),base.aggregation(),edit.limit()==null?base.limit():edit.limit(),filters,edit.resetSort()?null:edit.sort()==null?base.sortOrder():edit.sort(),base.dimensions(),base.measures(),edit.resetSort()?null:base.sortMeasureIndex());
  }
  var out=new LinkedHashMap<String,Object>(execution.prepare(command));
  out.put("status","plan");out.put("assetType","dataset");out.put("assetId",base.datasetId());out.put("question",question);out.put("proposal",command);
  out.put("notice",out.get("notice")+" "+dateNotice+" 本次沿用最近已执行查询的资产、分组、度量和聚合，仅调整指定项；其他筛选及系统行列限制保留。尚未取数，不调用模型。");
  return out;
 }
 private static Target target(String question){
  if(question==null||question.isBlank()||question.length()>500)return null;
  String text=question.strip().replaceFirst("^请","").replaceFirst("[。！!]+$","").strip();
  String field="([\\p{L}_][\\p{L}\\p{N}_]{0,99})";
  var clear=Pattern.compile("^取消分组筛选\\s+"+field+"$").matcher(text);
  if(clear.matches())return new Target(clear.group(1),null,true,null,null,null);
  var filter=Pattern.compile("^筛选分组\\s+"+field+"\\s*=\\s*(.+)$").matcher(text);
  if(filter.matches()){
   String value=filter.group(2).strip();
   if(value.matches("「[^「」]*」")||value.matches("“[^“”]*”")||value.matches("\"[^\"]*\""))value=value.substring(1,value.length()-1);
   else if(Pattern.compile("[，,；;「」“”\"\\r\\n]").matcher(value).find())return null;
   if(value.isEmpty()||value.length()>200||value.chars().anyMatch(c->c<32||c==127))return null;
   return new Target(filter.group(1),value,false,null,null,null);
  }
  var sort=Pattern.compile("^按度量([1-3])(?:\\s*)(升序|降序)(?:[，,]\\s*前([0-9]{1,3})(?:项|行)?)?$").matcher(text);
  if(sort.matches()){Integer limit=sort.group(3)==null?null:Integer.valueOf(sort.group(3));if(limit!=null&&(limit<1||limit>100))return null;return new Target(null,null,false,Integer.valueOf(sort.group(1))-1,sort.group(2).equals("升序")?"ASC":"DESC",limit);}
  return null;
 }
 private static Edit parse(String question){
  if(question==null||question.isBlank()||question.length()>500)return null;
  String text=question.strip().replaceFirst("^请","").replaceFirst("[。！!]+$","").strip();
  if(text.equals("取消分组等值筛选"))return new Edit(null,null,false,null,true);
  var group=Pattern.compile("^(?:只看分组|仅看分组)\\s*(.+)$").matcher(text);
  if(group.matches()){
   String value=group.group(1).strip();boolean quoted=value.length()>=2&&(value.startsWith("「")&&value.endsWith("」")||value.startsWith("“")&&value.endsWith("”")||value.startsWith("\"")&&value.endsWith("\""));
   if(quoted)value=value.substring(1,value.length()-1);else if(Pattern.compile("[，,；;\\r\\n]").matcher(value).find())return null;
   if(value.isEmpty()||value.length()>200||value.chars().anyMatch(c->c<32||c==127))return null;
   return new Edit(null,null,false,value,false);
  }
  Integer limit=null;String sort=null;boolean reset=false;int count=0;
  for(String raw:text.split("[，,]",-1)){
   String part=raw.strip().replaceFirst("^(?:改为|改成|调整为)","").strip();
   var n=Pattern.compile("^前([0-9]{1,3})(?:项|名|个学校|个|行)?$").matcher(part);
   if(n.matches()){if(limit!=null)return null;limit=Integer.valueOf(n.group(1));if(limit<1||limit>100)return null;}
   else if(Set.of("升序","降序","从小到大","从大到小","默认排序").contains(part)){
    if(sort!=null||reset)return null;reset=part.equals("默认排序");if(!reset)sort=Set.of("升序","从小到大").contains(part)?"ASC":"DESC";
   }else return null;
   count++;
  }
  return count==0?null:new Edit(limit,sort,reset,null,false);
 }
}
