package com.wanfo.bi.ai;
import com.wanfo.bi.service.*;
import com.wanfo.bi.security.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AiAssetToolsTest {
 final CatalogAssetService catalog=mock(CatalogAssetService.class);
 final LineageGraphService lineage=mock(LineageGraphService.class);
 final ResourceImpactService impact=mock(ResourceImpactService.class);
 final AiReadTools metrics=mock(AiReadTools.class);
 final CapabilityProvider caps=mock(CapabilityProvider.class);
 final AiDatasetMetadata metadata=mock(AiDatasetMetadata.class);
 AiAssetTools tools(boolean enabled){return new AiAssetTools(catalog,lineage,impact,metrics,caps,()->new BiActor("test",7L,"reader",1L,Set.of()),new AiSecretFilter(),mock(AiSupplementaryAssets.class),metadata,enabled);}
 @Test void disabledStopsAllReads(){assertThrows(BiAccessException.class,()->tools(false).search(""));verifyNoInteractions(catalog,lineage,impact,metrics);}
 @Test void deniedCapabilityStopsAllReads(){doThrow(new BiAccessException(403,"denied")).when(caps).require("bi:ai:use");assertThrows(BiAccessException.class,()->tools(true).search(""));verifyNoInteractions(catalog,lineage,impact,metrics);}
 @Test void catalogPermissionIsNotGrantedImplicitly(){when(impact.search("test")).thenReturn(List.of(Map.of("type","dataset","id",9L,"name","test")));var result=tools(true).search("test");assertTrue(result.toString().contains("dataset/9"));verifyNoInteractions(catalog,lineage,metrics);}
 @Test void unsupportedTypesCannotSelectArbitraryTools(){assertThrows(IllegalArgumentException.class,()->tools(true).evidence("executeSql",1));verifyNoInteractions(catalog,lineage,impact,metrics);}
 @Test void catalogProjectionDropsRawMetadataAndCredentials(){when(catalog.detail(1L)).thenReturn(Map.of("id",1L,"name","safe","assetType","TABLE","metadataJson","private-sql","keyCipher","private-key"));when(lineage.graph(eq(1L),anyString(),eq(3),eq(false))).thenReturn(Map.of("nodes",List.of(),"edges",List.of()));var evidence=tools(true).evidence("catalog",1);assertFalse(evidence.toString().contains("private"));assertTrue(evidence.toString().contains("safe"));verify(lineage).graph(1L,"upstream",3,false);verify(lineage).graph(1L,"downstream",3,false);}
 @Test void resourcePermissionDenialPropagatesWithoutFallback(){when(impact.graph("dataset",9L)).thenThrow(new BiAccessException(403,"denied"));assertThrows(BiAccessException.class,()->tools(true).evidence("dataset",9));verifyNoInteractions(catalog,lineage,metrics);}
 @Test void evidenceTruncationKeepsOnlyEdgesWithVisibleSelectedEndpoints(){when(catalog.detail(1L)).thenReturn(Map.of("id",1L,"name","root"));List<Map<String,Object>> nodes=new ArrayList<>();for(long id=1;id<=45;id++)nodes.add(Map.of("id",id,"name","node-"+id,"qualifiedName","private-location"));when(lineage.graph(eq(1L),anyString(),eq(3),eq(false))).thenReturn(Map.of("nodes",nodes,"edges",List.of(Map.of("sourceAssetId",1L,"targetAssetId",2L),Map.of("sourceAssetId",1L,"targetAssetId",45L))));var result=tools(true).evidence("catalog",1);String text=result.toString();assertTrue(text.contains("truncated=true"));assertFalse(text.contains("node-45"));assertFalse(text.contains("private-location"));assertFalse(text.contains("targetAssetId=45"));}
 @Test void dailyConversationModeDoesNotReadBusinessAssets(){assertEquals("personal",tools(true).evidence("personal",1).get("mode"));verifyNoInteractions(catalog,lineage,impact,metrics);assertThrows(IllegalArgumentException.class,()->tools(true).evidence("personal",2));}
 @Test void datasetEvidenceIncludesOnlyAuthorizedRegisteredFieldProjection(){when(impact.graph("dataset",9L)).thenReturn(Map.of("nodes",List.of(),"edges",List.of()));when(metadata.describe(9L)).thenReturn(Map.of("available",true,"fields",List.of(Map.of("name","amount"))));var result=tools(true).evidence("dataset",9);assertEquals(Map.of("available",true,"fields",List.of(Map.of("name","amount"))),result.get("definition"));verify(metadata).describe(9L);}
 @Test void deniedAssetNeverAttemptsFieldLookup(){when(impact.graph("dataset",9L)).thenThrow(new BiAccessException(403,"denied"));assertThrows(BiAccessException.class,()->tools(true).evidence("dataset",9));verifyNoInteractions(metadata);}
}
