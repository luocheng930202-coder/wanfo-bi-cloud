package com.wanfo.bi.ai;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Bounded, read-only first routing step. Search results never grant execution rights. */
@Service
public class AiAssetRouter {
 private final AiAssetTools assets;
 private static final Pattern NAME=Pattern.compile("[「“\"]([^」”\"]{1,200})[」”\"]");
 public AiAssetRouter(AiAssetTools assets){this.assets=assets;}
 public record Question(String question){}
 @SuppressWarnings("unchecked")
 public Map<String,Object> resolve(Question command){
  if(command==null||command.question()==null||command.question().isBlank()||command.question().length()>2000)
   throw new IllegalArgumentException("请输入2000字以内的问题");
  String question=command.question().strip();var matcher=NAME.matcher(question);
  String keyword;boolean quoted=false;
  if(matcher.find()){
   keyword=matcher.group(1).strip();quoted=true;
   if(matcher.find())return clarification("请一次定位一个资产，或手动检索选择。",List.of());
  }else{
   keyword=question.replaceFirst("^(请|帮我|请帮我)?(分析|解释|介绍|查找|检索|查询|查看)","")
    .replaceFirst("(的数据来源|的来源|的关系|的影响范围|的口径|是什么|来自哪里|有哪些下游)[？?。]*$","").strip();
  }
  if(keyword.isBlank()||keyword.length()>200)return clarification("请用引号标出资产名称，例如：解释「销售数据集」的数据来源。",List.of());
  var found=assets.search(keyword);
  var rows=(List<Map<String,Object>>)found.getOrDefault("items",List.of());
  // Only after an empty full-name search, try one bounded natural-language hint.
  // A hint is never proof of identity, even when it yields one candidate.
  if(rows.isEmpty()&&!quoted){
   String hint=keyword.replaceFirst("[，,；;].*$", "").replaceFirst("的(?:采购|销售|订单|设备|用餐)?数据(?:集)?$", "").strip();
   if(hint.length()>=2&&hint.length()<=200&&!hint.equals(keyword)){
    var alternatives=(List<Map<String,Object>>)assets.search(hint).getOrDefault("items",List.of());
    var candidates=new LinkedHashMap<String,Map<String,Object>>();
    for(var row:alternatives)candidates.put(row.get("type")+":"+row.get("id"),row);
    if(!candidates.isEmpty())return clarification("未找到完整名称匹配，已按关键词提供候选；请选择资产后继续，不会自动取数。",candidates.values().stream().limit(20).toList());
   }
  }
  // De-duplicate references, but never collapse same-name assets of different types or IDs.
  var unique=new LinkedHashMap<String,Map<String,Object>>();
  for(var row:rows)unique.put(row.get("type")+":"+row.get("id"),row);
  var exact=unique.values().stream().filter(row->keyword.equalsIgnoreCase(Objects.toString(row.get("name"),""))).toList();
  if(exact.size()==1&&rows.size()<100)return Map.of("status","resolved","keyword",keyword,"selected",exact.get(0),"items",List.of(exact.get(0)),"notice","已按检索结果中的同名资产定位；提问时仍会重新核对资产权限与证据。");
  return clarification(unique.isEmpty()?"未找到可见匹配资产，请换用名称关键词。":"请选择要分析的资产；检索结果可能受权限和数量上限限制。",unique.values().stream().limit(20).toList());
 }
 private Map<String,Object> clarification(String notice,List<Map<String,Object>> rows){return Map.of("status","clarify","items",rows,"notice",notice);}
}
