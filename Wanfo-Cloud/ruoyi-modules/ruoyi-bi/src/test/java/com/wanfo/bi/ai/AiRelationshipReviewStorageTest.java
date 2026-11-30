package com.wanfo.bi.ai;
import com.wanfo.bi.mapper.AiRelationshipReviewMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiRelationshipReviewStorageTest {
 org.springframework.jdbc.datasource.DriverManagerDataSource data()throws Exception{
  var ds=new org.springframework.jdbc.datasource.DriverManagerDataSource("jdbc:h2:mem:review_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_UPPER=FALSE;DB_CLOSE_DELAY=-1","sa","");
  try(var c=ds.getConnection();var s=c.createStatement()){
   for(String file:List.of("V75__ai_relationship_contract.sql","V76__ai_relationship_review_evidence.sql"))try(var resource=getClass().getResourceAsStream("/db/migration/bi/"+file)){assertNotNull(resource);for(var statement:new String(resource.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).split(";"))if(!statement.isBlank())s.execute(statement);}
   s.execute("CREATE ALIAS UTC_TIMESTAMP FOR \"com.wanfo.bi.ai.AiRelationshipContractStorageTest.utcTimestamp\"");s.execute("INSERT INTO bi_ai_relationship_contract(id,actor_source,actor_id,left_dataset_id,right_dataset_id,payload_cipher,create_time,update_time) VALUES('doc','test',7,9,10,'encrypted',UTC_TIMESTAMP(),UTC_TIMESTAMP())");
  }return ds;
 }
 AiRelationshipReviewMapper mapper(javax.sql.DataSource ds)throws Exception{var factory=new org.mybatis.spring.SqlSessionFactoryBean();factory.setDataSource(ds);var f=factory.getObject();f.getConfiguration().addMapper(AiRelationshipReviewMapper.class);return new org.mybatis.spring.SqlSessionTemplate(f).getMapper(AiRelationshipReviewMapper.class);}
 @Test void realMigrationOwnerIsolationAppendOnlyWithdrawalAndUniqueId()throws Exception{
  var ds=data();var m=mapper(ds);assertEquals(1,m.create("r","test",7,"doc",1,"encrypted immutable"));assertNull(m.get("r","test",8));assertTrue(m.list("doc","other",7).isEmpty());assertEquals(0,m.withdraw("r","test",8));assertEquals(1,m.withdraw("r","test",7));var row=m.get("r","test",7);assertEquals(1,((Number)row.get("withdrawn")).intValue());assertEquals("encrypted immutable",row.get("payload"));assertThrows(org.springframework.dao.DuplicateKeyException.class,()->m.create("r","test",7,"doc",1,"replacement"));assertEquals("encrypted immutable",m.get("r","test",7).get("payload"));assertThrows(org.springframework.dao.DuplicateKeyException.class,()->m.withdraw("r","test",7));
 }
 @Test void actualInsertRollsBackWhenScopeChangesAtFinalCheck()throws Exception{
  var ds=data();var m=mapper(ds);var fixture=new AiRelationshipReviewTest();fixture.setup();when(fixture.observations.evidenceValid("doc",1,"proof")).thenReturn(true,false);
  var service=new AiRelationshipReview(fixture.contracts,fixture.observations,m,fixture.cipher,new AiSecretFilter(),new org.springframework.jdbc.datasource.DataSourceTransactionManager(ds),java.time.Clock.fixed(fixture.now,java.time.ZoneOffset.UTC));
  assertThrows(com.wanfo.bi.security.BiAccessException.class,()->service.submit("doc",fixture.command()));assertEquals(0,new org.springframework.jdbc.core.JdbcTemplate(ds).queryForObject("SELECT COUNT(*) FROM bi_ai_relationship_review",Integer.class));
 }
}
