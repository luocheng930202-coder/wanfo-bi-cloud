package com.wanfo.bi.ai;
import com.wanfo.bi.security.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AiAggregateJoinQueriesTest {
 static class Fixture {
  final BiActor actor=new BiActor("test",7L,"owner",1L,Set.of());
  final AiRelationshipContracts contracts=mock(AiRelationshipContracts.class);final AiQueryExecution queries=mock(AiQueryExecution.class);final CurrentActorProvider actors=mock(CurrentActorProvider.class);
  final AiAggregateJoinQueries service=new AiAggregateJoinQueries(contracts,queries,actors);
  final AiAggregateJoinQueries.Plan command=new AiAggregateJoinQueries.Plan("contract",1,new AiAggregateJoinQueries.Side("amount","SUM",List.of()),new AiAggregateJoinQueries.Side("budget","SUM",List.of()));
  final AiRelationshipContracts.ObservationContext context=new AiRelationshipContracts.ObservationContext(actor,"contract",1,new AiRelationshipContracts.Declaration("test",1,2,"school","school","id","id","LEFT","MANY_TO_ONE","explicit"),"leftDef","rightDef");
  Fixture(){when(actors.currentActor()).thenReturn(actor);when(contracts.observationContext("contract",1)).thenReturn(context);
   when(queries.prepare(any())).thenAnswer(call->Map.of("ticket","ticket"+((AiQueryPlanner.Request)call.getArgument(0)).datasetId()));
   when(queries.takeCheckpoint(anyString())).thenAnswer(call->{long id=call.getArgument(0).equals("ticket1")?1:2;return new AiQueryExecution.PreparedPlan(new AiQueryPlanner.Request(id,"school",id==1?"amount":"budget","SUM",100,List.of()),"definition","policy","fields","sql");});
   when(queries.associatedConversationProof(anyString(),eq("contract"),eq(1))).thenReturn("proof");
   when(queries.previewCheckpoint(any())).thenReturn(Map.of("executed",false));when(queries.resumeCheckpoint(any())).thenAnswer(call->"execute"+((AiQueryExecution.PreparedPlan)call.getArgument(0)).request().datasetId());
   when(queries.execute(anyString())).thenAnswer(call->Map.of("snapshotId","snapshot"+call.getArgument(0),"reference","/dataset/"+call.getArgument(0),"rows",List.of(Map.of("group_value","A","measure_value",10))));
  }
  String plan(){return (String)service.plan(command).get("ticket");}
 }
 @Test void planningDoesNotQueryAndExecutionIsSingleUse(){var f=new Fixture();String ticket=f.plan();verify(f.queries,never()).execute(anyString());var result=f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true));assertEquals(1,result.get("rowCount"));verify(f.queries,times(2)).execute(anyString());assertThrows(BiAccessException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true)));verify(f.queries,times(2)).execute(anyString());}
 @Test void rejectsMissingTicket(){var f=new Fixture();assertThrows(IllegalArgumentException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(null,true)));verify(f.queries,never()).execute(anyString());}
 @Test void requiresExplicitConfirmation(){var f=new Fixture();String ticket=f.plan();assertThrows(IllegalArgumentException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(ticket,false)));verify(f.queries,never()).execute(anyString());}
 @Test void changedIdentityCannotConsumeOwnersPlan(){var f=new Fixture();String ticket=f.plan();when(f.actors.currentActor()).thenReturn(new BiActor("test",8L,"other",1L,Set.of()));assertThrows(BiAccessException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true)));verify(f.queries,never()).execute(anyString());when(f.actors.currentActor()).thenReturn(f.actor);assertEquals(1,f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true)).get("rowCount"));}
 @Test void secondSideRevocationHidesPartialAndDoesNotRetry(){var f=new Fixture();String ticket=f.plan();var revoked=new AtomicBoolean();when(f.contracts.observationContext("contract",1)).thenAnswer(call->{if(revoked.get())throw new BiAccessException(403,"revoked");return f.context;});when(f.queries.execute("execute1")).thenAnswer(call->{revoked.set(true);return Map.of("rows",List.of(Map.of("group_value","A","measure_value",10)));});assertThrows(BiAccessException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true)));verify(f.queries,never()).execute("execute2");assertThrows(BiAccessException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true)));verify(f.queries,times(1)).execute(anyString());}
 @Test void failureOnSecondSideNeverReturnsOrReplaysFirst(){var f=new Fixture();String ticket=f.plan();when(f.queries.execute("execute2")).thenThrow(new IllegalStateException("offline"));assertThrows(IllegalStateException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true)));assertThrows(BiAccessException.class,()->f.service.execute(new AiAggregateJoinQueries.Execute(ticket,true)));verify(f.queries,times(1)).execute("execute1");verify(f.queries,times(1)).execute("execute2");}
}
