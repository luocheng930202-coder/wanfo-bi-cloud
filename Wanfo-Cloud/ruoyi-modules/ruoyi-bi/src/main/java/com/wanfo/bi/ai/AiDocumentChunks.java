package com.wanfo.bi.ai;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** UTF-16 offsets into normalized, filtered extracted text, never claimed as original file pages. */
final class AiDocumentChunks {
 private AiDocumentChunks(){}
 static Map<String,Object> preview(String text){
  if(text==null||text.isBlank()||text.length()>100000)throw new IllegalArgumentException("长文文字须在1～100000字符内");
  String digest;try{digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException("文档指纹不可用");}
  var chunks=new ArrayList<Map<String,Object>>();int start=0;
  while(start<text.length()){
   int end=Math.min(text.length(),start+1200);if(end<text.length()&&Character.isLowSurrogate(text.charAt(end)))end--;
   if(end<text.length()){int boundary=text.lastIndexOf('\n',end-1);if(boundary>=start+600)end=boundary+1;}
   chunks.add(Map.of("index",chunks.size()+1,"start",start,"end",end,"text",text.substring(start,end),"reference",digest+":"+start+":"+end));
   if(chunks.size()>200)throw new IllegalArgumentException("文档分块超过上限，请拆分文件");
   if(end==text.length())break;start=end-100;if(start>0&&Character.isLowSurrogate(text.charAt(start)))start--;
  }
  return Map.of("fingerprint",digest,"characters",text.length(),"chunks",List.copyOf(chunks),"offsetUnit","UTF-16","locationNotice","区间为规范化且敏感内容过滤后的提取文字，起点包含、终点不包含；不是原文件页码或原始字节位置。");
 }
}
