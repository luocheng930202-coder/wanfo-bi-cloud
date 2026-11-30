package com.wanfo.bi.ai;

import com.wanfo.bi.security.*;
import com.wanfo.bi.service.MetricDefinitionService;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiReadToolsTest {
    private final MetricDefinitionService metrics=mock(MetricDefinitionService.class);
    private final CapabilityProvider caps=mock(CapabilityProvider.class);
    private final CurrentActorProvider actors=()->new BiActor("test",7L,"analyst",4L,Set.of());
    private AiReadTools tools(boolean enabled) {return new AiReadTools(metrics,caps,actors,new AiSecretFilter(),enabled);}
    @Test void closedFlagPreventsBusinessReads() {
        assertThrows(BiAccessException.class,()->tools(false).execute(new AiReadTools.Request("searchMetrics","",null)));
        verifyNoInteractions(metrics);
    }
    @Test void permissionDenialHappensBeforeToolDispatch() {
        doThrow(new BiAccessException(403,"denied")).when(caps).require("bi:ai:use");
        assertThrows(BiAccessException.class,()->tools(true).execute(new AiReadTools.Request("searchMetrics","",null)));
        verifyNoInteractions(metrics);
    }
    @Test void rejectsUnknownToolsAndIdentityLikeToolNames() {
        for(String name:List.of("executeSql","http","setActor","publish","java.lang.Runtime"))
            assertThrows(IllegalArgumentException.class,()->tools(true).execute(new AiReadTools.Request(name,null,null)));
        verifyNoInteractions(metrics);
    }
    @Test void searchesOnlyAuthorizedPublishedMetricsAndProjectsSafeKeys() {
        when(metrics.list()).thenReturn(List.of(Map.of("id",1L,"name","采购金额","code","purchase","publishStatus","published","keyCipher","never-send"),
                Map.of("id",2L,"name","采购金额草稿","publishStatus","draft")));
        var out=tools(true).execute(new AiReadTools.Request("searchMetrics","采购",null));
        String text=out.toString();assertTrue(text.contains("采购金额"));assertFalse(text.contains("never-send"));assertFalse(text.contains("草稿"));
    }
    @Test void definitionRechecksResourceRightsEachTimeAndRejectsDraft() {
        when(metrics.consumerContext(1L)).thenReturn(Map.of("id",1L,"publishStatus","published","name","预算"))
                .thenThrow(new BiAccessException(403,"revoked"));
        assertNotNull(tools(true).execute(new AiReadTools.Request("getMetricDefinition",null,1L)));
        assertThrows(BiAccessException.class,()->tools(true).execute(new AiReadTools.Request("getMetricDefinition",null,1L)));
        when(metrics.consumerContext(2L)).thenReturn(Map.of("publishStatus","draft"));
        assertThrows(IllegalArgumentException.class,()->tools(true).execute(new AiReadTools.Request("getMetricDefinition",null,2L)));
    }
    @Test void secretFilterHandlesNestedCredentialsRecordsAndConnectionStrings() {
        record Sample(String name,String accessToken) {}
        var filter=new AiSecretFilter();
        String out=filter.sanitize(Map.of("nested",List.of(new Sample("正常","token-value")),"api_key","api-value",
                "text","password='s3cr3t' jdbc:mysql://user:pass@db/test Bearer auth-value")).toString();
        for(String secret:List.of("token-value","api-value","s3cr3t","user:pass","auth-value")) assertFalse(out.contains(secret),secret);
        assertTrue(out.contains("正常"));
    }
    @Test void oversizedMaterialIsRejectedInsteadOfSilentlyTruncated() {
        assertThrows(IllegalArgumentException.class,()->new AiSecretFilter().sanitize(Map.of("text","a".repeat(70000))));
    }
}
