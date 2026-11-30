package com.wanfo.bi.ai;

import com.wanfo.bi.mapper.AiSemanticMapper;
import com.wanfo.bi.security.*;
import com.wanfo.bi.service.MetricDefinitionService;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import tools.jackson.databind.ObjectMapper;

class AiSemanticServiceTest {
    private final AiSemanticMapper mapper=mock(AiSemanticMapper.class);
    private final MetricDefinitionService metrics=mock(MetricDefinitionService.class);
    private final CapabilityProvider caps=mock(CapabilityProvider.class);
    private final AiSemanticService service=new AiSemanticService(mapper,metrics,caps,
            ()->new BiActor("test",7L,"admin",4L,Set.of()),new AiSecretFilter(),true);
    private AiSemanticService.Definition definition() {return new AiSemanticService.Definition("智慧食堂","采购分析",
            List.of(new AiSemanticService.Binding(11L,3,List.of("采购额"))));}
    private Map<String,Object> metric(int version) {return Map.of("publishStatus","published","publishedVersion",version,
            "businessDefinition","采购明细金额合计","grain","采购明细","unit","元","timeZone","Asia/Shanghai");}
    @Test void draftBindsExistingMetricAndStoresImmutableRevision() {
        when(metrics.consumerContext(11L)).thenReturn(metric(3));
        when(mapper.lock(1)).thenReturn(Map.of("lastRevision",1,"code","canteen"));when(mapper.advance(1,1)).thenReturn(1);
        var out=service.draft(new AiSemanticService.DraftRequest(1L,"canteen",1,definition()));
        assertEquals(2,out.get("revision"));verify(mapper).insert(eq(1L),eq(2),contains("11"),eq(7L));
    }
    @Test void staleSourceAndStaleDraftAreRejectedBeforeWriting() {
        when(metrics.consumerContext(11L)).thenReturn(metric(4));
        assertThrows(IllegalArgumentException.class,()->service.draft(new AiSemanticService.DraftRequest(1L,"canteen",1,definition())));
        verifyNoInteractions(mapper);
        when(metrics.consumerContext(11L)).thenReturn(metric(3));when(mapper.lock(1)).thenReturn(Map.of("lastRevision",2,"code","canteen"));
        assertThrows(IllegalArgumentException.class,()->service.draft(new AiSemanticService.DraftRequest(1L,"canteen",1,definition())));
        verify(mapper,never()).insert(anyLong(),anyInt(),anyString(),anyLong());
    }
    @Test void publishingChecksMetricVersionAgainAndRequiresLatestDraft() {
        when(mapper.lock(1)).thenReturn(Map.of("lastRevision",2));
        when(mapper.revision(1,2)).thenReturn(Map.of("status","DRAFT","definitionJson",new ObjectMapper().writeValueAsString(definition())));
        when(metrics.consumerContext(11L)).thenReturn(metric(4));
        assertThrows(IllegalArgumentException.class,()->service.publish(1,2,2));
        assertThrows(IllegalArgumentException.class,()->service.publish(1,1,2));
        verify(mapper,never()).approve(anyLong(),anyInt(),anyLong());
    }
    @Test void approvedLatestDraftBecomesActiveAndHistoryRetainsDefinition() {
        String encoded=new ObjectMapper().writeValueAsString(definition());
        when(mapper.lock(1)).thenReturn(Map.of("lastRevision",2));
        when(mapper.revision(1,2)).thenReturn(Map.of("status","DRAFT","definitionJson",encoded));
        when(metrics.consumerContext(11L)).thenReturn(metric(3));
        when(mapper.approve(1,2,7)).thenReturn(1);when(mapper.activate(1,2)).thenReturn(1);
        assertEquals("PUBLISHED",service.publish(1,2,2).get("status"));
        when(mapper.history(1)).thenReturn(List.of(Map.of("revision",2,"definitionJson",encoded)));
        assertFalse(service.history(1).get(0).containsKey("definitionJson"));
        assertNotNull(service.history(1).get(0).get("definition"));
    }
    @Test void missingBusinessGrainAndDuplicateBindingsCannotBeCertified() {
        when(metrics.consumerContext(11L)).thenReturn(Map.of("publishStatus","published","publishedVersion",3));
        assertThrows(IllegalArgumentException.class,()->service.draft(new AiSemanticService.DraftRequest(null,"canteen",0,definition())));
        when(metrics.consumerContext(11L)).thenReturn(metric(3));
        var duplicate=new AiSemanticService.Definition("重复","",List.of(definition().metrics().get(0),definition().metrics().get(0)));
        assertThrows(IllegalArgumentException.class,()->service.draft(new AiSemanticService.DraftRequest(null,"canteen",0,duplicate)));
        verifyNoInteractions(mapper);
    }
    @Test void revokedOrChangedMetricsHideWholeDomainWithoutLeakingAliases() {
        when(mapper.published()).thenReturn(List.of(Map.of("id",1L,"code","canteen","revision",2,"definitionJson",new ObjectMapper().writeValueAsString(definition()))));
        when(metrics.consumerContext(11L)).thenReturn(metric(3)).thenThrow(new BiAccessException(403,"revoked")).thenReturn(metric(4));
        assertEquals(1,service.visible().size());assertTrue(service.visible().isEmpty());assertTrue(service.visible().isEmpty());
    }
    @Test void managementPermissionDoesNotBypassMetricPermissionOnHistory() {
        when(mapper.history(1)).thenReturn(List.of(Map.of("revision",1,"definitionJson",new ObjectMapper().writeValueAsString(definition()))));
        when(metrics.consumerContext(11L)).thenThrow(new BiAccessException(403,"denied"));
        assertTrue(service.history(1).isEmpty());
    }
    @Test void nonAdminCannotCreateOrPublish() {
        doThrow(new BiAccessException(403,"denied")).when(caps).require("bi:ai:manage");
        assertThrows(BiAccessException.class,()->service.draft(new AiSemanticService.DraftRequest(null,"canteen",0,definition())));
        assertThrows(BiAccessException.class,()->service.publish(1,1,1));verifyNoInteractions(mapper,metrics);
    }
    @Test void migrationEnforcesRevisionUniquenessAndDomainReference() throws Exception {
        try(var connection=java.sql.DriverManager.getConnection("jdbc:h2:mem:ai_semantic;MODE=MySQL");var statement=connection.createStatement();
                var resource=getClass().getResourceAsStream("/db/migration/bi/V69__ai_semantic_revision.sql")) {
            assertNotNull(resource);for(String sql:new String(resource.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).split(";")) if(!sql.isBlank()) statement.execute(sql);
            assertThrows(java.sql.SQLException.class,()->statement.executeUpdate("INSERT INTO bi_ai_semantic_revision(domain_id,revision,definition_json,created_by) VALUES(99,1,'{}',7)"));
            statement.executeUpdate("INSERT INTO bi_ai_semantic_domain(code) VALUES('canteen')");
            statement.executeUpdate("INSERT INTO bi_ai_semantic_revision(domain_id,revision,definition_json,created_by) VALUES(1,1,'{}',7)");
            assertThrows(java.sql.SQLException.class,()->statement.executeUpdate("INSERT INTO bi_ai_semantic_revision(domain_id,revision,definition_json,created_by) VALUES(1,1,'{}',7)"));
        }
    }
}
