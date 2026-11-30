package com.wanfo.bi.ai;
import java.math.BigDecimal;
import java.util.*;
/** Bounded join of complete, independently authorized key aggregates; never joins raw fact rows. */
final class AiAggregateJoin {
 private AiAggregateJoin(){}
 record Combined(List<String> columns,List<Map<String,Object>> rows,int unmatchedLeft,int unmatchedRight){}
 private record Key(String kind,Object value){}
 private static Key key(Object value){
  if(value==null)return null;
  if(value instanceof Number n){try{var decimal=new BigDecimal(n.toString()).stripTrailingZeros();return new Key("number",decimal);}catch(NumberFormatException invalid){throw new IllegalArgumentException("关联键包含非有限数值");}}
  if(value instanceof String text){if(text.length()>1000)throw new IllegalArgumentException("关联键过长");return new Key("text",text);}
  if(value instanceof Boolean flag)return new Key("boolean",flag);
  throw new IllegalArgumentException("仅支持同类型的文本、数值或布尔关联键");
 }
 private static LinkedHashMap<Key,Map<String,Object>> index(List<Map<String,Object>> rows){
  if(rows==null||rows.size()>=100)throw new IllegalArgumentException("关联侧达到100行上限，无法证明键分组完整，请缩小筛选范围");
  var out=new LinkedHashMap<Key,Map<String,Object>>();String kind=null;
  for(var row:rows){if(row==null||!row.keySet().equals(Set.of("group_value","measure_value")))throw new IllegalArgumentException("关联侧不是标准键聚合结果");
   Object measure=row.get("measure_value");if(measure!=null&&!(measure instanceof Number)&&!(measure instanceof String text&&text.matches("-?[0-9]+(\\.[0-9]+)?")))throw new IllegalArgumentException("关联度量必须为数值或NULL");
   var k=key(row.get("group_value"));if(k!=null){if(kind!=null&&!kind.equals(k.kind()))throw new IllegalArgumentException("关联键类型不一致");kind=k.kind();}
   if(out.containsKey(k))throw new IllegalArgumentException("聚合键不唯一，拒绝可能放大的关联");out.put(k,row);
  }return out;
 }
 static Combined combine(List<Map<String,Object>> left,List<Map<String,Object>> right,String joinType){
  if(!Set.of("LEFT","INNER").contains(Objects.toString(joinType,"")))throw new IllegalArgumentException("仅支持LEFT或INNER键聚合关联");
  var l=index(left);var r=index(right);var kinds=new HashSet<String>();for(var k:l.keySet())if(k!=null)kinds.add(k.kind());for(var k:r.keySet())if(k!=null)kinds.add(k.kind());if(kinds.size()>1)throw new IllegalArgumentException("两侧键类型不同，不做隐式转换");
  var rows=new ArrayList<Map<String,Object>>();int missingLeft=0;var matched=new HashSet<Key>();
  for(var entry:l.entrySet()){var k=entry.getKey();var a=entry.getValue();var b=k==null?null:r.get(k);if(b==null)missingLeft++;else matched.add(k);
   if(b==null&&"INNER".equals(joinType))continue;
   var row=new LinkedHashMap<String,Object>();row.put("join_key",a.get("group_value"));row.put("left_measure",a.get("measure_value"));row.put("right_measure",b==null?null:b.get("measure_value"));row.put("matched",b!=null);rows.add(Collections.unmodifiableMap(row));
  }
  return new Combined(List.of("join_key","left_measure","right_measure","matched"),List.copyOf(rows),missingLeft,r.size()-matched.size());
 }
}
