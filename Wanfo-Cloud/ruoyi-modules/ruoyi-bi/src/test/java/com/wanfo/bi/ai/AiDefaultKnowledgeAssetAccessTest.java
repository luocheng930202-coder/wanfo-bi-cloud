package com.wanfo.bi.ai;
import com.wanfo.bi.security.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class AiDefaultKnowledgeAssetAccessTest {
 final CapabilityProvider caps=mock(CapabilityProvider.class);
 final BiResourceAuthorizer resources=mock(BiResourceAuthorizer.class);
 final AiAssetTools assets=mock(AiAssetTools.class);
 final AiKnowledgeAssetAccess access=new AiDefaultKnowledgeAssetAccess(caps,resources,assets);
 @Test void manageRequiresAiUseAssetEvidenceViewAiManageAndEdit(){access.requireManage("dataset",9L);var order=inOrder(caps,assets,resources);order.verify(caps).require("bi:ai:use");order.verify(assets).evidence("dataset",9L);order.verify(resources).require("dataset",9L,"view");order.verify(caps).require("bi:ai:manage");order.verify(resources).require("dataset",9L,"edit");}
 @Test void revokedEvidenceStopsFurtherPermissionChecks(){doThrow(new BiAccessException(403,"revoked")).when(assets).evidence("dataset",9L);assertThrows(BiAccessException.class,()->access.requireManage("dataset",9L));verifyNoInteractions(resources);verify(caps,never()).require("bi:ai:manage");}
 @Test void unsupportedAssetsCannotReachBusinessReads(){assertThrows(IllegalArgumentException.class,()->access.requireRead("personal",1));assertThrows(IllegalArgumentException.class,()->access.requireRead("dataset",0));verifyNoInteractions(assets,resources);}
}
