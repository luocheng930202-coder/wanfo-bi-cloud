package com.wanfo.bi.service;

import com.wanfo.bi.domain.BiMetricDO;
import com.wanfo.bi.mapper.BiMetricMapper;
import com.wanfo.bi.security.*;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Versioned independent baselines. Baseline documents are referenced, never fetched or sent to a model. */
@Service
public class MetricAcceptanceService {
    public record Policy(int expectedVersion, boolean required, int validMinutes, String reason, boolean confirmed) { }
    public record SaveCase(Long id, int expectedVersion, int metricVersion, String title, String periodLabel,
            String baselineKind, String baselineReference, String baselineSha256, String baselineOwner,
            String baselineUnit, String baselineTimeZone, MetricDefinitionService.MetricQueryRequest query,
            String expected, String absoluteTolerance, String relativeTolerance, boolean required,
            boolean active, String reason, boolean confirmed) { }
    private record Prepared(long runId, long caseId, int caseVersion, int metricVersion, String signature, String metricCode,
            String expected, String absoluteTolerance, String relativeTolerance,
            MetricDefinitionService.MetricQueryRequest query) { }
    private final JdbcTemplate db;
    private final BiMetricMapper mapper;
    private final MetricDefinitionService metrics;
    private final MetricAcceptanceGate gate;
    private final CapabilityProvider caps;
    private final BiResourceAuthorizer resources;
    private final CurrentActorProvider actors;
    private final CatalogAuditService audit;
    private final ObjectMapper json;
    private final TransactionTemplate tx;

    public MetricAcceptanceService(JdbcTemplate db, BiMetricMapper mapper, MetricDefinitionService metrics,
            MetricAcceptanceGate gate, CapabilityProvider caps, BiResourceAuthorizer resources,
            CurrentActorProvider actors, CatalogAuditService audit, ObjectMapper json,
            PlatformTransactionManager manager) {
        this.db=db;this.mapper=mapper;this.metrics=metrics;this.gate=gate;this.caps=caps;
        this.resources=resources;this.actors=actors;this.audit=audit;this.json=json;
        this.tx=new TransactionTemplate(manager);
    }

    private BiMetricDO require(long id, String action) {
        caps.require("bi:resource:admin");caps.require("bi:metric:list");caps.require("bi:metric:publish");
        actors.currentActor();if("query".equals(action))caps.require("bi:metric:query");resources.require("metric",id,"view");resources.require("metric",id,action);
        var metric=mapper.get(id);
        if(metric==null)throw new BiAccessException(404,"指标不存在");
        return metric;
    }
    private void same(BiActor original,long id,String action){
        require(id,action);var current=actors.currentActor();
        if(!original.source().equals(current.source())||!original.userId().equals(current.userId()))
            throw new BiAccessException(403,"身份已变化");
    }
    private String text(String value,int max,String label){
        if(value==null||value.isBlank()||value.strip().length()>max||value.chars().anyMatch(c->Character.isISOControl(c)&&c!='\n'))
            throw new IllegalArgumentException("请核对"+label);
        return value.strip();
    }
    private String reason(String value){String result=text(value,1000,"变更原因");if(result.length()<8)throw new IllegalArgumentException("变更原因至少8个字");return result;}
    private void lockPolicy(long id){db.queryForList("SELECT metric_id FROM bi_metric_acceptance_policy WHERE metric_id=? FOR UPDATE",id);}
    private Map<String,Object> caseRow(long id,long caseId,boolean lock){
        var rows=db.queryForList("SELECT * FROM bi_metric_acceptance_case WHERE id=? AND metric_id=?"+(lock?" FOR UPDATE":""),caseId,id);
        if(rows.isEmpty())throw new BiAccessException(404,"验收用例不存在");return rows.get(0);
    }
    private int number(Map<String,Object> row,String key){return ((Number)row.get(key)).intValue();}
    private long insert(String sql,Object...values){
        var keys=new GeneratedKeyHolder();db.update(connection->{var statement=connection.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS);
            for(int i=0;i<values.length;i++)statement.setObject(i+1,values[i]);return statement;},keys);
        if(keys.getKey()==null)throw new IllegalStateException("验收记录未保存");return keys.getKey().longValue();
    }
    private Map<String,Object> display(Map<String,Object> row){
        var out=new LinkedHashMap<>(row);
        out.replaceAll((key,value)->value instanceof Timestamp time?time.toLocalDateTime()+"Z":value);
        return out;
    }
    public Map<String,Object> overview(long id){
        var metric=require(id,"view");var actor=actors.currentActor();
        var definition=(MetricDefinitionService.Definition)metrics.detail(id).get("definition");
        var out=new LinkedHashMap<String,Object>();
        out.put("metric",Map.of("id",id,"name",metric.getName(),"code",metric.getCode(),"version",metric.getVersion(),
                "kind",metric.getKind(),"datasetId",metric.getDatasetId()==null?0L:metric.getDatasetId(),"unit",Objects.toString(definition.unit(),""),"timeZone",Objects.toString(definition.timeZone(),"")));
        var policy=db.queryForList("SELECT * FROM bi_metric_acceptance_policy WHERE metric_id=?",id);
        out.put("policy",policy.isEmpty()?null:display(policy.get(0)));
        out.put("cases",db.queryForList("SELECT * FROM bi_metric_acceptance_case WHERE metric_id=? ORDER BY id LIMIT 50",id).stream().map(this::display).toList());
        out.put("revisions",db.queryForList("SELECT r.* FROM bi_metric_acceptance_revision r JOIN bi_metric_acceptance_case c ON c.id=r.case_id WHERE c.metric_id=? ORDER BY r.id DESC LIMIT 100",id).stream().map(this::display).toList());
        out.put("runs",db.queryForList("SELECT * FROM bi_metric_acceptance_run WHERE metric_id=? ORDER BY id DESC LIMIT 100",id).stream().map(this::display).toList());
        out.put("notice","仅支持原子指标、管理员完整范围的无分组汇总。每个用例固定筛选、单位、时区、基准和版本；验收绕过结果缓存。基准报告的真实性与业务签认仍须负责人核实，合成用例只验证机制。展示最近100次执行，不代表源数据在验收后未变化。");
        same(actor,id,"view");return out;
    }

    public Map<String,Object> configure(long id,Policy command){
        var metric=require(id,"publish");var actor=actors.currentActor();
        if(command==null||!command.confirmed()||command.validMinutes()<5||command.validMinutes()>1440)
            throw new IllegalArgumentException("请明确确认策略，有效期为5～1440分钟");
        String note=reason(command.reason());
        return tx.execute(status->{lockPolicy(id);if(command.required())gate.signature(metric,true);
            int changed=db.update("UPDATE bi_metric_acceptance_policy SET version=version+1,required=?,valid_minutes=?,update_by=?,change_reason=?,update_time=UTC_TIMESTAMP(6) WHERE metric_id=? AND version=?",
                    command.required(),command.validMinutes(),actor.username(),note,id,command.expectedVersion());
            if(changed==0){if(command.expectedVersion()!=0||!db.queryForList("SELECT metric_id FROM bi_metric_acceptance_policy WHERE metric_id=?",id).isEmpty())throw new BiAccessException(409,"策略已变化，请重新加载");
                db.update("INSERT INTO bi_metric_acceptance_policy VALUES(?,1,?,?,?,?,UTC_TIMESTAMP(6))",id,command.required(),command.validMinutes(),actor.username(),note);}
            same(actor,id,"publish");audit.record("METRIC_ACCEPTANCE_POLICY","METRIC",id,null,Map.of("required",command.required(),"version",command.expectedVersion()+1,"validMinutes",command.validMinutes(),"reason",note));
            return Map.of("metricId",id,"version",command.expectedVersion()+1);
        });
    }

    private MetricDefinitionService.MetricQueryRequest query(MetricDefinitionService.MetricQueryRequest input){
        if(input!=null&&input.dimensions()!=null&&!input.dimensions().isEmpty())throw new IllegalArgumentException("验收用例不接受分组，避免将前N项当作全量");
        var filters=input==null||input.filters()==null?List.<com.wanfo.bi.domain.query.QueryModel.Filter>of():List.copyOf(input.filters());
        if(json.writeValueAsString(filters).length()>8000)throw new IllegalArgumentException("验收筛选内容过长");
        if(filters.size()>5)throw new IllegalArgumentException("验收最多5个固定筛选");
        return new MetricDefinitionService.MetricQueryRequest(List.of(),filters,1,15);
    }

    public Map<String,Object> save(long id,SaveCase command){
        caps.require("bi:metric:edit");var metric=require(id,"edit");var actor=actors.currentActor();
        if(command==null||!command.confirmed())throw new IllegalArgumentException("请确认独立基准、范围及负责人");
        if(command.metricVersion()!=metric.getVersion())throw new BiAccessException(409,"指标版本已变化");
        var definition=(MetricDefinitionService.Definition)metrics.detail(id).get("definition");
        if(!"atomic".equals(definition.kind()))throw new IllegalArgumentException("当前仅支持原子指标验收");
        String kind=text(command.baselineKind(),32,"基准类型");
        if(!Set.of("SIGNED_REPORT","SOURCE_RECONCILIATION","SYNTHETIC_FIXTURE").contains(kind))throw new IllegalArgumentException("基准类型无效");
        if("SYNTHETIC_FIXTURE".equals(kind)&&(!metric.getCode().startsWith("qa_")||!metric.getName().startsWith("验收_")))
            throw new IllegalArgumentException("合成基准仅允许用于qa_编码且名称以验收_开头的测试指标");
        String unit=text(command.baselineUnit(),50,"基准单位"),zone=text(command.baselineTimeZone(),64,"基准时区");
        if(!unit.equals(definition.unit())||!zone.equals(definition.timeZone()))throw new IllegalArgumentException("基准单位和时区必须与指标口径完全一致");
        java.time.ZoneId.of(zone);
        String digest=text(command.baselineSha256(),64,"基准文件SHA256").toLowerCase(Locale.ROOT);
        if(!digest.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("请填写基准文件的完整SHA256");
        String title=text(command.title(),200,"验收名称"),period=text(command.periodLabel(),200,"期间及适用范围");
        String reference=text(command.baselineReference(),500,"独立基准来源"),owner=text(command.baselineOwner(),200,"确认负责人");
        String note=reason(command.reason());var request=query(command.query());metrics.validateAcceptance(id,request);
        MetricAcceptanceRules.compare(command.expected(),command.expected(),command.absoluteTolerance(),command.relativeTolerance());
        return tx.execute(status->{lockPolicy(id);String signature=gate.signature(metric,true);long caseId;
            if(command.id()==null){
                if(command.expectedVersion()!=0)throw new BiAccessException(409,"新用例版本无效");
                if(db.queryForObject("SELECT COUNT(*) FROM bi_metric_acceptance_case WHERE metric_id=?",Integer.class,id)>=20)throw new IllegalArgumentException("每个指标最多20个验收用例");
                caseId=insert("INSERT INTO bi_metric_acceptance_case(metric_id,version,metric_version,definition_hash,title,period_label,baseline_kind,baseline_reference,baseline_sha256,baseline_owner,baseline_unit,baseline_timezone,query_json,expected_value,absolute_tolerance,relative_tolerance,required,active,update_by,update_time) VALUES(?,1,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",
                        id,metric.getVersion(),signature,title,period,kind,reference,digest,owner,unit,zone,json.writeValueAsString(request),command.expected(),command.absoluteTolerance(),command.relativeTolerance(),command.required(),command.active(),actor.username());
            }else{
                caseId=command.id();caseRow(id,caseId,true);
                int changed=db.update("UPDATE bi_metric_acceptance_case SET version=version+1,metric_version=?,definition_hash=?,title=?,period_label=?,baseline_kind=?,baseline_reference=?,baseline_sha256=?,baseline_owner=?,baseline_unit=?,baseline_timezone=?,query_json=?,expected_value=?,absolute_tolerance=?,relative_tolerance=?,required=?,active=?,update_by=?,update_time=UTC_TIMESTAMP(6) WHERE id=? AND metric_id=? AND version=?",
                        metric.getVersion(),signature,title,period,kind,reference,digest,owner,unit,zone,json.writeValueAsString(request),command.expected(),command.absoluteTolerance(),command.relativeTolerance(),command.required(),command.active(),actor.username(),caseId,id,command.expectedVersion());
                if(changed!=1)throw new BiAccessException(409,"验收用例已变化，请重新加载");
            }
            var snapshot=new LinkedHashMap<>(display(caseRow(id,caseId,false)));snapshot.put("confirmed",true);snapshot.put("reason",note);snapshot.put("metricDefinition",definition);
            String payload=json.writeValueAsString(snapshot);if(payload.length()>32768)throw new IllegalArgumentException("基准凭证过长");
            db.update("INSERT INTO bi_metric_acceptance_revision(case_id,version,payload_json,actor_source,actor_id,created_at) VALUES(?,?,?,?,?,UTC_TIMESTAMP(6))",caseId,command.expectedVersion()+1,payload,actor.source(),actor.userId());
            same(actor,id,"edit");audit.record("METRIC_ACCEPTANCE_BASELINE","METRIC",id,null,Map.of("caseId",caseId,"caseVersion",command.expectedVersion()+1,"baselineKind",kind,"reason",note));
            return Map.of("id",caseId,"version",command.expectedVersion()+1);
        });
    }

    private Prepared prepare(long id,long caseId,int expectedVersion,BiActor actor){
        return tx.execute(status->{lockPolicy(id);var item=caseRow(id,caseId,true);var metric=require(id,"query");
            caps.require("bi:metric:query");
            if(number(item,"version")!=expectedVersion||!MetricAcceptanceGate.flag(item.get("active")))throw new BiAccessException(409,"验收用例已变化或停用");
            String signature=gate.signature(metric,true);
            if(number(item,"metric_version")!=metric.getVersion()||!signature.equals(item.get("definition_hash")))throw new BiAccessException(409,"指标或来源定义已变化，请重新核对并保存基准");
            db.update("UPDATE bi_metric_acceptance_run SET status='ERROR',error_code='INTERRUPTED',finished_at=UTC_TIMESTAMP(6) WHERE case_id=? AND status='RUNNING' AND started_at<?",caseId,Timestamp.valueOf(java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).minusMinutes(5)));
            if(db.queryForObject("SELECT COUNT(*) FROM bi_metric_acceptance_run WHERE case_id=? AND status='RUNNING'",Integer.class,caseId)>0)throw new BiAccessException(409,"此用例已有执行中的验收，请稍后刷新记录");
            var request=query(json.readValue((String)item.get("query_json"),MetricDefinitionService.MetricQueryRequest.class));
            long runId=insert("INSERT INTO bi_metric_acceptance_run(metric_id,case_id,case_version,metric_version,definition_hash,status,expected_value,actor_source,actor_id,started_at) VALUES(?,?,?,?,?,'RUNNING',?,?,?,UTC_TIMESTAMP(6))",
                    id,caseId,expectedVersion,metric.getVersion(),signature,item.get("expected_value"),actor.source(),actor.userId());
            same(actor,id,"query");return new Prepared(runId,caseId,expectedVersion,metric.getVersion(),signature,metric.getCode(),
                    (String)item.get("expected_value"),(String)item.get("absolute_tolerance"),(String)item.get("relative_tolerance"),request);
        });
    }
    static String actual(Map<String,Object> result,String expectedColumn){
        if(!(result.get("columns") instanceof List<?> columns)||columns.size()!=1||!Objects.equals(columns.get(0),expectedColumn)
                ||!(result.get("rows") instanceof List<?> rows)||rows.size()!=1
                ||!(rows.get(0) instanceof Map<?,?> row)||!row.containsKey(columns.get(0))||row.get(columns.get(0))==null)
            throw new IllegalArgumentException("验收要求单个非NULL汇总值，空结果不能当作零");
        Object value=row.get(columns.get(0));
        if(!(value instanceof Number||value instanceof String))throw new IllegalArgumentException("验收结果不是数值");
        if(value instanceof Number){try{return MetricAcceptanceRules.decimal(new java.math.BigDecimal(value.toString()).toPlainString()).toPlainString();}catch(NumberFormatException invalid){throw new IllegalArgumentException("验收结果不是有限数值");}}
        return MetricAcceptanceRules.decimal(value.toString()).toPlainString();
    }

    public Map<String,Object> run(long id,long caseId,int expectedVersion){
        require(id,"query");caps.require("bi:metric:query");var actor=actors.currentActor();
        var prepared=prepare(id,caseId,expectedVersion,actor);
        try{
            var difference=MetricAcceptanceRules.compare(prepared.expected(),actual(metrics.acceptanceData(id,prepared.query()),prepared.metricCode()),prepared.absoluteTolerance(),prepared.relativeTolerance());
            return tx.execute(status->{lockPolicy(id);var item=caseRow(id,caseId,true);var metric=require(id,"query");
                if(number(item,"version")!=prepared.caseVersion()||metric.getVersion()!=prepared.metricVersion()
                        ||!prepared.signature().equals(gate.signature(metric,true)))throw new BiAccessException(409,"验收期间基准或定义已变化");
                same(actor,id,"query");
                if(db.update("UPDATE bi_metric_acceptance_run SET status=?,actual_value=?,difference_value=?,relative_difference=?,permitted_difference=?,finished_at=UTC_TIMESTAMP(6) WHERE id=? AND status='RUNNING'",
                        difference.status(),difference.actual(),difference.difference(),difference.relativeDifference(),difference.permittedDifference(),prepared.runId())!=1)
                    throw new BiAccessException(409,"执行记录已变化");
                audit.record("METRIC_ACCEPTANCE_RUN","METRIC",id,null,Map.of("caseId",caseId,"runId",prepared.runId(),"status",difference.status()));
                return Map.of("id",prepared.runId(),"status",difference.status(),"difference",difference);
            });
        }catch(Exception failure){
            String code=failure instanceof BiAccessException?"ACCESS_OR_VERSION_CHANGED":failure instanceof IllegalArgumentException?"INVALID_RESULT":"QUERY_FAILED";
            db.update("UPDATE bi_metric_acceptance_run SET status='ERROR',error_code=?,finished_at=UTC_TIMESTAMP(6) WHERE id=? AND status='RUNNING'",code,prepared.runId());
            if(failure instanceof BiAccessException denied)throw denied;
            throw new IllegalArgumentException("验收未通过，已保留失败记录；请检查源数据、范围和单值结果，不会自动重试");
        }
    }
}
