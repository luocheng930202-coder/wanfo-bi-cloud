package com.wanfo.bi.ai;
import com.wanfo.bi.mapper.AiWorkflowRetentionMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
public class AiWorkflowRetentionTest {
 public static java.sql.Timestamp utcTimestamp(){return new java.sql.Timestamp(System.currentTimeMillis());}
 @Test void cleanupWorksWithoutEnterpriseAndCannotEraseAnotherOwner()throws Exception{
  var ds=new DriverManagerDataSource("jdbc:h2:mem:retention_"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1","sa","");
  var db=new JdbcTemplate(ds);
  db.execute("CREATE ALIAS UTC_TIMESTAMP FOR 'com.wanfo.bi.ai.AiWorkflowRetentionTest.utcTimestamp'");
  db.execute("CREATE TABLE bi_ai_analysis_workflow(actor_source VARCHAR,actor_id BIGINT,conversation_id VARCHAR,payload_cipher VARCHAR,state VARCHAR,update_time TIMESTAMP)");
  db.update("INSERT INTO bi_ai_analysis_workflow VALUES('test',7,'s','secret','DONE',NULL),('test',8,'s','other','DONE',NULL),('test',7,'other','keep','DONE',NULL)");
  var factory=new org.mybatis.spring.SqlSessionFactoryBean();factory.setDataSource(ds);var sessions=factory.getObject();sessions.getConfiguration().addMapper(AiWorkflowRetentionMapper.class);
  var mapper=new org.mybatis.spring.SqlSessionTemplate(sessions).getMapper(AiWorkflowRetentionMapper.class);
  assertEquals(1,mapper.erase("test",7,"s"));
  assertEquals("",db.queryForObject("SELECT payload_cipher FROM bi_ai_analysis_workflow WHERE actor_id=7 AND conversation_id='s'",String.class));
  assertEquals("ERASED",db.queryForObject("SELECT state FROM bi_ai_analysis_workflow WHERE actor_id=7 AND conversation_id='s'",String.class));
  assertEquals("other",db.queryForObject("SELECT payload_cipher FROM bi_ai_analysis_workflow WHERE actor_id=8",String.class));
  assertEquals("keep",db.queryForObject("SELECT payload_cipher FROM bi_ai_analysis_workflow WHERE conversation_id='other'",String.class));
 }
}
