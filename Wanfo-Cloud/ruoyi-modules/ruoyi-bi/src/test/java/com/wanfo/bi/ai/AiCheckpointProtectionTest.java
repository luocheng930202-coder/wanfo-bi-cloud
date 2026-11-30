package com.wanfo.bi.ai;

import com.wanfo.bi.security.BiAccessException;
import java.sql.Timestamp;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;

public class AiCheckpointProtectionTest {
 public static Timestamp utcTimestamp(){return new Timestamp(System.currentTimeMillis());}
 private static class Fixture {
  final JdbcTemplate db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:hold_"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa",""));
  final AiCheckpointProtection guard=new AiCheckpointProtection(db);
  Fixture(){
   db.execute("CREATE ALIAS UTC_TIMESTAMP FOR 'com.wanfo.bi.ai.AiCheckpointProtectionTest.utcTimestamp'");
   db.execute("CREATE TABLE bi_ai_ops_policy(id INT PRIMARY KEY,global_hold BOOLEAN)");db.update("INSERT INTO bi_ai_ops_policy VALUES(1,FALSE)");
   db.execute("CREATE TABLE bi_ai_ops_hold(source_table VARCHAR,source_id VARCHAR,enabled BOOLEAN)");
   db.execute("CREATE TABLE bi_ai_conversation(id VARCHAR,actor_source VARCHAR,actor_id BIGINT,deleted BOOLEAN)");db.update("INSERT INTO bi_ai_conversation VALUES('s','test',7,FALSE)");
   for(String table:new String[]{"bi_ai_pending_plan","bi_ai_analysis_workflow"})db.execute("CREATE TABLE "+table+"(id VARCHAR,conversation_id VARCHAR,actor_source VARCHAR,actor_id BIGINT)");
   db.update("INSERT INTO bi_ai_pending_plan VALUES('p','s','test',7)");
   db.execute("CREATE TABLE bi_ai_checkpoint_archive(conversation_id VARCHAR,actor_source VARCHAR,actor_id BIGINT,status VARCHAR,payload_cipher VARCHAR)");
   db.update("INSERT INTO bi_ai_checkpoint_archive VALUES('s','test',7,'ARCHIVED','owner-cipher'),('s','test',8,'ARCHIVED','other-cipher')");
   db.execute("CREATE TABLE bi_ai_ops_audit(id VARCHAR,actor_source VARCHAR,actor_id BIGINT,action VARCHAR,target VARCHAR,affected INT,created TIMESTAMP)");
  }
 }
 @Test void communityWithoutEnterpriseStillHonorsIndividualHold(){var f=new Fixture();f.db.update("INSERT INTO bi_ai_ops_hold VALUES('bi_ai_pending_plan','p',TRUE)");assertTrue(f.guard.heldForOwnerCleanup("bi_ai_pending_plan","p"));assertThrows(BiAccessException.class,()->f.guard.beforeConversationDelete("test",7,"s"));assertEquals("owner-cipher",f.db.queryForObject("SELECT payload_cipher FROM bi_ai_checkpoint_archive WHERE actor_id=7",String.class));}
 @Test void globalHoldBlocksCleanupAndDeletion(){var f=new Fixture();f.db.update("UPDATE bi_ai_ops_policy SET global_hold=TRUE");assertThrows(BiAccessException.class,()->f.guard.lockForOwnerCleanup());assertThrows(BiAccessException.class,()->f.guard.beforeConversationDelete("test",7,"s"));}
 @Test void deletingOwnerErasesOnlyOwnArchiveAndRetainsAudit(){var f=new Fixture();f.guard.beforeConversationDelete("test",7,"s");assertEquals("",f.db.queryForObject("SELECT payload_cipher FROM bi_ai_checkpoint_archive WHERE actor_id=7",String.class));assertEquals("other-cipher",f.db.queryForObject("SELECT payload_cipher FROM bi_ai_checkpoint_archive WHERE actor_id=8",String.class));assertEquals(1,f.db.queryForObject("SELECT COUNT(*) FROM bi_ai_ops_audit",Integer.class));}
 @Test void unknownOwnerAndMissingPolicyFailClosed(){var f=new Fixture();assertThrows(BiAccessException.class,()->f.guard.beforeConversationDelete("test",9,"s"));f.db.update("DELETE FROM bi_ai_ops_policy");assertThrows(RuntimeException.class,()->f.guard.lockForOwnerCleanup());assertThrows(IllegalArgumentException.class,()->f.guard.heldForOwnerCleanup("arbitrary_table","p"));}
}
