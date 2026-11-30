package com.wanfo.bi.ai;

import com.wanfo.bi.security.BiAccessException;
import com.wanfo.bi.security.CapabilityProvider;
import com.wanfo.bi.service.ChartQueryService;
import java.util.*;
import org.springframework.stereotype.Service;

/** Registered metadata only, using the same column-policy checks as query planning. */
@Service
public class AiDatasetMetadata {
 private final ChartQueryService queries;
 private final CapabilityProvider caps;
 public AiDatasetMetadata(ChartQueryService queries,CapabilityProvider caps){this.queries=queries;this.caps=caps;}
 public Map<String,Object> describe(long dataset){
  if(!caps.has("bi:dataset:query"))return unavailable();
  List<Map<String,Object>> rows;
  try{rows=queries.datasetFields(dataset);}catch(BiAccessException denied){if(denied.getCode()!=403)throw denied;return unavailable();}
  var fields=new ArrayList<Map<String,Object>>();
  for(var row:rows.stream().limit(200).toList()){
   var safe=new LinkedHashMap<String,Object>();
   for(String key:List.of("name","showName","type","dimFlag"))if(row.get(key)!=null)safe.put(key,row.get(key));
   fields.add(safe);
  }
  return Map.of("metadataSchemaVersion",1,"available",true,"fields",List.copyOf(fields),"truncated",rows.size()>200,
   "notice","仅包含当前查询权限及列策略允许的已登记字段；不含样例值、SQL或计算公式。未查询业务数据，不证明来源完整或业务口径已认证。");
 }
 private Map<String,Object> unavailable(){return Map.of("metadataSchemaVersion",1,"available",false,"notice","当前无法提供字段证据；不推测字段、隐藏列或样例值。资产关系解释仍沿用查看权限。");}
}
