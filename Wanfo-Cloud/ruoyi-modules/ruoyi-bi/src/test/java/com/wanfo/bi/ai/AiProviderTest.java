package com.wanfo.bi.ai;

import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.mapper.AiProviderMapper;
import com.wanfo.bi.security.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiProviderTest {
    @Test void migrationCreatesIndependentConfigurationTable() throws Exception {
        try(var connection=java.sql.DriverManager.getConnection("jdbc:h2:mem:ai_provider;MODE=MySQL")) {
            var resource=getClass().getResourceAsStream("/db/migration/bi/V68__ai_provider_config.sql");
            assertNotNull(resource);
            try(resource;var statement=connection.createStatement()) {
                statement.execute(new String(resource.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
                statement.executeUpdate("INSERT INTO bi_ai_provider(name,protocol,model) VALUES('local','MOCK','mock')");
                try(var rows=statement.executeQuery("SELECT enabled,version,api_key_cipher FROM bi_ai_provider")) {
                    assertTrue(rows.next());assertFalse(rows.getBoolean(1));assertEquals(1,rows.getInt(2));assertNull(rows.getString(3));
                }
            }
        }
    }
    @Test void compatibleHttpResponseIsParsedWithoutEchoingProviderContent() throws Exception {
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",exchange->{
            assertEquals("Bearer local-test",exchange.getRequestHeaders().getFirst("Authorization"));
            String request=new String(exchange.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(request.contains("Reply with OK."));
            byte[] body="{\"choices\":[{\"message\":{\"content\":\"provider-private-content\"}}],\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":1}}".getBytes();
            exchange.sendResponseHeaders(200,body.length); exchange.getResponseBody().write(body); exchange.close();
        });
        server.start();
        try {
            var result=new AiModelClient().probe(config(null,0,"http://127.0.0.1:"+server.getAddress().getPort()+"/v1"),"local-test");
            assertEquals("模型连接正常",result.text()); assertEquals(5,result.inputTokens()); assertFalse(result.simulated());
        } finally { server.stop(0); }
    }
    @Test void providerErrorsNeverExposeErrorBodyOrFollowRedirects() throws Exception {
        var server=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
        var followed=new java.util.concurrent.atomic.AtomicBoolean(false);
        server.createContext("/v1/chat/completions",exchange->{
            exchange.getResponseHeaders().add("Location","/secret");
            byte[] body="sensitive-provider-error".getBytes(); exchange.sendResponseHeaders(302,body.length);
            exchange.getResponseBody().write(body); exchange.close();
        });
        server.createContext("/secret",exchange->{followed.set(true);exchange.sendResponseHeaders(500,-1);exchange.close();});
        server.start();
        try {
            var error=assertThrows(IllegalStateException.class,()->new AiModelClient().probe(config(null,0,"http://127.0.0.1:"+server.getAddress().getPort()+"/v1"),"key"));
            assertFalse(error.getMessage().contains("sensitive")); assertFalse(followed.get());
        } finally { server.stop(0); }
    }
    private AiProviderConfig config(Long id,int version,String endpoint) {
        return new AiProviderConfig(id,"测试","OPENAI_COMPATIBLE",endpoint,"model",false,5,200,version);
    }
    @Test void rejectsCredentialUrlsAndUnsupportedProtocols() {
        for(String endpoint:new String[]{"file:///tmp/key","https://user:secret@host/v1","https://host/v1?token=secret","https://host/#secret"})
            assertThrows(IllegalArgumentException.class,()->config(null,0,endpoint).validated());
        assertNotNull(config(null,0,"http://127.0.0.1:11434/v1").validated());
    }
    @Test void mockIsExplicitAndDoesNotNeedNetworkOrKey() {
        var result=new AiModelClient().probe(new AiProviderConfig(null,"模拟","MOCK",null,"mock",false,5,200,0),null);
        assertTrue(result.simulated()); assertEquals(0,result.inputTokens());
    }
    @Test void encryptsAndPreservesKeyWithoutReturningIt() {
        var mapper=mock(AiProviderMapper.class); var caps=mock(CapabilityProvider.class);
        var cipher=new CredentialCipher("1234567890123456");
        var service=new AiProviderService(mapper,cipher,caps,new AiModelClient());
        when(mapper.insert(any(),any())).thenReturn(1);
        assertEquals(Map.of("saved",true),service.save(config(null,0,"https://model.test/v1"),"test-secret",false));
        var key=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(mapper).insert(any(),key.capture());
        assertNotEquals("test-secret",key.getValue()); assertEquals("test-secret",cipher.decrypt(key.getValue()));
        when(mapper.find(1)).thenReturn(Map.of("keyCipher",key.getValue()));
        when(mapper.update(any(),any())).thenReturn(1);
        service.save(config(1L,1,"https://model.test/v1"),"",false);
        verify(mapper).update(any(),eq(key.getValue()));
    }
    @Test void deniesUnauthorizedBeforeReadingConfiguration() {
        var mapper=mock(AiProviderMapper.class); var caps=mock(CapabilityProvider.class);
        doThrow(new BiAccessException(403,"denied")).when(caps).require(anyString());
        var service=new AiProviderService(mapper,new CredentialCipher("1234567890123456"),caps,new AiModelClient());
        assertThrows(BiAccessException.class,service::list);
        assertThrows(BiAccessException.class,()->service.probe(1)); verifyNoInteractions(mapper);
    }
    @Test void staleUpdateAndAmbiguousKeyOperationAreRejected() {
        var mapper=mock(AiProviderMapper.class); when(mapper.find(1)).thenReturn(Map.of());
        var service=new AiProviderService(mapper,new CredentialCipher("1234567890123456"),mock(CapabilityProvider.class),new AiModelClient());
        assertThrows(IllegalArgumentException.class,()->service.save(config(1L,1,"https://model.test/v1"),null,false));
        assertThrows(IllegalArgumentException.class,()->service.save(config(null,0,"https://model.test/v1"),"key",true));
    }
}
