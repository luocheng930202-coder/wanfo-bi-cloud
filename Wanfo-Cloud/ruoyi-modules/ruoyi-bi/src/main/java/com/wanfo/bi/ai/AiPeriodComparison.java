package com.wanfo.bi.ai;

import com.wanfo.bi.security.*;
import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Two independently authorized queries. Grouped comparisons require complete bounded results. */
@Service
public class AiPeriodComparison {
 private final AiQueryExecution queries;private final AiQueryPlanner planner;private final CurrentActorProvider actors;private final LongSupplier clock;
 private final ObjectMapper json=new ObjectMapper();private final Map<String,Ticket> tickets=new ConcurrentHashMap<>();
 private record Ticket(BiActor actor,String currentTicket,String previousTicket,AiQueryPlanner.Request current,AiQueryPlanner.Request previous,Map<String,Object> comparison,long expires){}
 public record Completed(Map<String,Object> artifact,List<String> proofs){}
 @org.springframework.beans.factory.annotation.Autowired
 public AiPeriodComparison(AiQueryExecution queries,AiQueryPlanner planner,CurrentActorProvider actors){this(queries,planner,actors,System::nanoTime);}
 AiPeriodComparison(AiQueryExecution queries,AiQueryPlanner planner,CurrentActorProvider actors,LongSupplier clock){this.queries=queries;this.planner=planner;this.actors=actors;this.clock=clock;}
 public static boolean recognizes(String question){return question!=null&&question.strip().matches("(?s)^(?:请)?(?:同比|环比).*$");}
 public static boolean owns(String ticket){return ticket!=null&&ticket.startsWith("cmp:");}
 private boolean same(BiActor a,BiActor b){return a.source().equals(b.source())&&a.userId().equals(b.userId());}
 private Map<String,Object> clarify(){return Map.of("status","clarify","items",List.of(),"notice","请先执行带DATE字段GTE/LT日期范围的查询，再单独提出‘同比汇总 order_date’或‘环比分组 order_date’。分组比较保留上轮单个分组字段，两期完整分组合并最多20组，超过即拒绝。同比平移一年；环比支持完整自然月、自然年或单日。保留其他筛选，不汇总前几名；复合要求或时间戳需另行澄清。");}
 public synchronized Map<String,Object> prepare(AiQueryPlanner.Request base,String question){
  if(base.multi())return clarify();
  if(question==null||question.length()>500)return clarify();
  var match=Pattern.compile("^(?:请)?(同比|环比)(汇总|分组)\\s+([\\p{L}_][\\p{L}\\p{N}_]{0,99})[。！!]*$").matcher(question.strip());
  if(!match.matches())return clarify();String kind=match.group(1),field=match.group(3);boolean grouped=match.group(2).equals("分组");
  if(grouped&&(base.dimension()==null||base.dimension().isBlank()||base.dimension().equals(field)))return clarify();
  var dateFilters=base.filters().stream().filter(f->field.equals(f.field())).toList();
  if(dateFilters.size()!=2||dateFilters.stream().filter(f->"GTE".equals(f.operator())).count()!=1||dateFilters.stream().filter(f->"LT".equals(f.operator())).count()!=1)return clarify();
  LocalDate start,end,previousStart,previousEnd;
  try{
   start=LocalDate.parse(dateFilters.stream().filter(f->"GTE".equals(f.operator())).findFirst().orElseThrow().value());end=LocalDate.parse(dateFilters.stream().filter(f->"LT".equals(f.operator())).findFirst().orElseThrow().value());
   if(start.getYear()<1001||end.getYear()>9999||!start.isBefore(end)||ChronoUnit.DAYS.between(start,end)>366)return clarify();
   if(kind.equals("同比")){previousStart=start.minusYears(1);previousEnd=end.minusYears(1);}
   else if(start.getDayOfMonth()==1&&end.equals(start.plusMonths(1))){previousStart=start.minusMonths(1);previousEnd=start;}
   else if(start.getDayOfYear()==1&&end.equals(start.plusYears(1))){previousStart=start.minusYears(1);previousEnd=start;}
   else if(end.equals(start.plusDays(1))){previousStart=start.minusDays(1);previousEnd=start;}
   else return clarify();
   if(!previousStart.isBefore(previousEnd)||previousEnd.isAfter(start))return clarify();
  }catch(DateTimeException|NoSuchElementException|NullPointerException invalid){return clarify();}
  var fields=planner.fields(base.datasetId());var visible=fields.stream().filter(f->field.equals(f.get("name"))).findFirst();
  if(visible.isEmpty())throw new BiAccessException(403,"日期字段不可用");if(!"DATE".equalsIgnoreCase(Objects.toString(visible.get().get("type"),"")))return clarify();
  if(!Set.of("COUNT","COUNT_DISTINCT").contains(base.aggregation())&&fields.stream().noneMatch(f->base.measure().equals(f.get("name"))&&Objects.toString(f.get("type"),"").toUpperCase(Locale.ROOT).matches(".*(INT|DECIMAL|NUMERIC|DOUBLE|FLOAT|REAL|NUMBER).*")))return clarify();
  if(grouped&&fields.stream().noneMatch(f->base.dimension().equals(f.get("name"))))throw new BiAccessException(403,"分组字段不可用");
  var current=request(base,field,start,end,grouped);var previous=request(base,field,previousStart,previousEnd,grouped);
  var actor=actors.currentActor();tickets.entrySet().removeIf(e->clock.getAsLong()>=e.getValue().expires());if(tickets.size()>=50)throw new IllegalStateException("待确认比较较多，请稍后重试");
  var first=queries.prepare(current);var second=queries.prepare(previous);if(!same(actor,actors.currentActor()))throw new BiAccessException(403,"登录身份已变化");
  var meta=new LinkedHashMap<String,Object>();meta.put("kind",kind);meta.put("dateField",field);meta.put("currentStart",start.toString());meta.put("currentEndExclusive",end.toString());meta.put("previousStart",previousStart.toString());meta.put("previousEndExclusive",previousEnd.toString());meta.put("currentDays",ChronoUnit.DAYS.between(start,end));meta.put("previousDays",ChronoUnit.DAYS.between(previousStart,previousEnd));
  meta.put("currentPlan",current);meta.put("previousPlan",previous);
  if(grouped){meta.put("mode","grouped");meta.put("dimension",base.dimension());meta.put("maxGroups",20);}
  meta.put("notice","两期均重新查询不分组汇总，保留非日期筛选与系统权限，不相加已有分组或前几名。同比平移两侧日期边界一年，闰日按日历收敛，天数可能不同；环比为上一完整自然月/年或前一天。差额=本期−对照期；变化率=(本期−对照期)/对照期×100%，四舍五入6位，仅对正基数计算；空值不补零，零或负基数变化率不定义。两次查询非同一数据库事务，可能来自缓存，不保证同一时点。本次比较不调用模型。");
  if(grouped)meta.put("notice",meta.get("notice").toString().replace("两期均重新查询不分组汇总","两期均按原分组字段独立重新聚合").replace("不相加已有分组或前几名。","不相加已有前几名。完整分组合并最多20组，达到探测上限或合并超限时整体拒绝；按分组值对齐，不作排名。缺失分组与聚合空值均不补零，不计算该组差额和变化率。"));
  String ticket="cmp:"+UUID.randomUUID();tickets.put(ticket,new Ticket(actor,(String)first.get("ticket"),(String)second.get("ticket"),current,previous,Collections.unmodifiableMap(meta),clock.getAsLong()+120_000_000_000L));
  var out=new LinkedHashMap<String,Object>(first);out.put("ticket",ticket);out.put("executionRequestId",AiConversationDelivery.executionId(ticket));out.put("status","plan");out.put("assetType","dataset");out.put("assetId",base.datasetId());out.put("question",question);out.put("comparison",meta);out.put("notice",meta.get("notice")+" 尚未取数，确认后才查询两期。");return out;
 }
 private AiQueryPlanner.Request request(AiQueryPlanner.Request base,String field,LocalDate start,LocalDate end,boolean grouped){var filters=new ArrayList<>(base.filters().stream().filter(f->!field.equals(f.field())).toList());filters.add(new AiQueryPlanner.Filter(field,"GTE",start.toString()));filters.add(new AiQueryPlanner.Filter(field,"LT",end.toString()));return new AiQueryPlanner.Request(base.datasetId(),grouped?base.dimension():null,base.measure(),base.aggregation(),grouped?21:1,filters,null);}
 public record PreparedComparison(AiQueryExecution.PreparedPlan current,AiQueryExecution.PreparedPlan previous,Map<String,Object> comparison){}
 private void coherent(PreparedComparison saved){if(saved==null||saved.current()==null||saved.previous()==null||saved.comparison()==null)throw new IllegalArgumentException("比较计划不可读");var a=saved.current();var b=saved.previous();if(a.metricId()!=null||b.metricId()!=null||!Objects.equals(a.request().datasetId(),b.request().datasetId())||!Objects.equals(a.definition(),b.definition())||!Objects.equals(a.policy(),b.policy())||!Objects.equals(a.fields(),b.fields())||!a.request().equals(json.convertValue(saved.comparison().get("currentPlan"),AiQueryPlanner.Request.class))||!b.request().equals(json.convertValue(saved.comparison().get("previousPlan"),AiQueryPlanner.Request.class)))throw new BiAccessException(403,"两期计划依据不一致，请重新规划");}
 PreparedComparison takeCheckpoint(String id){var actor=actors.currentActor();var ticket=tickets.get(id);if(ticket==null||!same(actor,ticket.actor())||clock.getAsLong()>=ticket.expires())throw new BiAccessException(404,"比较计划不存在或已失效");if(!tickets.remove(id,ticket))throw new BiAccessException(409,"比较计划已处理");var saved=new PreparedComparison(queries.takeCheckpoint(ticket.currentTicket()),queries.takeCheckpoint(ticket.previousTicket()),ticket.comparison());coherent(saved);previewCheckpoint(saved);if(!same(actor,actors.currentActor()))throw new BiAccessException(403,"身份已变化");return saved;}
 Map<String,Object> previewCheckpoint(PreparedComparison saved){coherent(saved);var actor=actors.currentActor();var out=new LinkedHashMap<String,Object>(queries.previewCheckpoint(saved.current()));queries.previewCheckpoint(saved.previous());queries.previewCheckpoint(saved.current());if(!same(actor,actors.currentActor()))throw new BiAccessException(403,"身份已变化");out.put("comparison",saved.comparison());out.put("notice",saved.comparison().get("notice")+" 尚未取数，确认后才查询两期。");out.put("status","plan");return out;}
 synchronized String resumeCheckpoint(PreparedComparison saved){previewCheckpoint(saved);var actor=actors.currentActor();tickets.entrySet().removeIf(e->clock.getAsLong()>=e.getValue().expires());if(tickets.size()>=50)throw new IllegalStateException("待确认比较较多，请稍后重试");String current=queries.resumeCheckpoint(saved.current()),previous=queries.resumeCheckpoint(saved.previous());previewCheckpoint(saved);if(!same(actor,actors.currentActor()))throw new BiAccessException(403,"身份已变化");String id="cmp:"+UUID.randomUUID();tickets.put(id,new Ticket(actor,current,previous,saved.current().request(),saved.previous().request(),Collections.unmodifiableMap(new LinkedHashMap<>(saved.comparison())),clock.getAsLong()+120_000_000_000L));return id;}
 public Completed execute(String id){
  var actor=actors.currentActor();var ticket=tickets.get(id);if(ticket==null||!same(actor,ticket.actor())||clock.getAsLong()>=ticket.expires())throw new BiAccessException(404,"比较计划不存在或已失效，请重新生成");
  if(!tickets.remove(id,ticket))throw new BiAccessException(409,"比较计划已使用，请重新生成");
  // No partial result is released if either query or any later policy check fails.
  var current=queries.execute(ticket.currentTicket());String currentProof=queries.conversationProof((String)current.get("snapshotId"));
  var previous=queries.execute(ticket.previousTicket());String previousProof=queries.conversationProof((String)previous.get("snapshotId"));
  var c=json.readValue(currentProof,AiQueryExecution.ConversationProof.class);var p=json.readValue(previousProof,AiQueryExecution.ConversationProof.class);
  if(!ticket.current().equals(c.request())||!ticket.previous().equals(p.request())||!Objects.equals(c.definition(),p.definition())||!Objects.equals(c.policy(),p.policy())||!Objects.equals(c.fields(),p.fields())||!same(actor,actors.currentActor())||!queries.conversationProofValid(currentProof)||!queries.conversationProofValid(previousProof))throw new BiAccessException(403,"两期权限或定义不一致，请重新校验");
  boolean grouped="grouped".equals(ticket.comparison().get("mode"));var rows=grouped?groupedValues(current,previous):List.of(values(current,previous));
  var artifact=new LinkedHashMap<String,Object>();artifact.put("kind","comparison");artifact.put("datasetId",ticket.current().datasetId());artifact.put("queryPlan",ticket.current());artifact.put("comparison",ticket.comparison());artifact.put("columns",grouped?List.of("group_value","current_value","previous_value","change_value","change_percent"):List.of("current_value","previous_value","change_value","change_percent"));artifact.put("rows",rows);artifact.put("rowCount",rows.size());artifact.put("limitReached",false);artifact.put("reference","/bi-admin/asset-evidence/dataset/"+ticket.current().datasetId());return new Completed(artifact,List.of(currentProof,previousProof));
 }
 static Map<String,Object> values(Map<String,Object> current,Map<String,Object> previous){
  return difference(scalar(current),scalar(previous));
 }
 private static Map<String,Object> difference(BigDecimal a,BigDecimal b){var row=new LinkedHashMap<String,Object>();row.put("current_value",a==null?null:a.toPlainString());row.put("previous_value",b==null?null:b.toPlainString());row.put("change_value",a==null||b==null?null:a.subtract(b).toPlainString());row.put("change_percent",a==null||b==null||b.signum()<=0?null:a.subtract(b).multiply(BigDecimal.valueOf(100)).divide(b,6,RoundingMode.HALF_UP).toPlainString());return row;}
 private record Group(Object label,BigDecimal value){}
 static List<Map<String,Object>> groupedValues(Map<String,Object> current,Map<String,Object> previous){
  var a=groups(current);var b=groups(previous);var keys=new TreeSet<String>(a.keySet());keys.addAll(b.keySet());if(keys.size()>20)throw new IllegalArgumentException("两期合并超过20个分组，请增加筛选后重新生成比较");
  var rows=new ArrayList<Map<String,Object>>();for(String key:keys){var left=a.get(key);var right=b.get(key);var row=new LinkedHashMap<String,Object>();row.put("group_value",left==null?right.label():left.label());row.putAll(difference(left==null?null:left.value(),right==null?null:right.value()));rows.add(row);}return rows;
 }
 private static Map<String,Group> groups(Map<String,Object> result){
  if(!List.of("group_value","measure_value").equals(result.get("columns"))||!(result.get("rows") instanceof List<?> rows))throw new IllegalStateException("分组比较结果格式无效");
  if(!Boolean.FALSE.equals(result.get("limitReached"))||rows.size()>20)throw new IllegalArgumentException("分组结果可能不完整或超过20组，请增加筛选后重新生成比较");
  var groups=new TreeMap<String,Group>();for(Object item:rows){if(!(item instanceof Map<?,?> row)||!row.containsKey("group_value")||!row.containsKey("measure_value"))throw new IllegalStateException("分组比较结果格式无效");Object label=row.get("group_value");String key;
   if(label==null)key="0:";else if(label instanceof String text&&text.length()<=200)key="1:"+text;else if(label instanceof Number)key="2:"+numeric(label).stripTrailingZeros().toPlainString();else if(label instanceof Boolean)key="3:"+label;else throw new IllegalArgumentException("分组值类型或长度不支持比较，请选择简单分组字段");
   if(groups.putIfAbsent(key,new Group(label,numeric(row.get("measure_value"))))!=null)throw new IllegalStateException("分组键重复，无法可靠对齐两期结果");
  }return groups;
 }
 private static BigDecimal scalar(Map<String,Object> result){
  if(!List.of("measure_value").equals(result.get("columns"))||!(result.get("rows") instanceof List<?> rows)||rows.size()>1)throw new IllegalStateException("比较汇总结果格式无效");
  if(rows.isEmpty())return null;if(!(rows.get(0) instanceof Map<?,?> row)||!row.containsKey("measure_value"))throw new IllegalStateException("比较汇总结果格式无效");return numeric(row.get("measure_value"));
 }
 private static BigDecimal numeric(Object cell){if(cell==null)return null;
  if(!(cell instanceof Number||cell instanceof String)||cell.toString().length()>200)throw new IllegalStateException("比较仅支持数值结果");
  try{var value=new BigDecimal(cell.toString());if(Math.abs((long)value.scale())>200||value.precision()>200)throw new NumberFormatException();return value;}catch(NumberFormatException invalid){throw new IllegalStateException("比较仅支持有限数值结果");}
 }
}
