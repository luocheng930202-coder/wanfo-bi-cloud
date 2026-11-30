package com.wanfo.bi.ai;
import com.wanfo.bi.mapper.*;
import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.security.*;
import org.springframework.transaction.*;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class AiRelationshipReviewTest {
 final AiRelationshipContracts contracts=mock(AiRelationshipContracts.class);
 final AiRelationshipObservation observations=mock(AiRelationshipObservation.class);
 final AiRelationshipReviewMapper mapper=mock(AiRelationshipReviewMapper.class);
 final PlatformTransactionManager transactions=mock(PlatformTransactionManager.class);
 final CredentialCipher cipher=new CredentialCipher("1234567890123456");
 final tools.jackson.databind.ObjectMapper json=new tools.jackson.databind.ObjectMapper();
 final String id="11111111-1111-4111-8111-111111111111";
 final Instant now=Instant.parse("2026-11-12T01:00:00Z");
 final AiRelationshipContracts.Declaration declaration=new AiRelationshipContracts.Declaration("contract",9,10,"key","key","row","key","LEFT","MANY_TO_ONE","rationale");
 AiRelationshipReview service(Instant instant){return new AiRelationshipReview(contracts,observations,mapper,cipher,new AiSecretFilter(),transactions,Clock.fixed(instant,ZoneOffset.UTC));}
 AiRelationshipReview service(){return service(now);}
 void setup(){
  var actor=new BiActor("test",7L,"owner",1L,Set.of(3L));
  when(contracts.observationContext("doc",1)).thenReturn(new AiRelationshipContracts.ObservationContext(actor,"doc",1,declaration,"left","right"));
  when(observations.scopeProof("doc",1)).thenReturn("proof");when(observations.evidenceValid("doc",1,"proof")).thenReturn(true);
  when(observations.capture(eq("doc"),any())).thenReturn(new AiRelationshipObservation.Evidence(Map.of("left",Map.of("visibleRows","5"),"right",Map.of("visibleRows","2")),"proof"));
  when(mapper.list("doc","test",7)).thenReturn(List.of());when(mapper.create(anyString(),anyString(),anyLong(),anyString(),anyInt(),anyString())).thenReturn(1);
  when(mapper.lockContract("doc","test",7)).thenReturn(1);when(mapper.lockReview(id,"test",7)).thenReturn(1);
  when(transactions.getTransaction(any())).thenAnswer(i->new SimpleTransactionStatus());
 }
 AiRelationshipReview.Submit command(){return new AiRelationshipReview.Submit(id,1,true,"review note");}
 Map<String,Object> saved(){setup();service().submit("doc",command());var cap=org.mockito.ArgumentCaptor.forClass(String.class);verify(mapper).create(eq(id),eq("test"),eq(7L),eq("doc"),eq(1),cap.capture());var row=Map.<String,Object>of("id",id,"contractId","doc","version",1,"payload",cap.getValue(),"withdrawn",0);when(mapper.get(id,"test",7L)).thenReturn(row);when(mapper.list("doc","test",7L)).thenReturn(List.of(row));return row;}
 @Test void encryptedImmutableSubmissionUsesFreshServerEvidenceAndNeverCertifies(){var row=saved();String payload=String.valueOf(row.get("payload"));assertTrue(payload.startsWith("encgv:"));assertFalse(payload.contains("review note"));var stored=json.readValue(cipher.decrypt(payload),AiRelationshipReview.Stored.class);assertEquals(declaration,stored.declaration());assertEquals("proof",stored.proof());var view=service().list("doc",1).get(0);assertEquals("PENDING_REVIEW",view.get("status"));assertFalse(view.containsKey("proof"));assertFalse(view.containsKey("payload"));assertEquals(false,view.get("automaticExpansionAllowed"));verify(observations,times(1)).capture(eq("doc"),any());verify(transactions).commit(any());}
 @Test void confirmationAndNotesRequiredBeforeAnyAccess(){for(var command:Arrays.asList(null,new AiRelationshipReview.Submit(id,1,false,"note"),new AiRelationshipReview.Submit(id,1,true,"")))assertThrows(IllegalArgumentException.class,()->service().submit("doc",command));verifyNoInteractions(contracts,mapper,observations);}
 @Test void malformedRequestIdentifierRejectedBeforeReading(){assertThrows(IllegalArgumentException.class,()->service().submit("doc",new AiRelationshipReview.Submit("invalid",1,true,"note")));verifyNoInteractions(contracts,mapper,observations);}
 @Test void sameSubmissionIdReplaysWithoutSourceQuery(){saved();var view=service().submit("doc",command());assertEquals(id,view.get("id"));verify(observations,times(1)).capture(eq("doc"),any());verify(mapper,times(1)).create(anyString(),anyString(),anyLong(),anyString(),anyInt(),anyString());}
 @Test void reusedIdentifierCannotReplaceOriginalNote(){saved();assertThrows(BiAccessException.class,()->service().submit("doc",new AiRelationshipReview.Submit(id,1,true,"different")));verify(observations,times(1)).capture(eq("doc"),any());}
 @Test void invalidatedScopeHidesAllHistoricalContent(){saved();when(observations.evidenceValid("doc",1,"proof")).thenReturn(false,true);var view=service().list("doc",1).get(0);assertEquals("STALE",view.get("status"));assertFalse(view.containsKey("observation"));assertFalse(view.containsKey("declaration"));assertFalse(view.containsKey("note"));}
 @Test void expiryHidesCountsWithoutQuery(){saved();var view=service(now.plusSeconds(3600)).list("doc",1).get(0);assertEquals("EXPIRED",view.get("status"));assertFalse(view.containsKey("observation"));verify(observations,times(1)).capture(eq("doc"),any());}
 @Test void revokedCurrentAccessRejectsBeforeReadingHistory(){setup();when(contracts.observationContext("doc",1)).thenThrow(new BiAccessException(403,"denied"));assertThrows(BiAccessException.class,()->service().list("doc",1));verifyNoInteractions(mapper);}
 @Test void lateRevocationRollsBackWrite(){setup();when(observations.evidenceValid("doc",1,"proof")).thenReturn(true,false);assertThrows(BiAccessException.class,()->service().submit("doc",command()));verify(transactions).rollback(any());verify(transactions,never()).commit(any());}
 @Test void noPartialSubmissionOnSourceFailure(){setup();when(observations.capture(eq("doc"),any())).thenThrow(new IllegalStateException("failed"));assertThrows(IllegalStateException.class,()->service().submit("doc",command()));verify(mapper,never()).create(anyString(),anyString(),anyLong(),anyString(),anyInt(),anyString());verifyNoInteractions(transactions);}
 @Test void withdrawalAppendsEventAndHidesOriginalCounts(){saved();when(mapper.withdraw(id,"test",7L)).thenReturn(1);var view=service().withdraw("doc",id,new AiRelationshipReview.Withdraw(1,true));assertEquals("WITHDRAWN",view.get("status"));assertFalse(view.containsKey("observation"));verify(mapper).withdraw(id,"test",7L);}
 @Test void withdrawalRequiresConfirmationAndOwnerScope(){setup();assertThrows(IllegalArgumentException.class,()->service().withdraw("doc",id,new AiRelationshipReview.Withdraw(1,false)));assertThrows(BiAccessException.class,()->service().withdraw("doc",id,new AiRelationshipReview.Withdraw(1,true)));verify(mapper,never()).withdraw(anyString(),anyString(),anyLong());}
 @Test void finalHistoryScopeChangeWithholdsAlreadyBuiltViews(){saved();when(observations.evidenceValid("doc",1,"proof")).thenReturn(true,false);assertThrows(BiAccessException.class,()->service().list("doc",1));}
 @Test void retentionBoundRejectsBeforeNewQuery(){setup();when(mapper.list("doc","test",7L)).thenReturn(Collections.nCopies(50,Map.of()));assertThrows(IllegalArgumentException.class,()->service().submit("doc",command()));verify(observations,never()).capture(anyString(),any());}
 @Test void changedVersionAtWriteLockRejectsAndRollsBack(){setup();when(mapper.lockContract("doc","test",7)).thenReturn(2);assertThrows(BiAccessException.class,()->service().submit("doc",command()));verify(mapper,never()).create(anyString(),anyString(),anyLong(),anyString(),anyInt(),anyString());verify(transactions).rollback(any());}
 @Test void retentionBoundIsRecheckedInsideWriteLock(){setup();when(mapper.list("doc","test",7L)).thenReturn(List.of(),Collections.nCopies(50,Map.of()));assertThrows(IllegalArgumentException.class,()->service().submit("doc",command()));verify(mapper,never()).create(anyString(),anyString(),anyLong(),anyString(),anyInt(),anyString());verify(observations).capture(eq("doc"),any());}
 @Test void concurrentIdFoundAfterLockReplaysWithoutSecondInsert(){var row=saved();when(mapper.get(id,"test",7)).thenReturn(null,row);assertEquals(id,service().submit("doc",command()).get("id"));verify(mapper,times(1)).create(anyString(),anyString(),anyLong(),anyString(),anyInt(),anyString());}
}
