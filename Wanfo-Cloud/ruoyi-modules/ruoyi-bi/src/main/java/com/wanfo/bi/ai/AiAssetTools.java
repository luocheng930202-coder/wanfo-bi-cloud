package com.wanfo.bi.ai;

import com.wanfo.bi.service.*;
import com.wanfo.bi.security.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

/** Authorized metadata only. Never executes model SQL or follows model URLs. */
@Service
public class AiAssetTools {
 private final CatalogAssetService catalog; private final LineageGraphService lineage;
 private final ResourceImpactService impact; private final AiReadTools metrics;
 private final CapabilityProvider caps; private final CurrentActorProvider actors; private final AiSecretFilter secrets;
 private final AiSupplementaryAssets supplementary;private final AiDatasetMetadata datasetMetadata;private final boolean enabled;
 public AiAssetTools(CatalogAssetService catalog,LineageGraphService lineage,ResourceImpactService impact,AiReadTools metrics,
 CapabilityProvider caps,CurrentActorProvider actors,AiSecretFilter secrets,AiSupplementaryAssets supplementary,AiDatasetMetadata datasetMetadata,@Value("${bi.ai.enabled:false}") boolean enabled) {
  this.catalog=catalog;this.lineage=lineage;this.impact=impact;this.metrics=metrics;this.caps=caps;this.actors=actors;this.secrets=secrets;this.enabled=enabled;this.supplementary=supplementary;this.datasetMetadata=datasetMetadata;
 }
 private void check(){caps.require("bi:ai:use");actors.currentActor();if(!enabled)throw new BiAccessException(403,"AI业务尚未启用");}
 private Map<String,Object> ref(String type,long id,String name,String href){return Map.of("type",type,"id",id,"name",name,"href","/bi-admin/asset-evidence/"+type+"/"+id);}
 @SuppressWarnings("unchecked")
 public Map<String,Object> search(String query) {
  check();String q=query==null?"":query.strip();if(q.length()>200)throw new IllegalArgumentException("搜索内容最多200字");
  var results=new ArrayList<Map<String,Object>>();
  for(var row:impact.search(q)){String type=(String)row.get("type");long id=((Number)row.get("id")).longValue();results.add(ref(type,id,(String)row.get("name"),"/bi-admin/"+type+"?id="+id));}
  if(caps.has("bi:datasource:model"))for(String kind:List.of("BI_RESOURCE","CONNECTOR")) {
   var found=catalog.search(kind,null,null,null,q,1,50);
   for(var row:(List<Map<String,Object>>)found.get("items")){long id=((Number)row.get("id")).longValue();results.add(ref("catalog",id,Objects.toString(row.get("name"),"资产"),"/bi-admin/catalog?assetId="+id));}
  }
  for(var row:supplementary.search(q)){String type=(String)row.get("type");long id=((Number)row.get("id")).longValue();results.add(ref(type,id,(String)row.get("name"),""));}
  if(caps.has("bi:metric:list")){
   var found=metrics.execute(new AiReadTools.Request("searchMetrics",q,null));
   for(var row:(List<Map<String,Object>>)found.get("data")){long id=((Number)row.get("id")).longValue();results.add(ref("metric",id,Objects.toString(row.get("name"),"指标"),"/bi-admin/metric?id="+id));}
  }
  return Map.of("items",secrets.sanitize(results.stream().limit(100).toList()),"notice","仅检索当前权限下现有目录、资源和已发布指标；最多返回100项，请用具体关键词缩小范围；未登记或无权访问的资产不在结果中。目录详情沿用原目录权限。");
 }
 @SuppressWarnings("unchecked")
 private Map<String,Object> bounded(Map<String,Object> graph){
  var out=new LinkedHashMap<>(graph);var raw=(List<Map<String,Object>>)graph.getOrDefault("nodes",List.of());
  var nodes=new ArrayList<Map<String,Object>>();var ids=new HashSet<Object>();
  for(var node:raw.stream().limit(40).toList()){var safe=new LinkedHashMap<String,Object>();for(String key:List.of("id","key","type","assetType","name","status","currentVersionId"))if(node.get(key)!=null)safe.put(key,node.get(key));nodes.add(safe);ids.add(node.containsKey("key")?node.get("key"):node.get("id"));}
  var rawEdges=(List<Map<String,Object>>)graph.getOrDefault("edges",List.of());
  var edges=rawEdges.stream().filter(edge->ids.contains(edge.containsKey("source")?edge.get("source"):edge.get("sourceAssetId"))&&ids.contains(edge.containsKey("target")?edge.get("target"):edge.get("targetAssetId"))).limit(80).toList();
  out.put("nodes",nodes);out.put("edges",edges);if(graph.get("downstream") instanceof List<?> downstream)out.put("downstream",downstream.stream().filter(ids::contains).toList());
  out.put("truncated",Boolean.TRUE.equals(graph.get("truncated"))||raw.size()>nodes.size()||rawEdges.size()>edges.size());out.put("evidenceLimits",Map.of("nodes",40,"edges",80));return out;
 }
 public Map<String,Object> evidence(String type,long id) {
  check();if(id<1)throw new IllegalArgumentException("资产ID无效");
  if("personal".equals(type)){if(id!=1)throw new IllegalArgumentException("对话模式无效");return Map.of("mode","personal","notice","日常对话和个人知识模式，未检索业务资产或查询数据。个人资料不能作为数据库实时事实。","references",List.of());}
  Map<String,Object> result=new LinkedHashMap<>();result.put("assetType",type);result.put("assetId",id);
  if("catalog".equals(type)) {
   var detail=catalog.detail(id);var safe=new LinkedHashMap<String,Object>();
   for(String key:List.of("id","assetType","name","description","status","currentVersionId"))if(detail.get(key)!=null)safe.put(key,detail.get(key));
   result.put("definition",safe);result.put("upstream",bounded(lineage.graph(id,"upstream",3,false)));result.put("downstream",bounded(lineage.graph(id,"downstream",3,false)));
   result.put("reference",ref(type,id,Objects.toString(detail.get("name"),"资产"),"/bi-admin/catalog?assetId="+id));
  } else if("metric".equals(type)) {
   result.put("definition",metrics.execute(new AiReadTools.Request("getMetricDefinition",null,id)));
   result.put("reference",ref(type,id,"指标 #"+id,"/bi-admin/metric?id="+id));
  } else if(Set.of("datasource","dataset","chart","dashboard").contains(type)) {
   var graph=bounded(impact.graph(type,id));result.put("relations",graph);
   if("dataset".equals(type))result.put("definition",datasetMetadata.describe(id));
   result.put("reference",ref(type,id,"资产 #"+id,"/bi-admin/"+type+"?id="+id));
  } else if(Set.of("pipeline","form","metric-set","data-api").contains(type)){var definition=new LinkedHashMap<>(supplementary.evidence(type,id));if(definition.get("source") instanceof Map<?,?> source&&source.get("nodes")!=null)definition.put("source",bounded((Map<String,Object>)source));result.put("definition",definition);result.put("reference",ref(type,id,"资产 #"+id,""));}
  else throw new IllegalArgumentException("不支持的资产类型");
  var refs=new ArrayList<Object>();refs.add(result.get("reference"));
  for(String direction:List.of("upstream","downstream"))if(result.get(direction) instanceof Map<?,?> graph&&graph.get("nodes") instanceof List<?> nodes)for(Object item:nodes)if(item instanceof Map<?,?> node&&node.get("id") instanceof Number number)refs.add(ref("catalog",number.longValue(),Objects.toString(node.get("name"),"资产"),""));
  Object resourceGraph=result.get("relations");
  if(result.get("definition") instanceof Map<?,?> definition&&definition.get("source") instanceof Map<?,?> source){if(source.get("nodes")!=null)resourceGraph=source;else if(source.get("data") instanceof Map<?,?> metric&&metric.get("id") instanceof Number number)refs.add(ref("metric",number.longValue(),Objects.toString(metric.get("name"),"指标"),""));}
  if(resourceGraph instanceof Map<?,?> graph&&graph.get("nodes") instanceof List<?> nodes)for(Object item:nodes)if(item instanceof Map<?,?> node&&node.get("id") instanceof Number number)refs.add(ref(Objects.toString(node.get("type")),number.longValue(),Objects.toString(node.get("name"),"资产"),""));
  result.put("references",refs);
  result.put("notice","资料只说明当前可见的已登记来源和依赖。缺少关系不代表不存在；影响范围受权限、采集完整性和遍历边界限制，不代表删除或修改许可。不得推测隐藏节点或业务数值。");
  return (Map<String,Object>)secrets.sanitize(result);
 }
}
