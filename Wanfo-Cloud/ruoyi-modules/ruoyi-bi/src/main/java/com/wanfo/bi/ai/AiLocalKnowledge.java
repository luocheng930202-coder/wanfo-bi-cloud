package com.wanfo.bi.ai;
import com.wanfo.bi.security.CurrentActorProvider;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
/** Calls only a loopback inference process with the current authorized candidate set. No global document search. */
@Service
public class AiLocalKnowledge {
 static final String EMBEDDING="e8f8c211226b894fcb81acc59f3b34ba3efd5f42",RERANKER="1427fd652930e4ba29e8149678df786c240d8825";
 private final boolean enabled;private final URI base;private final CurrentActorProvider actors;private final ObjectMapper json=new ObjectMapper();
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
 public AiLocalKnowledge(@Value("${bi.ai.local.enabled:false}") boolean enabled,@Value("${bi.ai.local.base-url:http://127.0.0.1:19216}") String base,CurrentActorProvider actors){this.enabled=enabled;this.actors=actors;this.base=URI.create(base);if(!"http".equals(this.base.getScheme())||!Set.of("127.0.0.1","[::1]","::1").contains(Objects.toString(this.base.getHost(),""))||this.base.getUserInfo()!=null||this.base.getQuery()!=null||this.base.getFragment()!=null||!Set.of("","/").contains(Objects.toString(this.base.getPath(),"")))throw new IllegalArgumentException("本地知识组件地址须为本机HTTP根地址");}
 record Ranked(List<AiDocumentRetrieval.Hit> hits,String method){}
 @SuppressWarnings("unchecked") private Map<String,Object> post(String path,Object payload){
  if(!enabled)throw new IllegalStateException("本地知识组件未启用");
  try{String body=json.writeValueAsString(payload);if(body.getBytes(StandardCharsets.UTF_8).length>8*1024*1024)throw new IllegalArgumentException("本地处理内容超限");
   var request=HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(90)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body,StandardCharsets.UTF_8)).build();
   var response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());try(var stream=response.body()){int limit=path.equals("/ocr-pdf")?512*1024:65536;byte[] bytes=stream.readNBytes(limit+1);if(response.statusCode()!=200||bytes.length>limit)throw new IllegalStateException("本地组件不可用");return json.readValue(new String(bytes,StandardCharsets.UTF_8),Map.class);}
  }catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IllegalStateException("本地处理已中断");}catch(Exception failure){throw new IllegalStateException("本地知识组件未完成处理");}
 }
 private String namespace(){try{var actor=actors.currentActor();return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((actor.source()+":"+actor.userId()).getBytes(StandardCharsets.UTF_8)));}catch(Exception failure){throw new IllegalStateException("本地检索身份不可用");}}
 private boolean revision(Map<?,?> models,String role,String revision){return models.get(role) instanceof Map<?,?> model&&revision.equals(model.get("revision"))&&("embedding".equals(role)?"sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2":"cross-encoder/mmarco-mMiniLMv2-L12-H384-v1").equals(model.get("repository"));}
 Ranked rank(String question,List<AiDocumentRetrieval.Passage> passages){
  var lexical=AiDocumentRetrieval.rank(question,passages);if(!enabled||passages.isEmpty())return new Ranked(lexical,AiDocumentRetrieval.METHOD);
  try{var result=post("/rank",Map.of("namespace",namespace(),"question",question,"passages",passages));
   if(!(result.get("dimension") instanceof Number dimension)||dimension.intValue()!=384||!(result.get("models") instanceof Map<?,?> models)||!revision(models,"embedding",EMBEDDING)||!revision(models,"reranker",RERANKER)||!(result.get("hits") instanceof List<?> raw)||raw.size()>40)throw new IllegalArgumentException("本地模型版本或维度不符");
   var allowed=new HashSet<String>();passages.forEach(p->allowed.add(p.id()));var scores=new HashMap<String,Double>();var prior=new HashMap<String,AiDocumentRetrieval.Hit>();
   for(int i=0;i<lexical.size();i++){var hit=lexical.get(i);prior.put(hit.id(),hit);scores.put(hit.id(),1.0/(61+i));}
   var seen=new HashSet<String>();int position=0;
   for(Object value:raw){if(!(value instanceof Map<?,?> hit)||!(hit.get("id") instanceof String id)||!allowed.contains(id)||!seen.add(id)||!(hit.get("cosine") instanceof Number cosine)||!Double.isFinite(cosine.doubleValue())||cosine.doubleValue()<0.2||cosine.doubleValue()>1.0001||!(hit.get("rerank") instanceof Number relevance)||!Double.isFinite(relevance.doubleValue())||relevance.doubleValue()<0)throw new IllegalArgumentException("本地检索返回越界");scores.merge(id,1.0/(61+position++),Double::sum);}
   var output=new ArrayList<AiDocumentRetrieval.Hit>();for(var entry:scores.entrySet()){var old=prior.get(entry.getKey());var reasons=new ArrayList<String>(old==null?List.of():old.reasons());if(seen.contains(entry.getKey()))reasons.add("本机384维语义召回与交叉编码重排（相关性不等于回答可信度）");output.add(new AiDocumentRetrieval.Hit(entry.getKey(),old==null?0:old.bm25(),old==null?0:old.character(),entry.getValue(),true,old!=null&&old.phrase(),List.copyOf(reasons)));}
   output.sort(Comparator.comparing(AiDocumentRetrieval.Hit::phrase).reversed().thenComparing(Comparator.comparingDouble(AiDocumentRetrieval.Hit::fusion).reversed()).thenComparing(AiDocumentRetrieval.Hit::id));
   return new Ranked(List.copyOf(output),"本机语义向量与关键词融合、交叉编码重排；384维，模型与版本已复核。候选先按当前账号权限筛选，返回来源再次复核。输入有模型长度上限，排序不是可信度或完整召回保证。");
  }catch(RuntimeException unavailable){return new Ranked(lexical,"本地语义组件不可用或版本/维度不符，本次明确降级："+AiDocumentRetrieval.METHOD);}
 }
 Map<String,Object> operationalHealth(){
  if(!enabled)return Map.of("configured",false,"available",false);
  try{var request=HttpRequest.newBuilder(base.resolve("/health")).timeout(Duration.ofSeconds(3)).GET().build();var response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());try(var stream=response.body()){byte[] bytes=stream.readNBytes(32769);if(response.statusCode()!=200||bytes.length>32768)throw new IllegalStateException();var health=json.readValue(new String(bytes,StandardCharsets.UTF_8),Map.class);if(!"UP".equals(health.get("status"))||!(health.get("dimension") instanceof Number dimension)||dimension.intValue()!=384||!(health.get("models") instanceof Map<?,?> modelInfo)||!revision(modelInfo,"embedding",EMBEDDING)||!revision(modelInfo,"reranker",RERANKER))throw new IllegalStateException();var result=new LinkedHashMap<String,Object>();result.put("configured",true);result.put("available",true);if(health.get("vectorStore") instanceof Map<?,?> store){for(String key:List.of("entries","capacity","persistentHits","corruptEntries"))if(store.get(key) instanceof Number value&&value.longValue()>=0)result.put(key,value.longValue());}return result;}}
  catch(InterruptedException interrupted){Thread.currentThread().interrupt();return Map.of("configured",true,"available",false);}
  catch(Exception unavailable){return Map.of("configured",true,"available",false);}
 }
 List<String> ocrPdf(byte[] document,List<String> extracted){
  var selected=new ArrayList<Integer>();for(int i=0;i<extracted.size();i++)if(extracted.get(i).strip().length()<20)selected.add(i+1);
  if(selected.isEmpty())return extracted;
  if(selected.size()>10)throw new IllegalArgumentException("需OCR的页面超过10页，请拆分PDF后导入");
  var response=post("/ocr-pdf",Map.of("pdf",Base64.getEncoder().encodeToString(document),"pages",selected));
  if(!"tesseract-chi_sim+eng".equals(response.get("engine"))||!(response.get("physicalPages") instanceof Number count)||count.intValue()!=extracted.size()||!(response.get("pages") instanceof List<?> pages)||pages.size()!=selected.size())throw new IllegalArgumentException("PDF OCR页码依据不符");
  var output=new ArrayList<>(extracted);var seen=new HashSet<Integer>();
  for(Object raw:pages){if(!(raw instanceof Map<?,?> page)||!(page.get("page") instanceof Number number)||number.doubleValue()!=number.intValue()||!selected.contains(number.intValue())||!seen.add(number.intValue())||!(page.get("text") instanceof String text)||text.length()>20000||text.indexOf('\0')>=0)throw new IllegalArgumentException("PDF OCR页面返回无效");if(!text.isBlank())output.set(number.intValue()-1,text);}
  if(output.stream().mapToInt(String::length).sum()>100000)throw new IllegalArgumentException("PDF OCR文字超过100000字符");
  return List.copyOf(output);
 }
 @SuppressWarnings("unchecked") Map<String,Object> ocr(byte[] image,AiSecretFilter secrets){
  if(image==null||image.length==0||image.length>2*1024*1024)throw new IllegalArgumentException("请选择2MB以内图片");
  var result=post("/ocr",Map.of("image",Base64.getEncoder().encodeToString(image)));if(!(result.get("text") instanceof String text)||text.length()>20000||!"tesseract-chi_sim+eng".equals(result.get("engine")))throw new IllegalArgumentException("OCR返回格式无效");
  String safe=(String)secrets.sanitize(text);if(safe.isBlank())throw new IllegalArgumentException("图片未识别出可用文字，请核对清晰度");
  var chunks=new LinkedHashMap<String,Object>(AiDocumentChunks.preview(safe));var pages=new ArrayList<Map<String,Object>>();for(var item:(List<Map<String,Object>>)chunks.get("chunks")){var page=new LinkedHashMap<String,Object>(item);page.put("page",1);page.put("reference",chunks.get("fingerprint")+":page:1:"+item.get("start")+":"+item.get("end"));pages.add(Collections.unmodifiableMap(page));}chunks.put("chunks",List.copyOf(pages));chunks.put("pages",1);chunks.put("locationNotice","图片OCR仅记录物理页1及识别后文字区间，不是版面坐标；可能误识别，保存前必须人工核对。");chunks.put("notice","仅本机OCR文字预览，未保存、发布或调用外部模型，不保留原图片。识别结果需人工校对；确认后才可另存资料草稿。");return chunks;
 }
}
