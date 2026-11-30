package com.wanfo.bi.ai;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiDocumentChunksTest {
 @Test void chunksCoverAllTextWithBoundedOverlapAndStableReferences(){String text=("采购口径\n"+"A".repeat(700)+"\n").repeat(70);var result=AiDocumentChunks.preview(text);var chunks=(List<Map<String,Object>>)result.get("chunks");int end=0;for(var chunk:chunks){int start=(int)chunk.get("start"),stop=(int)chunk.get("end");assertTrue(start<=end);assertTrue(stop>end);assertTrue(stop-start<=1200);assertEquals(text.substring(start,stop),chunk.get("text"));end=stop;}assertEquals(text.length(),end);assertEquals(result,AiDocumentChunks.preview(text));assertNotEquals(result.get("fingerprint"),AiDocumentChunks.preview(text+"changed").get("fingerprint"));}
 @Test void surrogatePairsAreNeverSplit(){String text="😀".repeat(2000);for(var chunk:(List<Map<String,Object>>)AiDocumentChunks.preview(text).get("chunks")){String part=(String)chunk.get("text");assertFalse(Character.isLowSurrogate(part.charAt(0)));assertFalse(Character.isHighSurrogate(part.charAt(part.length()-1)));}}
 @Test void emptyAndOversizedTextRejected(){assertThrows(IllegalArgumentException.class,()->AiDocumentChunks.preview(" "));assertThrows(IllegalArgumentException.class,()->AiDocumentChunks.preview("A".repeat(100001)));assertTrue(((List<?>)AiDocumentChunks.preview("A".repeat(100000)).get("chunks")).size()<=200);}
 @Test void longImportIsExplicitAndDoesNotSaveOrPublish(){var shared=mock(AiKnowledgeAssetAccess.class);var service=new AiDocumentPreview(shared,new AiSecretFilter());var file=new MockMultipartFile("file","long.txt","text/plain","A".repeat(6000).getBytes(java.nio.charset.StandardCharsets.UTF_8));assertThrows(IllegalArgumentException.class,()->service.preview("dataset",9,file));var value=service.previewChunks("dataset",9,file);assertEquals(6000,value.get("characters"));assertFalse(value.containsKey("text"));assertTrue(((List<?>)value.get("chunks")).size()>1);verify(shared,times(3)).requireManage("dataset",9);verifyNoMoreInteractions(shared);}
 @Test void revokedImportWithholdsAllChunks(){var shared=mock(AiKnowledgeAssetAccess.class);doNothing().doThrow(new com.wanfo.bi.security.BiAccessException(403,"revoked")).when(shared).requireManage("dataset",9);assertThrows(com.wanfo.bi.security.BiAccessException.class,()->new AiDocumentPreview(shared,new AiSecretFilter()).previewChunks("dataset",9,new MockMultipartFile("file","private.txt","text/plain","private".getBytes())));}
}
