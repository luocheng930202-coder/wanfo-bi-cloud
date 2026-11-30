package com.wanfo.bi.ai;

import java.text.Normalizer;
import java.util.*;

/** Request-local lexical fusion. Character overlap is not an embedding or semantic similarity. */
final class AiDocumentRetrieval {
 private AiDocumentRetrieval(){}
 static final String METHOD="关键词与字符相似度两路召回、融合排序，正文优先并过滤重复片段；非语义向量检索，排序不是回答可信度。";
 record Passage(String id,String title,String text){}
 record Hit(String id,double bm25,double character,double fusion,boolean bodyMatch,boolean phrase,List<String> reasons){}
 private record Features(Passage passage,int[] counts,int[] titleCounts,int length,double characters,int[] grams,boolean phrase){}
 private static String normalize(String value){return Normalizer.normalize(Objects.toString(value,""),Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").strip();}
 private static Map<String,Integer> words(String value){
  var result=new HashMap<String,Integer>();
  for(String word:normalize(value).split("[^\\p{L}\\p{N}]+")){
   if(word.isBlank())continue;
   int[] points=word.codePoints().toArray();boolean han=word.codePoints().anyMatch(p->Character.UnicodeScript.of(p)==Character.UnicodeScript.HAN);
   if(!han){result.merge(word,1,Integer::sum);continue;}
   if(points.length==1)continue;
   for(int i=0;i<points.length-1;i++)result.merge(new String(points,i,2),1,Integer::sum);
  }
  return result;
 }
 private static Map<String,Integer> grams(String value){
  int[] points=normalize(value).replaceAll("[^\\p{L}\\p{N}]","").codePoints().toArray();var result=new HashMap<String,Integer>();
  for(int i=0;i<points.length-1;i++)result.merge(new String(points,i,2),1,Integer::sum);return result;
 }
 private static int[] counts(List<String> terms,Map<String,Integer> values){int[] result=new int[terms.size()];for(int i=0;i<result.length;i++)result[i]=values.getOrDefault(terms.get(i),0);return result;}
 static List<Hit> rank(String question,List<Passage> passages){
  if(passages.size()>4000)throw new IllegalArgumentException("文档片段超过检索上限");
  if(question==null||question.isBlank()||question.length()>2000||passages.isEmpty())return List.of();
  var queryWords=new ArrayList<>(words(question).keySet());Collections.sort(queryWords);if(queryWords.size()>100)queryWords=new ArrayList<>(queryWords.subList(0,100));
  var queryGrams=grams(question);var gramKeys=new ArrayList<>(queryGrams.keySet());Collections.sort(gramKeys);if(gramKeys.size()>256)gramKeys=new ArrayList<>(gramKeys.subList(0,256));
  if(queryWords.isEmpty()&&gramKeys.isEmpty())return List.of();
  var features=new ArrayList<Features>();int[] frequencies=new int[queryWords.size()];double totalLength=0;
  String phrase=normalize(question).replaceAll("[\\p{P}\\s]+","");
  for(var passage:passages){
   if(passage.id()==null||passage.title()==null||passage.text()==null||passage.text().length()>1200||passage.title().length()>100)throw new IllegalArgumentException("文档片段无效");
   var body=words(passage.text());var title=words(passage.title());int[] values=counts(queryWords,body),titleValues=counts(queryWords,title);for(int i=0;i<values.length;i++)if(values[i]>0||titleValues[i]>0)frequencies[i]++;
   var characterValues=grams(passage.text());int length=Math.max(1,body.values().stream().mapToInt(Integer::intValue).sum());totalLength+=length;
   boolean exact=phrase.codePointCount(0,phrase.length())>=2&&normalize(passage.text()).replaceAll("[\\p{P}\\s]+","").contains(phrase);
   features.add(new Features(passage,values,titleValues,length,characterValues.values().stream().mapToInt(Integer::intValue).sum(),counts(gramKeys,characterValues),exact));
  }
  double average=totalLength/features.size();int queryGramLength=gramKeys.stream().mapToInt(queryGrams::get).sum();var candidates=new ArrayList<Hit>();
  for(var feature:features){double bm25=0;boolean body=false,title=false;
   for(int i=0;i<frequencies.length;i++){double tf=feature.counts()[i]+2.0*feature.titleCounts()[i];if(feature.counts()[i]>0)body=true;if(feature.titleCounts()[i]>0)title=true;if(tf==0)continue;double idf=Math.log(1+(features.size()-frequencies[i]+0.5)/(frequencies[i]+0.5));bm25+=idf*(tf*2.2)/(tf+1.2*(0.25+0.75*feature.length()/average));}
   double intersection=0;for(int i=0;i<gramKeys.size();i++)intersection+=Math.min(queryGrams.get(gramKeys.get(i)),feature.grams()[i]);double character=intersection/Math.max(1,queryGramLength)>=0.5?2*intersection/Math.max(1,queryGramLength+feature.characters()):0;
   if(bm25<=0&&character<=0)continue;
   var reasons=new ArrayList<String>();if(body)reasons.add("正文关键词");if(title)reasons.add("标题关键词");if(character>0)reasons.add("字符二元组重叠");if(feature.phrase())reasons.add("正文完整短语");
   candidates.add(new Hit(feature.passage().id(),bm25,character,0,body||character>0,feature.phrase(),List.copyOf(reasons)));
  }
  var lexical=new ArrayList<>(candidates);lexical.removeIf(hit->hit.bm25()<=0);lexical.sort(Comparator.comparingDouble(Hit::bm25).reversed().thenComparing(Hit::id));
  var character=new ArrayList<>(candidates);character.removeIf(hit->hit.character()<=0);character.sort(Comparator.comparingDouble(Hit::character).reversed().thenComparing(Hit::id));
  var fused=new HashMap<String,Double>();for(var lane:List.of(lexical,character))for(int i=0;i<lane.size();i++)fused.merge(lane.get(i).id(),1.0/(60+i+1),Double::sum);
  boolean anyBody=candidates.stream().anyMatch(Hit::bodyMatch);var result=new ArrayList<Hit>();for(var hit:candidates)if(!anyBody||hit.bodyMatch())result.add(new Hit(hit.id(),hit.bm25(),hit.character(),fused.getOrDefault(hit.id(),0.0),hit.bodyMatch(),hit.phrase(),hit.reasons()));
  result.sort(Comparator.comparing(Hit::phrase).reversed().thenComparing(Comparator.comparingDouble(Hit::fusion).reversed()).thenComparing(Hit::id));return List.copyOf(result);
 }
 static boolean duplicate(String left,String right){
  String a=normalize(left),b=normalize(right);if(a.equals(b))return true;var aa=words(a).keySet();var bb=words(b).keySet();if(aa.isEmpty()||bb.isEmpty())return false;var union=new HashSet<>(aa);union.addAll(bb);var intersection=new HashSet<>(aa);intersection.retainAll(bb);return intersection.size()/(double)union.size()>=0.92;
 }
}
