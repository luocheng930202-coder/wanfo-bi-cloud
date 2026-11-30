package com.wanfo.bi.ai;
import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.security.*;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AiLifecycleTest {
 static class Fixture {
 final DriverManagerDataSource ds=new DriverManagerDataSource("jdbc:h2:mem:lifecycle_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_UPPER=FALSE;DB_CLOSE_DELAY=-1","sa","");
 final JdbcTemplate jdbc=new JdbcTemplate(ds);final AtomicReference<BiActor> actor=new AtomicReference<>(new BiActor("test",7L,"owner",1L,Set.of()));
 final CapabilityProvider caps=mock(CapabilityProvider.class);final AiLifecycle service;
 Fixture()throws Exception{try(var connection=ds.getConnection();var sql=connection.createStatement()){for(String name:List.of("V70__ai_run.sql","V82__ai_pending_plans.sql","V83__ai_analysis_workflow.sql","V84__ai_cleanup_audit.sql"))try(var in=getClass().getResourceAsStream("/db/migration/bi/"+name)){sql.execute(new String(in.readAllBytes(),StandardCharsets.UTF_8));}sql.execute("CREATE ALIAS UTC_TIMESTAMP FOR \"com.wanfo.bi.ai.AiRelationshipContractStorageTest.utcTimestamp\"");sql.execute("CREATE TABLE bi_ai_conversation_delivery(actor_source VARCHAR(100),actor_id BIGINT,status VARCHAR(24),update_time DATETIME)");}service=new AiLifecycle(jdbc,new CredentialCipher("1234567890123456"),actor::get,caps,new DataSourceTransactionManager(ds));}
 String add(String kind,String state,long owner,int age){String id=UUID.randomUUID().toString();var created=Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).minusDays(age));jdbc.update("INSERT INTO bi_ai_"+kind+"(id,actor_source,actor_id,conversation_id,conversation_version,state,payload_cipher,create_time,update_time) VALUES(?,'test',?,'session',0,?,'encrypted-private-body',?,?)",id,owner,state,created,created);return id;}
 Map<String,Object> preview(){return service.preview(new AiLifecycle.Preview(30));}
 AiLifecycle.Confirm confirm(Map<String,Object> p){return new AiLifecycle.Confirm((String)p.get("token"),true);}
 int bodies(){return jdbc.queryForObject("SELECT COUNT(*) FROM bi_ai_pending_plan WHERE payload_cipher<>''",Integer.class);}
 }
 @Test void previewDoesNotEraseAndExcludesActiveRecentOrOtherOwner()throws Exception{var f=new Fixture();f.add("pending_plan","WAITING",7,40);f.add("pending_plan","EXECUTING",7,40);f.add("pending_plan","DONE",8,40);f.add("pending_plan","DONE",7,2);f.add("analysis_workflow","QUERYING",7,40);var p=f.preview();assertEquals(1,p.get("count"));assertEquals(4,f.bodies());assertFalse(p.toString().contains("encrypted-private-body"));verify(f.caps,atLeastOnce()).require("bi:ai:use");}
 @Test void eraseAndAuditAtomicAndRetryDoesNotRepeat()throws Exception{var f=new Fixture();f.add("pending_plan","WAITING",7,40);f.add("analysis_workflow","WAIT_EXPLAIN",7,40);var p=f.preview();assertEquals(2,f.service.confirm(f.confirm(p)).get("erasedCount"));assertEquals(0,f.bodies());assertEquals(true,f.service.confirm(f.confirm(p)).get("replayed"));assertEquals(1,f.jdbc.queryForObject("SELECT COUNT(*) FROM bi_ai_cleanup_audit",Integer.class));assertEquals(2,f.jdbc.queryForObject("SELECT erased_count FROM bi_ai_cleanup_audit",Integer.class));}
 @Test void changedPayloadOrStateInvalidatesPreviewWithoutDeletion()throws Exception{for(String change:List.of("payload_cipher='new-body'","state='EXECUTING'")){var f=new Fixture();f.add("pending_plan","WAITING",7,40);var p=f.preview();f.jdbc.update("UPDATE bi_ai_pending_plan SET "+change);assertThrows(BiAccessException.class,()->f.service.confirm(f.confirm(p)));assertEquals(1,f.bodies());assertEquals(0,f.jdbc.queryForObject("SELECT COUNT(*) FROM bi_ai_cleanup_audit",Integer.class));}}
 @Test void auditFailureRollsBackErasure()throws Exception{var f=new Fixture();f.add("pending_plan","DONE",7,40);var p=f.preview();f.jdbc.execute("ALTER TABLE bi_ai_cleanup_audit ADD CHECK(erased_count=0)");assertThrows(RuntimeException.class,()->f.service.confirm(f.confirm(p)));assertEquals(1,f.bodies());assertEquals("DONE",f.jdbc.queryForObject("SELECT state FROM bi_ai_pending_plan",String.class));}
 @Test void otherOwnerTamperingAndMissingConfirmationRejected()throws Exception{var f=new Fixture();f.add("pending_plan","DONE",7,40);var p=f.preview();assertThrows(IllegalArgumentException.class,()->f.service.confirm(new AiLifecycle.Confirm((String)p.get("token"),false)));f.actor.set(new BiActor("test",8L,"other",1L,Set.of()));assertThrows(BiAccessException.class,()->f.service.confirm(f.confirm(p)));assertThrows(BiAccessException.class,()->f.service.confirm(new AiLifecycle.Confirm("tampered",true)));assertEquals(1,f.bodies());}
 @Test void boundsAndRecentUpdateAreProtected()throws Exception{var f=new Fixture();f.add("pending_plan","DONE",7,40);f.jdbc.update("UPDATE bi_ai_pending_plan SET update_time=UTC_TIMESTAMP()");assertEquals(0,f.preview().get("count"));for(int days:List.of(0,6,366))assertThrows(IllegalArgumentException.class,()->f.service.preview(new AiLifecycle.Preview(days)));}
 @Test void eachBatchIsBoundedAndKeepsMetadata()throws Exception{var f=new Fixture();for(int i=0;i<55;i++)f.add("pending_plan","DONE",7,40);var p=f.preview();assertEquals(50,p.get("count"));f.service.confirm(f.confirm(p));assertEquals(5,f.bodies());assertEquals(55,f.jdbc.queryForObject("SELECT COUNT(*) FROM bi_ai_pending_plan",Integer.class));}
 @Test void overviewIsOwnerOnlyAndNeverShowsBodies()throws Exception{var f=new Fixture();f.add("pending_plan","DONE",7,40);f.add("pending_plan","FAILED",8,40);var view=f.service.overview();assertFalse(view.toString().contains("encrypted-private-body"));assertFalse(view.toString().contains("FAILED"));assertEquals(false,view.get("automaticCleanup"));}
 @Test void plaintextAndLegacyEnvelopesCannotForgeCleanupTicket()throws Exception{var f=new Fixture();f.add("pending_plan","DONE",7,40);var preview=f.preview();var cipher=new CredentialCipher("1234567890123456");String plain=cipher.decrypt((String)preview.get("token"));assertThrows(BiAccessException.class,()->f.service.confirm(new AiLifecycle.Confirm(plain,true)));assertThrows(BiAccessException.class,()->f.service.confirm(new AiLifecycle.Confirm("enc:"+plain,true)));assertEquals(1,f.bodies());}

}
