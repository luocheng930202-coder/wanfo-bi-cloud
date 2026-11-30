package com.wanfo.bi.service;
import com.wanfo.bi.security.*;
import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.mapper.BiDashboardMapper;
import com.wanfo.bi.domain.BiDashboardDO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
class DashboardMediaAssetServiceTest {
 String id="3f261843-15e7-43ba-a6ee-2f25ece5b32a";
 JdbcTemplate db=mock(JdbcTemplate.class);BiDashboardMapper mapper=mock(BiDashboardMapper.class);CapabilityProvider caps=mock(CapabilityProvider.class);BiResourceAuthorizer resources=mock(BiResourceAuthorizer.class);CredentialCipher cipher=mock(CredentialCipher.class);
 DashboardMediaAssetService service(long user){when(db.queryForList("SELECT * FROM bi_dashboard_media_asset WHERE id=?",id)).thenReturn(List.of(Map.of("id",id,"actor_source","test","actor_id",1L,"mime","video/mp4","byte_size",12,"sha256","digest","payload_cipher","encrypted","file_name","test.mp4")));return new DashboardMediaAssetService(db,()->new BiActor("test",user,"test",null,Set.of()),caps,resources,mapper,cipher,mock(PlatformTransactionManager.class));}
 BiDashboardDO published(String json){var row=new BiDashboardDO();row.setPublishedJson(json);when(mapper.get(7L)).thenReturn(row);return row;}
 @Test void placeholderVideosAlsoConsumeBudget(){var service=service(1);var content=new DashboardContent.Content(null,null,null,null,null,new DashboardContent.Media(null,"cover",false,true),null);var panels=new java.util.ArrayList<DashboardService.Panel>();for(int i=0;i<3;i++)panels.add(new DashboardService.Panel("v"+i,null,"Video",0,0,300,200,"video",null,content));assertThrows(IllegalArgumentException.class,()->service.validate(panels,null));}
 @Test void otherActorCannotReadPrivateAssetWithoutDashboard(){var service=service(2);assertThrows(BiAccessException.class,()->service.content(id,null,false));verifyNoInteractions(cipher);}
 @Test void publishedReferenceRequiresCurrentConsumePermission(){var service=service(2);published("{\"panels\":[{\"layout\":{\"content\":{\"media\":{\"assetId\":\""+id+"\"}}}}]}");assertEquals(id,service.access(id,7L,false).get("id"));verify(caps).require("bi:dashboard:consume");verify(resources).require("dashboard",7L,"consume");}
 @Test void removalFromPublishedVersionInvalidatesReference(){var service=service(2);published("{\"panels\":[]}");assertThrows(BiAccessException.class,()->service.access(id,7L,false));assertThrows(BiAccessException.class,()->service.assertPublishedReference(id,7L));}
 @Test void arbitraryNestedIdsNeverAuthorizePublishedMedia(){var service=service(1);published("{\"panels\":[],\"description\":{\"assetId\":\""+id+"\"}}");assertThrows(BiAccessException.class,()->service.assertPublishedReference(id,7L));}
 @Test void deniedCurrentResourceGrantPreventsDecrypt(){var service=service(2);doThrow(new BiAccessException(403,"denied")).when(resources).require("dashboard",7L,"consume");assertThrows(BiAccessException.class,()->service.content(id,7L,false));verifyNoInteractions(cipher);}
}
