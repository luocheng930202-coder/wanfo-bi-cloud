package com.wanfo.bi.service;

import com.wanfo.bi.datasource.snapshot.SnapshotRegistry;
import com.wanfo.bi.domain.BiMetricDO;
import com.wanfo.bi.mapper.BiMetricMapper;
import com.wanfo.bi.security.*;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class MetricAcceptanceStorageTest {
    public static Timestamp utcTimestamp(int precision){return Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));}
    static class Fixture {
        final DriverManagerDataSource source=new DriverManagerDataSource("jdbc:h2:mem:acceptance_"+UUID.randomUUID()+";MODE=MySQL;DATABASE_TO_UPPER=FALSE;DB_CLOSE_DELAY=-1","sa","");
        final JdbcTemplate db=new JdbcTemplate(source);
        final DataSourceTransactionManager manager=new DataSourceTransactionManager(source);
        final CapabilityProvider caps=mock(CapabilityProvider.class);
        final BiMetricMapper mapper=mock(BiMetricMapper.class);
        final MetricDefinitionService metrics=mock(MetricDefinitionService.class);
        final BiResourceAuthorizer resources=mock(BiResourceAuthorizer.class);
        final CatalogAuditService audit=mock(CatalogAuditService.class);
        final JsonMapper json=JsonMapper.builder().build();
        final BiMetricDO metric=new BiMetricDO();
        final MetricAcceptanceGate gate=new MetricAcceptanceGate(db,caps,json,audit);
        final MetricAcceptanceService service=new MetricAcceptanceService(db,mapper,metrics,gate,caps,resources,
                ()->new BiActor("test",7L,"verifier",null,Set.of()),audit,json,manager);
        Fixture()throws Exception {
            db.execute("CREATE ALIAS UTC_TIMESTAMP FOR 'com.wanfo.bi.service.MetricAcceptanceStorageTest.utcTimestamp'");
            db.execute("CREATE TABLE bi_metric(id BIGINT PRIMARY KEY,version INT,definition_json LONGTEXT,del_flag VARCHAR)");
            db.execute("CREATE TABLE bi_dataset_table(id BIGINT PRIMARY KEY,type VARCHAR,datasource_id BIGINT,warehouse_model_id BIGINT,source_catalog VARCHAR,source_table VARCHAR,sql_text LONGTEXT,union_sql LONGTEXT,model_json LONGTEXT,del_flag VARCHAR)");
            db.execute("CREATE TABLE bi_dataset_field(id BIGINT PRIMARY KEY,dataset_id BIGINT,origin_name VARCHAR,source_name VARCHAR,origin_type VARCHAR,show_name VARCHAR,dim_flag INT,ext_flag VARCHAR,ext_formula VARCHAR,date_format VARCHAR,group_name VARCHAR,status VARCHAR,del_flag VARCHAR)");
            db.execute("CREATE TABLE bi_datasource(id BIGINT PRIMARY KEY,type VARCHAR,schema_name VARCHAR,source_schema VARCHAR,jdbc_url VARCHAR,username VARCHAR,driver_class VARCHAR,status VARCHAR,del_flag VARCHAR)");
            try(var connection=source.getConnection();var statement=connection.createStatement();var in=getClass().getResourceAsStream("/db/migration/bi/V87__metric_acceptance.sql")){
                statement.execute(new String(in.readAllBytes(),StandardCharsets.UTF_8));
            }
            var definition=new MetricDefinitionService.Definition(1,"验收_核心采购金额","qa_core_purchase","atomic",9L,
                    new MetricDefinitionService.MeasureSpec("amount","SUM"),List.of(),List.of("school_name"),List.of(),null,List.of(),null,
                    "已登记学校订单金额","订单明细","元","Asia/Shanghai","合成验收");
            metric.setId(103L);metric.setVersion(0);metric.setKind("atomic");metric.setDatasetId(9L);
            metric.setName(definition.name());metric.setCode(definition.code());metric.setDefinitionJson(json.writeValueAsString(definition));
            when(mapper.get(103L)).thenReturn(metric);
            when(metrics.detail(103L)).thenReturn(Map.of("definition",definition));
            db.update("INSERT INTO bi_metric VALUES(103,0,?,'0')",metric.getDefinitionJson());
            db.update("INSERT INTO bi_dataset_table(id,type,datasource_id,union_sql,del_flag) VALUES(9,'table',3,'SELECT amount,school_name FROM fixture','0')");
            db.update("INSERT INTO bi_dataset_field(id,dataset_id,origin_name,origin_type,show_name,dim_flag,ext_flag,status,del_flag) VALUES(1,9,'amount','DECIMAL','采购金额',0,'0','0','0')");
            db.update("INSERT INTO bi_datasource VALUES(3,'mysql','demo','fixture','jdbc:synthetic:only','reader','synthetic.Driver','0','0')");
            when(metrics.acceptanceData(eq(103L),any())).thenReturn(result("550.00"));
        }
        static Map<String,Object> result(String value){return Map.of("columns",List.of("qa_core_purchase"),"rows",List.of(Map.of("qa_core_purchase",new java.math.BigDecimal(value))));}
        MetricAcceptanceService.SaveCase command(Long id,int version,String expected){return new MetricAcceptanceService.SaveCase(id,version,0,
                "合成采购金额基准","固定订单快照：仅已登记学校","SYNTHETIC_FIXTURE","synthetic fixture v1","a".repeat(64),"合成验收负责人",
                "元","Asia/Shanghai",null,expected,"0","0",true,true,"核对合成基准并登记验收",true);}
        long add(){return ((Number)service.save(103,command(null,0,"550")).get("id")).longValue();}
        void enable(){service.configure(103,new MetricAcceptanceService.Policy(0,true,60,"启用合成核心指标验收阻断",true));}
        void publishCheck(){new TransactionTemplate(manager).executeWithoutResult(status->gate.requirePublish(metric));}
    }

    @Test void missingFailedAndChangedBaselinesBlockAndFreshExactRunAllowsPublication()throws Exception {
        var f=new Fixture();f.enable();assertThrows(BiAccessException.class,f::publishCheck);
        long id=f.add();assertThrows(BiAccessException.class,f::publishCheck);
        assertEquals("PASSED",f.service.run(103,id,1).get("status"));f.publishCheck();
        f.service.save(103,f.command(id,1,"600"));assertThrows(BiAccessException.class,f::publishCheck);
        assertEquals("FAILED",f.service.run(103,id,2).get("status"));assertThrows(BiAccessException.class,f::publishCheck);
        assertEquals("-50.00",f.db.queryForObject("SELECT difference_value FROM bi_metric_acceptance_run ORDER BY id DESC LIMIT 1",String.class));
    }
    @Test void sourceChangesExpiryAndLaterInterruptedRunNeverReuseEarlierPass()throws Exception {
        var f=new Fixture();f.enable();long id=f.add();f.service.run(103,id,1);f.publishCheck();
        f.db.update("UPDATE bi_metric_acceptance_run SET finished_at=?",Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC).minusHours(2)));
        assertThrows(BiAccessException.class,f::publishCheck);
        f.service.run(103,id,1);f.db.update("UPDATE bi_datasource SET jdbc_url='jdbc:changed:source'");
        assertThrows(BiAccessException.class,f::publishCheck);
        assertThrows(BiAccessException.class,()->f.service.run(103,id,1));
    }
    @Test void fieldChangeDuringReadRecordsErrorAndNoPass()throws Exception {
        var f=new Fixture();f.enable();long id=f.add();
        when(f.metrics.acceptanceData(eq(103L),any())).thenAnswer(call->{f.db.update("UPDATE bi_dataset_field SET ext_formula='changed'");return Fixture.result("550");});
        assertThrows(BiAccessException.class,()->f.service.run(103,id,1));
        assertEquals("ERROR",f.db.queryForObject("SELECT status FROM bi_metric_acceptance_run",String.class));
        assertThrows(BiAccessException.class,f::publishCheck);
    }
    @Test void nullEmptyAndMultipleRowsRecordFailureInsteadOfZeroOrPartialSuccess()throws Exception {
        for(var result:List.of(Map.<String,Object>of("columns",List.of("value"),"rows",List.of()),
                Map.<String,Object>of("columns",List.of("value"),"rows",List.of(Collections.singletonMap("value",null))),
                Map.<String,Object>of("columns",List.of("value"),"rows",List.of(Map.of("value",550),Map.of("value",1))))){
            var f=new Fixture();long id=f.add();when(f.metrics.acceptanceData(eq(103L),any())).thenReturn(result);
            assertThrows(IllegalArgumentException.class,()->f.service.run(103,id,1));
            assertEquals("ERROR",f.db.queryForObject("SELECT status FROM bi_metric_acceptance_run",String.class));
        }
    }
    @Test void deniedAdministratorAndWrongBaselineUnitCannotReadOrSaveAcceptance()throws Exception {
        var f=new Fixture();doThrow(new BiAccessException(403,"denied")).when(f.caps).require("bi:resource:admin");
        assertThrows(BiAccessException.class,()->f.service.overview(103));assertThrows(BiAccessException.class,()->f.service.save(103,f.command(null,0,"550")));
        assertEquals(0,f.db.queryForObject("SELECT COUNT(*) FROM bi_metric_acceptance_case",Integer.class));verifyNoInteractions(f.metrics);
    }
    @Test void policyAndCaseEditsAreOptimisticAndAuditFailureRollsBackBaseline()throws Exception {
        var f=new Fixture();f.enable();assertThrows(BiAccessException.class,()->f.service.configure(103,new MetricAcceptanceService.Policy(0,false,60,"错误旧版本不能关闭验收",true)));
        long id=f.add();assertThrows(BiAccessException.class,()->f.service.save(103,f.command(id,0,"600")));
        doThrow(new IllegalStateException("audit failed")).when(f.audit).record(eq("METRIC_ACCEPTANCE_BASELINE"),anyString(),anyLong(),isNull(),anyMap());
        assertThrows(IllegalStateException.class,()->f.service.save(103,f.command(id,1,"600")));
        assertEquals(1,f.db.queryForObject("SELECT version FROM bi_metric_acceptance_case",Integer.class));
        assertEquals("550",f.db.queryForObject("SELECT expected_value FROM bi_metric_acceptance_case",String.class));
        assertEquals(1,f.db.queryForObject("SELECT COUNT(*) FROM bi_metric_acceptance_revision",Integer.class));
    }
    @Test void scalarPrecisionRetainedAndBooleanOrNonfiniteValuesRejected(){
        assertEquals("9007199254740993.12",MetricAcceptanceService.actual(Fixture.result("9007199254740993.12"),"qa_core_purchase"));
        for(Object value:List.of(true,Double.NaN,Double.POSITIVE_INFINITY))assertThrows(IllegalArgumentException.class,()->MetricAcceptanceService.actual(Map.of("columns",List.of("v"),"rows",List.of(Map.of("v",value))),"v"));
    }
    @Test void unexpectedMetricAliasCannotPassEvenWithCoincidentallyEqualValue()throws Exception{var f=new Fixture();long id=f.add();when(f.metrics.acceptanceData(eq(103L),any())).thenReturn(Map.of("columns",List.of("other_metric"),"rows",List.of(Map.of("other_metric",550))));assertThrows(IllegalArgumentException.class,()->f.service.run(103,id,1));assertEquals("ERROR",f.db.queryForObject("SELECT status FROM bi_metric_acceptance_run",String.class));}
    @Test void explicitlyAuditedDisableDoesNotDependOnUnavailableSourceOrSupportedKind()throws Exception{var f=new Fixture();f.enable();f.db.update("DELETE FROM bi_datasource");f.metric.setKind("derived");f.service.configure(103,new MetricAcceptanceService.Policy(1,false,60,"明确关闭故障指标发布验收策略",true));assertEquals(false,f.db.queryForObject("SELECT required FROM bi_metric_acceptance_policy",Boolean.class));f.publishCheck();assertThrows(IllegalArgumentException.class,()->f.service.configure(103,new MetricAcceptanceService.Policy(2,true,60,"不支持指标不能重新开启策略",true)));}
    @Test void baselineEditsRetainImmutablePriorScopeOwnerAndFileEvidence()throws Exception{var f=new Fixture();long id=f.add();f.service.save(103,f.command(id,1,"600"));var history=f.db.queryForList("SELECT version,payload_json FROM bi_metric_acceptance_revision ORDER BY version");assertEquals(2,history.size());var first=f.json.readValue((String)history.get(0).get("payload_json"),Map.class);var second=f.json.readValue((String)history.get(1).get("payload_json"),Map.class);assertEquals("550",first.get("expected_value"));assertEquals("600",second.get("expected_value"));assertEquals("a".repeat(64),first.get("baseline_sha256"));assertEquals(true,first.get("confirmed"));assertNotNull(first.get("period_label"));assertNotNull(first.get("baseline_owner"));assertNotNull(first.get("query_json"));assertEquals("SUM",((Map<?,?>)((Map<?,?>)first.get("metricDefinition")).get("measure")).get("agg"));}
    @Test void publicationReceiptContainsExactSuccessfulRunAndAuditFailureBlocks()throws Exception{var f=new Fixture();f.enable();long id=f.add();var result=f.service.run(103,id,1);f.publishCheck();var receipt=org.mockito.ArgumentCaptor.forClass(Map.class);verify(f.audit).record(eq("METRIC_ACCEPTANCE_RELEASE"),eq("METRIC"),eq(103L),isNull(),receipt.capture());assertEquals(List.of(Map.of("caseId",id,"caseVersion",1,"runId",result.get("id"))),receipt.getValue().get("cases"));doThrow(new IllegalStateException("audit failed")).when(f.audit).record(eq("METRIC_ACCEPTANCE_RELEASE"),anyString(),anyLong(),isNull(),anyMap());assertThrows(IllegalStateException.class,f::publishCheck);}
    @Test void warehouseBindingChangeInvalidatesEarlierSourceProof()throws Exception{var f=new Fixture();f.enable();long id=f.add();f.service.run(103,id,1);f.publishCheck();f.db.update("UPDATE bi_dataset_table SET warehouse_model_id=8 WHERE id=9");assertThrows(BiAccessException.class,f::publishCheck);}
}
