package com.wanfo.bi.ai;

import com.wanfo.bi.domain.query.QueryModel;
import com.wanfo.bi.security.*;
import com.wanfo.bi.service.ChartQueryService;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import java.util.*;

/** Typed query planning only: no row execution and no SQL in the public response. */
@Service
public class AiQueryPlanner {
 private AiDatasetRelations relations;
 @org.springframework.beans.factory.annotation.Autowired public void configureRelations(AiDatasetRelations relations){this.relations=relations;}
 private final ChartQueryService queries;private final CapabilityProvider caps;private final boolean enabled;
 public AiQueryPlanner(ChartQueryService queries,CapabilityProvider caps,@Value("${bi.ai.enabled:false}") boolean enabled){this.queries=queries;this.caps=caps;this.enabled=enabled;}
 public record Filter(String field,String operator,String value){}
 public record Measure(String field,String aggregation){}
 public record Request(Long datasetId,String dimension,String measure,String aggregation,Integer limit,List<Filter> filters,String sortOrder,List<String> dimensions,List<Measure> measures,Integer sortMeasureIndex){
  @com.fasterxml.jackson.annotation.JsonCreator public Request {filters=filters==null?List.of():List.copyOf(filters);dimensions=dimensions==null?List.of():List.copyOf(dimensions);measures=measures==null?List.of():List.copyOf(measures);}
  public Request(Long datasetId,String dimension,String measure,String aggregation,Integer limit,List<Filter> filters,String sortOrder,List<String> dimensions,List<Measure> measures){this(datasetId,dimension,measure,aggregation,limit,filters,sortOrder,dimensions,measures,null);}
  public Request(Long datasetId,String dimension,String measure,String aggregation,Integer limit,List<Filter> filters,String sortOrder){this(datasetId,dimension,measure,aggregation,limit,filters,sortOrder,List.of(),List.of());}
  public boolean multi(){return !dimensions.isEmpty()||!measures.isEmpty();}
  public Request(Long datasetId,String dimension,String measure,String aggregation,Integer limit,List<Filter> filters){this(datasetId,dimension,measure,aggregation,limit,filters,null);}
  public Request(Long datasetId,String dimension,String measure,String aggregation,Integer limit){this(datasetId,dimension,measure,aggregation,limit,List.of());}
 }
 /** Fixed compiler semantics, never inferred from returned data or model text. */
 static Map<String,String> semantics(){return Map.of(
  "COUNT","COUNT(field)仅统计该字段非NULL的值；不是COUNT(*)，不是去重计数，不能直接称为全部记录数。",
  "COUNT_DISTINCT","COUNT(DISTINCT field)仅统计该字段非NULL的不同值。",
  "aggregates","SUM/AVG/MIN/MAX忽略NULL；没有非NULL输入时返回NULL，不补零；COUNT/COUNT_DISTINCT的空输入为0。",
  "grouping","每个度量在同一组维度组合内独立聚合；数据集已有一对多关联可能扩大源行，不自动证明业务唯一性或可加性。",
  "limitReached","true仅表示返回行数达到limit，结果可能不完整；不证明还有未返回行，不得直接断言已截断。false也不是数据源全量或关联完整性的保证。",
  "history","capturedAt为历史取数时间；恢复或解释不自动刷新数据。不得由聚合值推断原因，不混加不同度量或只取前N行的值作为业务总额。");}
 static List<String> dimensionFields(Request r){return r.multi()?r.dimensions():r.dimension()==null||r.dimension().isBlank()?List.of():List.of(r.dimension());}
 static List<Measure> measureFields(Request r){return r.multi()?r.measures():List.of(new Measure(r.measure(),r.aggregation()));}
 static String dimensionAlias(Request r,int i){return r.multi()?"group_"+(i+1):"group_value";}
 static String measureAlias(Request r,int i){return r.multi()?"measure_"+(i+1):"measure_value";}
 static List<String> columns(Request r){var out=new ArrayList<String>();for(int i=0;i<dimensionFields(r).size();i++)out.add(dimensionAlias(r,i));for(int i=0;i<measureFields(r).size();i++)out.add(measureAlias(r,i));return List.copyOf(out);}
 static QueryModel model(Request r){var m=new QueryModel();m.setDatasetId(r.datasetId());m.setChartType("table");m.setLimit(r.limit());m.setTimeoutSeconds(15);var dims=dimensionFields(r);for(int i=0;i<dims.size();i++)m.addDimension(dims.get(i),dimensionAlias(r,i));var measures=measureFields(r);for(int i=0;i<measures.size();i++)m.addMetric(measures.get(i).field(),measures.get(i).aggregation(),measureAlias(r,i));applyFilters(m,r);return m;}
 static void applyFilters(QueryModel model,Request r){if(r.sortOrder()!=null&&!r.sortOrder().isBlank()){model.setOrderBys(new ArrayList<>(List.of(new QueryModel.OrderBy(measureAlias(r,r.sortMeasureIndex()==null?0:r.sortMeasureIndex()),r.sortOrder()))));for(int i=0;i<dimensionFields(r).size();i++)model.getOrderBys().add(new QueryModel.OrderBy(dimensionAlias(r,i),"ASC"));}for(var f:r.filters())model.addFilter(f.field(),f.operator(),Set.of("IS_NULL","IS_NOT_NULL").contains(f.operator())?null:f.value());}
 static String filterNotice(Request request){return request.filters().isEmpty()?"无额外聚合前筛选。":"聚合前筛选："+request.filters().stream().map(f->f.field()+" "+f.operator()+" "+Objects.toString(f.value(),"")).collect(java.util.stream.Collectors.joining("；"))+"。";}
 private void check(){caps.require("bi:ai:use");if(!enabled)throw new BiAccessException(403,"AI业务尚未启用");}
 public List<Map<String,Object>> fields(long id){check();return queries.datasetFields(id).stream().filter(field->!AiSecretFilter.sensitiveName(Objects.toString(field.get("name"),""))&&!AiSecretFilter.sensitiveName(Objects.toString(field.get("showName"),""))).limit(200).map(this::publicField).toList();}
 private Map<String,Object> publicField(Map<String,Object> field){return Map.of("name",Objects.toString(field.get("name"),""),"label",Objects.toString(field.get("showName"),Objects.toString(field.get("name"),"")),"type",Objects.toString(field.get("type"),""));}
 public Map<String,Object> plan(Request request){
  check();if(request==null||request.datasetId()==null||request.datasetId()<1||request.limit()==null||request.limit()<1||request.limit()>100)throw new IllegalArgumentException("请选择数据集，行数上限为1～100");
  if(request.multi()&&(request.dimension()!=null&&!request.dimension().isBlank()||request.measure()!=null&&!request.measure().isBlank()||request.aggregation()!=null&&!request.aggregation().isBlank()))throw new IllegalArgumentException("不能混用单值与多维计划");
  if(dimensionFields(request).size()>3||measureFields(request).isEmpty()||measureFields(request).size()>3||new HashSet<>(dimensionFields(request)).size()!=dimensionFields(request).size()||new HashSet<>(measureFields(request)).size()!=measureFields(request).size())throw new IllegalArgumentException("最多3个不重复分组和1～3个不重复度量口径");
  for(var spec:measureFields(request))if(spec==null||!Set.of("SUM","AVG","MIN","MAX","COUNT","COUNT_DISTINCT").contains(Objects.toString(spec.aggregation(),"")))throw new IllegalArgumentException("请选择支持的聚合方式");
  if(request.sortOrder()!=null&&!request.sortOrder().isBlank()&&!Set.of("ASC","DESC").contains(request.sortOrder()))throw new IllegalArgumentException("排序方向仅支持ASC或DESC");
  if(request.sortMeasureIndex()!=null&&(request.sortMeasureIndex()<0||request.sortMeasureIndex()>=measureFields(request).size()||request.sortOrder()==null||request.sortOrder().isBlank()))throw new IllegalArgumentException("请选择排序计划中的有效度量及方向");
  var fields=fields(request.datasetId());var byName=new HashMap<String,Map<String,Object>>();for(var field:fields)byName.put((String)field.get("name"),field);
  for(var spec:measureFields(request)){var measure=byName.get(spec.field());if(measure==null)throw new BiAccessException(403,"度量字段不可用");if(Set.of("SUM","AVG").contains(spec.aggregation())&&!Objects.toString(measure.get("type"),"").toUpperCase(Locale.ROOT).matches(".*(INT|DECIMAL|NUMERIC|DOUBLE|FLOAT|REAL|NUMBER).*"))throw new IllegalArgumentException("求和或平均仅支持数值字段");}
  for(var d:dimensionFields(request))if(!byName.containsKey(d))throw new BiAccessException(403,"分组字段不可用");
  if(request.filters().size()>5)throw new IllegalArgumentException("最多5项聚合前筛选");for(var filter:request.filters()){if(filter==null||!byName.containsKey(filter.field()))throw new BiAccessException(403,"筛选字段不可用");if(!Set.of("EQ","NE","GT","GTE","LT","LTE","LIKE","IS_NULL","IS_NOT_NULL").contains(Objects.toString(filter.operator(),"")))throw new IllegalArgumentException("不支持的筛选操作符");boolean noValue=Set.of("IS_NULL","IS_NOT_NULL").contains(filter.operator());if(noValue?filter.value()!=null&&!filter.value().isEmpty():filter.value()==null||filter.value().length()>200)throw new IllegalArgumentException("请提供200字以内的筛选值；空值操作不接受额外值");}var model=model(request);
  try{queries.compileOnly(model);}catch(BiAccessException denied){throw denied;}catch(RuntimeException invalid){throw new IllegalArgumentException("查询计划未通过校验，请检查字段、数据集参数和业务口径");} // Never expose SQL or source details.
  check();if(!fields.equals(fields(request.datasetId())))throw new BiAccessException(403,"字段权限或定义已变化，请重新规划");
  var assessment=relations==null?null:relations.assess(request.datasetId(),fields);
  var output=new LinkedHashMap<String,Object>(Map.of("filters",request.filters(),"status","validated","datasetId",request.datasetId(),"dimension",Objects.toString(request.dimension(),""),"measure",Objects.toString(request.measure(),""),"aggregation",Objects.toString(request.aggregation(),""),"limit",request.limit(),"executed",false,"reference","/bi-admin/asset-evidence/dataset/"+request.datasetId(),"notice",filterNotice(request)+"仅完成字段和查询编译校验，尚未取数。聚合是否符合业务口径及关联粒度仍需确认；行数上限不代表完整结果。"));if(request.multi()){output.put("dimensions",request.dimensions());output.put("measures",request.measures());output.put("notice",output.get("notice")+" 多维结果为同一授权数据集上的聚合；排序依据所选度量（未指定时为第一个），同值按各分组升序；不会自动关联其他资产。");}output.put("sortOrder",Objects.toString(request.sortOrder(),""));output.put("sortMeasureIndex",request.sortMeasureIndex()==null?0:request.sortMeasureIndex());if(request.sortOrder()!=null&&!request.sortOrder().isBlank())output.put("notice",output.get("notice")+"按第"+((request.sortMeasureIndex()==null?0:request.sortMeasureIndex())+1)+"个度量"+(request.sortOrder().equals("DESC")?"降序":"升序")+"，同值按分组升序；最多返回"+request.limit()+"行，不扩展为完整业务排名。");if(assessment!=null){output.put("relationshipAssessment",assessment);output.put("notice",output.get("notice")+" "+assessment.get("notice"));}return output;
 }
}
