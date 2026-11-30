package com.wanfo.bi.ai;
import com.wanfo.bi.security.*;
import com.wanfo.bi.service.ChartQueryService;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiDatasetMetadataTest {
 final ChartQueryService queries=mock(ChartQueryService.class);
 final CapabilityProvider caps=mock(CapabilityProvider.class);
 final AiDatasetMetadata service=new AiDatasetMetadata(queries,caps);
 @Test void viewOnlyDoesNotReadFieldsOrQuery(){assertEquals(false,service.describe(9).get("available"));verifyNoInteractions(queries);}
 @Test void resourceQueryDenialDoesNotRevealFields(){when(caps.has("bi:dataset:query")).thenReturn(true);when(queries.datasetFields(9L)).thenThrow(new BiAccessException(403,"private resource"));var result=service.describe(9);assertEquals(false,result.get("available"));assertFalse(result.toString().contains("private resource"));}
 @Test void expiredIdentityNeverDegradesToSuccessfulEvidence(){when(caps.has("bi:dataset:query")).thenReturn(true);when(queries.datasetFields(9L)).thenThrow(new BiAccessException(401,"expired"));assertThrows(BiAccessException.class,()->service.describe(9));}
 @Test void allowlistedMetadataDropsFormulaAndSampleWithoutExecutingData() throws Exception {when(caps.has("bi:dataset:query")).thenReturn(true);when(queries.datasetFields(9L)).thenReturn(List.of(Map.of("name","amount","showName","金额","type","DECIMAL","dimFlag",0,"extFormula","private-sql","sample","private-value")));var result=service.describe(9);assertEquals(List.of(Map.of("name","amount","showName","金额","type","DECIMAL","dimFlag",0)),result.get("fields"));assertFalse(result.toString().contains("private"));verify(queries).datasetFields(9L);verifyNoMoreInteractions(queries);}
 @Test void boundedFieldsDoNotInventCompleteness(){when(caps.has("bi:dataset:query")).thenReturn(true);var rows=new ArrayList<Map<String,Object>>();for(int i=0;i<201;i++)rows.add(Map.of("name","field"+i));when(queries.datasetFields(9L)).thenReturn(rows);var result=service.describe(9);assertEquals(true,result.get("truncated"));assertEquals(200,((List<?>)result.get("fields")).size());assertFalse(result.toString().contains("field200"));}
}
