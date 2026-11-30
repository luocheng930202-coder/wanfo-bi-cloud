package com.wanfo.bi.ai;
import com.sun.net.httpserver.HttpServer;
import com.wanfo.bi.security.BiActor;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
class AiLocalKnowledgeTest {
 final ObjectMapper json=new ObjectMapper();final List<AiDocumentRetrieval.Passage> passages=List.of(new AiDocumentRetrieval.Passage("a:1","采购协议","学校支出与采购金额的定义"));
 Map<String,Object> models(){return Map.of("embedding",Map.of("revision",AiLocalKnowledge.EMBEDDING,"repository","sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"),"reranker",Map.of("revision",AiLocalKnowledge.RERANKER,"repository","cross-encoder/mmarco-mMiniLMv2-L12-H384-v1"));}
 AiLocalKnowledge client(boolean enabled,int port){return new AiLocalKnowledge(enabled,"http://127.0.0.1:"+port,()->new BiActor("test",7L,"PRIVATE_USER",1L,Set.of()));}
 interface Run {void accept(AiLocalKnowledge client,AtomicReference<String> request)throws Exception;}
 void server(int status,Object body,Run run)throws Exception{
  var last=new AtomicReference<String>();var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/",exchange->{last.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));byte[] bytes=json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});server.start();try{run.accept(client(true,server.getAddress().getPort()),last);}finally{server.stop(0);}
 }
 @Test void disabledKeepsLexicalMethodAndRequiresNoRuntime(){var result=client(false,1).rank("采购",passages);assertEquals(AiDocumentRetrieval.METHOD,result.method());assertFalse(result.hits().isEmpty());}
 @Test void rejectsRemoteAndRedirectableAddresses(){for(String address:List.of("https://example.com","http://localhost:19216","http://127.0.0.1/a","http://user@127.0.0.1","http://127.0.0.1/?q=x"))assertThrows(IllegalArgumentException.class,()->new AiLocalKnowledge(true,address,()->null));}
 @Test void semanticHitIsWhitelistedAndVersioned()throws Exception{server(200,Map.of("models",models(),"dimension",384,"hits",List.of(Map.of("id","a:1","cosine",0.8,"rerank",2))), (client,request)->{var result=client.rank("费用出处",passages);assertEquals(1,result.hits().size());assertTrue(result.method().contains("384维"));assertTrue(result.hits().get(0).reasons().toString().contains("本机"));assertFalse(request.get().contains("PRIVATE_USER"));assertTrue(request.get().contains("namespace"));});}
 @Test void unknownCandidateOrWrongDimensionCannotEnterEvidence()throws Exception{for(Object body:List.of(Map.of("models",models(),"dimension",384,"hits",List.of(Map.of("id","other-private-document","cosine",0.8,"rerank",2))),Map.of("models",models(),"dimension",768,"hits",List.of()))){server(200,body,(client,request)->{var result=client.rank("采购",passages);assertTrue(result.method().contains("降级"));assertFalse(result.hits().toString().contains("other-private"));});}}
 @Test void unavailableOrModelMismatchHasExplicitFallback()throws Exception{server(503,Map.of("detail","private internal path"),(client,request)->{var result=client.rank("采购",passages);assertTrue(result.method().contains("不可用"));assertFalse(result.method().contains("private internal"));});server(200,Map.of("models",Map.of(),"dimension",384,"hits",List.of()),(client,request)->assertTrue(client.rank("采购",passages).method().contains("降级")));}
 @Test void ocrDoesNotSaveAndFiltersSensitiveText()throws Exception{server(200,Map.of("text","采购协议：仅供验收。 api_key=sk-123456789012345678901234567890","engine","tesseract-chi_sim+eng"),(client,request)->{var result=client.ocr(new byte[]{1,2},new AiSecretFilter());assertEquals(1,result.get("pages"));assertTrue(result.get("chunks").toString().contains(":page:1:"));assertTrue(result.get("notice").toString().contains("未保存"));assertFalse(result.toString().contains("sk-123456789012345678901234567890"));assertFalse(result.toString().contains("image="));});}
 @Test void scannedPdfKeepsPhysicalPageMappingAndTextPages()throws Exception{server(200,Map.of("engine","tesseract-chi_sim+eng","physicalPages",3,"pages",List.of(Map.of("page",2,"text","第二页识别文字"),Map.of("page",3,"text",""))),(client,request)->{var pages=client.ocrPdf(new byte[]{1,2},List.of("Existing sufficiently long text page with evidence.","",""));assertEquals("第二页识别文字",pages.get(1));assertTrue(pages.get(0).contains("Existing"));assertEquals("",pages.get(2));assertTrue(request.get().contains("[2,3]"));});}
 @Test void wrongOrRepeatedPdfPageFailsWithoutPartialText()throws Exception{for(Object response:List.of(Map.of("engine","tesseract-chi_sim+eng","physicalPages",2,"pages",List.of(Map.of("page",1,"text","unexpected"))),Map.of("engine","tesseract-chi_sim+eng","physicalPages",2,"pages",List.of(Map.of("page",2,"text","one"),Map.of("page",2,"text","two"))))){server(200,response,(client,request)->assertThrows(IllegalArgumentException.class,()->client.ocrPdf(new byte[]{1,2},List.of("Existing sufficiently long text page.",""))));}}
 @Test void pdfOcrLimitAndDisabledFailWithoutRemoteWork(){var client=client(false,1);assertThrows(IllegalArgumentException.class,()->client.ocrPdf(new byte[]{1},Collections.nCopies(11,"")));assertThrows(IllegalStateException.class,()->client.ocrPdf(new byte[]{1},List.of("")));assertEquals(List.of("Text page that requires no OCR at all."),client.ocrPdf(new byte[]{1},List.of("Text page that requires no OCR at all.")));}

}
