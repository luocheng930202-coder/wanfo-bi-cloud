package com.wanfo.bi.ai;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AiModelClientTest {
    private final AiModelClient client = new AiModelClient();
    private AiProviderConfig config(boolean enabled) {
        return new AiProviderConfig(1L,"test","MOCK",null,"mock",enabled,1,128,1);
    }
    @Test void mockDoesNotEchoBusinessInput() {
        var result=client.complete(config(true),null,"private input");
        assertTrue(result.simulated());
        assertFalse(result.text().contains("private input"));
        assertEquals(0,result.inputTokens());
    }
    @Test void disabledModelIsProbeOnly() {
        assertThrows(IllegalArgumentException.class,()->client.complete(config(false),null,"question"));
        assertTrue(client.probe(config(false),null).simulated());
    }
    @Test void invalidInputIsRejected() {
        for(String prompt:new String[]{null," ","a".repeat(65537)})
            assertThrows(IllegalArgumentException.class,()->client.complete(config(true),null,prompt));
    }
    @Test void compatibleBusinessCallReturnsTextAndUsage() throws Exception {
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",exchange->{
            String request=new String(exchange.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(request.contains("business question"));
            byte[] body="{\"choices\":[{\"message\":{\"content\":\"business answer\"}}],\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":3}}".getBytes();
            exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);exchange.close();
        });server.start();
        try {var c=new AiProviderConfig(1L,"test","OPENAI_COMPATIBLE","http://127.0.0.1:"+server.getAddress().getPort()+"/v1","test",true,5,128,1);
            var result=client.complete(c,null,"business question");assertEquals("business answer",result.text());assertEquals(5,result.inputTokens());assertFalse(result.simulated());
        } finally {server.stop(0);}
    }
    @Test void upstreamHttpFailureHasSafeClassification() throws Exception {
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/chat/completions",exchange->{byte[] body="private-provider-body".getBytes();exchange.sendResponseHeaders(401,body.length);exchange.getResponseBody().write(body);exchange.close();});server.start();
        try {var config=new AiProviderConfig(1L,"test","OPENAI_COMPATIBLE","http://127.0.0.1:"+server.getAddress().getPort(),"test",true,5,128,1);var error=assertThrows(AiModelClient.Failure.class,()->client.complete(config,null,"test"));assertEquals("HTTP_401",error.code());assertFalse(error.getMessage().contains("private-provider-body"));}finally{server.stop(0);}
    }
    @Test void officialDeepSeekTextCallsDisableThinkingWithoutChangingBudget(){
        var c=new AiProviderConfig(1L,"test","OPENAI_COMPATIBLE","https://api.deepseek.com","deepseek-flash",true,60,2048,1);
        var p=AiModelClient.requestPayload(c,"question",false);assertEquals(java.util.Map.of("type","disabled"),p.get("thinking"));assertEquals(2048,p.get("max_tokens"));assertEquals(false,p.get("stream"));assertEquals(32,AiModelClient.requestPayload(c,"probe",true).get("max_tokens"));
    }
    @Test void vendorOptionNeverLeaksToOtherHostsModelsOrPaths(){for(String endpoint:new String[]{"https://api.deepseek.com.evil.test","https://example.com","http://api.deepseek.com","https://api.deepseek.com:444","https://api.deepseek.com/custom"}){var c=new AiProviderConfig(1L,"test","OPENAI_COMPATIBLE",endpoint,"deepseek-flash",true,60,2048,1);assertFalse(AiModelClient.requestPayload(c,"question",false).containsKey("thinking"));}var other=new AiProviderConfig(1L,"test","OPENAI_COMPATIBLE","https://api.deepseek.com","unknown",true,60,2048,1);assertFalse(AiModelClient.requestPayload(other,"question",false).containsKey("thinking"));}
    @Test void incompleteAndReasoningOnlyOutputsAreNeverReleased(){
        for(String finish:new String[]{"length","content_filter","tool_calls"}){var failure=assertThrows(AiModelClient.Failure.class,()->client.decode("{\"choices\":[{\"finish_reason\":\""+finish+"\",\"message\":{\"content\":\"partial-private-answer\",\"reasoning_content\":\"private-reasoning\"}}]}",false));assertFalse(failure.getMessage().contains("private"));assertEquals(java.util.Map.of("length","OUTPUT_LIMIT","content_filter","CONTENT_FILTER","tool_calls","UNSUPPORTED_TOOL_CALL").get(finish),failure.code());}
        var reasoning=assertThrows(AiModelClient.Failure.class,()->client.decode("{\"choices\":[{\"message\":{\"content\":null,\"reasoning_content\":\"private-reasoning\"}}]}",false));assertEquals("REASONING_ONLY",reasoning.code());assertFalse(reasoning.getMessage().contains("private"));
        assertEquals("EMPTY_CONTENT",assertThrows(AiModelClient.Failure.class,()->client.decode("{\"choices\":[]}",false)).code());
    }
    @Test void completeAnswerDoesNotExposeReasoningOrProbeContent(){String body="{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"final\",\"reasoning_content\":\"private-reasoning\"}}],\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":20}}";assertEquals("final",client.decode(body,false).text());assertEquals("模型连接正常",client.decode(body,true).text());assertEquals(20,client.decode(body,false).outputTokens());}
}
