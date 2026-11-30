package com.wanfo.bi.ai;
import com.wanfo.bi.security.*;
import com.wanfo.bi.service.ChartQueryService;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiRelationshipObservationTest {
 final AiRelationshipContractsTest fixture=new AiRelationshipContractsTest();
 final ChartQueryService queries=mock(ChartQueryService.class);
 final DatasetDataPolicy policies=mock(DatasetDataPolicy.class);
 final AiRelationshipObservation.Request request=new AiRelationshipObservation.Request(1,true);
 AiRelationshipObservation service() throws Exception {
  var row=fixture.saved();when(fixture.mapper.get("doc","test",7L)).thenReturn(row);
  when(policies.resolve(anyLong())).thenReturn(DatasetDataPolicy.Scope.unrestricted());
  when(queries.compileOnly(any())).thenReturn("private compiled SQL");
  when(queries.keyStatistics(anyLong(),anyString())).thenReturn(raw(5L,4L,3L));
  return new AiRelationshipObservation(fixture.service(),queries,policies);
 }
 static Map<String,Object> raw(Object total,Object nonNull,Object distinct){return Map.of("columns",List.of("total_count","non_null_count","distinct_count"),"rows",List.of(Map.of("total_count",total,"non_null_count",nonNull,"distinct_count",distinct,"secret_key_value","never expose")),"executedSql","private SQL");}
 @Test void aggregateOnlyProjectionAndCorrectNullDuplicateSemantics()throws Exception{
  var result=service().observe("doc",request);var left=(Map<?,?>)result.get("left");
  assertEquals("5",left.get("visibleRows"));assertEquals("1",left.get("nullKeyRows"));assertEquals("1",left.get("duplicateExcessRows"));assertEquals("3",left.get("distinctNonNullKeys"));assertEquals("DUPLICATES_FOUND",left.get("status"));
  assertEquals(false,result.get("cardinalityVerified"));assertEquals(false,result.get("grainVerified"));assertEquals(false,result.get("automaticExpansionAllowed"));assertFalse(result.toString().contains("private"));assertFalse(result.toString().contains("never expose"));
  verify(queries).keyStatistics(9L,"store_id");verify(queries).keyStatistics(10L,"store_id");verify(fixture.mapper,never()).update(anyString(),anyString(),anyLong(),anyInt(),anyLong(),anyLong(),anyString());
 }
 @Test void noConfirmationNeverReadsOrQueries(){var service=new AiRelationshipObservation(fixture.service(),queries,policies);assertThrows(IllegalArgumentException.class,()->service.observe("doc",new AiRelationshipObservation.Request(1,false)));verifyNoInteractions(queries,policies,fixture.mapper);}
 @Test void versionMismatchDoesNotQuery()throws Exception{var s=service();assertThrows(BiAccessException.class,()->s.observe("doc",new AiRelationshipObservation.Request(2,true)));verify(queries,never()).keyStatistics(anyLong(),anyString());}
 @Test void otherOwnerCannotObserve()throws Exception{var s=service();fixture.actor.set(new BiActor("test",8L,"other",1L,Set.of()));assertThrows(BiAccessException.class,()->s.observe("doc",request));verify(queries,never()).keyStatistics(anyLong(),anyString());}
 @Test void staleDefinitionDoesNotQuery()throws Exception{var s=service();fixture.datasets.selectById(10L).setName("changed");assertThrows(BiAccessException.class,()->s.observe("doc",request));verify(queries,never()).keyStatistics(anyLong(),anyString());}
 @Test void hiddenKeyDoesNotQuery()throws Exception{var s=service();when(fixture.planner.fields(10L)).thenReturn(List.of());assertThrows(BiAccessException.class,()->s.observe("doc",request));verify(queries,never()).keyStatistics(anyLong(),anyString());}
 @Test void rowPolicyChangeAfterLeftWithholdsBothAndSkipsRight()throws Exception{var s=service();when(queries.keyStatistics(9L,"store_id")).thenAnswer(i->{when(policies.resolve(9L)).thenReturn(new DatasetDataPolicy.Scope(List.of(new DatasetDataPolicy.Rule(1L,9L,7L,"store_id","EQ","42","test")),Set.of(),Set.of()));return raw(5,4,3);});assertThrows(BiAccessException.class,()->s.observe("doc",request));verify(queries,never()).keyStatistics(10L,"store_id");}
 @Test void finalRevocationWithholdsBoth()throws Exception{var s=service();when(queries.keyStatistics(10L,"store_id")).thenAnswer(i->{doThrow(new BiAccessException(403,"revoked")).when(fixture.resources).require("dataset",9L,"query");return raw(5,4,3);});assertThrows(BiAccessException.class,()->s.observe("doc",request));}
 @Test void draftUpdateDuringQueryWithholdsBoth()throws Exception{var s=service();when(queries.keyStatistics(9L,"store_id")).thenAnswer(i->{var row=new HashMap<>(fixture.mapper.get("doc","test",7));row.put("version",2);when(fixture.mapper.get("doc","test",7)).thenReturn(row);return raw(5,4,3);});assertThrows(BiAccessException.class,()->s.observe("doc",request));}
 @Test void queryFailureDoesNotRetryOrExposeSql()throws Exception{var s=service();when(queries.keyStatistics(10L,"store_id")).thenThrow(new IllegalArgumentException("private SQL"));var e=assertThrows(IllegalStateException.class,()->s.observe("doc",request));assertFalse(e.getMessage().contains("private"));verify(queries,times(1)).keyStatistics(10L,"store_id");}
 @Test void emptyAndAllNullAreNotUniquenessProof(){assertEquals("EMPTY_SCOPE",AiRelationshipObservation.decode(raw(0,0,0)).get("status"));assertEquals("NO_NON_NULL_KEYS",AiRelationshipObservation.decode(raw(5,0,0)).get("status"));assertEquals("NO_DUPLICATES_IN_VISIBLE_NON_NULL_KEYS",AiRelationshipObservation.decode(raw(5,4,4)).get("status"));}
 @Test void exactLargeCountsAndMalformedResults(){var n=new java.math.BigInteger("9007199254740993123");assertEquals(n.toString(),AiRelationshipObservation.decode(raw(n,n,n)).get("visibleRows"));for(var r:List.of(raw(1,2,1),raw(2,1,2),raw(-1,0,0),raw(2,1,0),raw(1.5,1,1),raw("1",1,1),Map.<String,Object>of("columns",List.of(),"rows",List.of())))assertThrows(IllegalStateException.class,()->AiRelationshipObservation.decode(r));}
 @Test void scopeProofIsStableAcrossServiceInstancesAndRoleOrderWithoutQuery()throws Exception{var s=service();fixture.actor.set(new BiActor("test",7L,"owner",1L,new LinkedHashSet<>(List.of(3L,2L))));String proof=s.scopeProof("doc",1);fixture.actor.set(new BiActor("test",7L,"owner",1L,new LinkedHashSet<>(List.of(2L,3L))));var restored=new AiRelationshipObservation(fixture.service(),queries,policies);assertTrue(restored.evidenceValid("doc",1,proof));assertFalse(proof.contains("private"));verify(queries,never()).keyStatistics(anyLong(),anyString());}
 @Test void archivedProofChangesWithAllowedValuesAndActorScope()throws Exception{var s=service();String proof=s.scopeProof("doc",1);when(policies.resolve(10L)).thenReturn(new DatasetDataPolicy.Scope(List.of(),Set.of(),Set.of(),Map.of("store_id",List.of("1"))));assertFalse(s.evidenceValid("doc",1,proof));when(policies.resolve(10L)).thenReturn(DatasetDataPolicy.Scope.unrestricted());fixture.actor.set(new BiActor("test",7L,"owner",2L,Set.of()));assertFalse(s.evidenceValid("doc",1,proof));}
 @Test void reviewerCaptureUsesCurrentReviewerPolicyAndOwnerBinding()throws Exception{var s=service();String original=s.scopeProof("doc",1);fixture.actor.set(new BiActor("test",8L,"reviewer",1L,Set.of()));var captured=s.reviewerCapture("doc",1,7);assertNotEquals(original,captured.proof());assertTrue(s.reviewerProofValid("doc",1,7,captured.proof()));when(policies.resolve(10L)).thenReturn(new DatasetDataPolicy.Scope(List.of(),Set.of(),Set.of(),Map.of("store_id",List.of("1"))));assertFalse(s.reviewerProofValid("doc",1,7,captured.proof()));verify(queries,times(1)).keyStatistics(9L,"store_id");verify(queries,times(1)).keyStatistics(10L,"store_id");}
}
