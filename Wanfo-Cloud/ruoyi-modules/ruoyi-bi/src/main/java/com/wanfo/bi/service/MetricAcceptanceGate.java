package com.wanfo.bi.service;

import com.wanfo.bi.datasource.snapshot.SnapshotRegistry;
import com.wanfo.bi.domain.BiMetricDO;
import com.wanfo.bi.security.BiAccessException;
import com.wanfo.bi.security.CapabilityProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/** Mandatory dependency of metric publication; no dependency on the query/metric coordinator. */
@Service
public class MetricAcceptanceGate {
    private final JdbcTemplate db;
    private final CapabilityProvider caps;
    private final ObjectMapper json;
    private final CatalogAuditService audit;

    public MetricAcceptanceGate(JdbcTemplate db, CapabilityProvider caps, ObjectMapper json, CatalogAuditService audit) {
        this.db=db;this.caps=caps;this.json=json;this.audit=audit;
    }

    private Object canonical(Object value) {
        if (value instanceof Map<?,?> map) {
            var sorted = new TreeMap<String,Object>();
            map.forEach((key,item) -> sorted.put(String.valueOf(key), canonical(item)));
            return sorted;
        }
        if (value instanceof List<?> list) return list.stream().map(this::canonical).toList();
        return value;
    }

    /** Hash only: never exposes source connection strings, SQL, formulas or credentials. */
    public String signature(BiMetricDO metric, boolean lock) {
        if (!"atomic".equals(metric.getKind()) || metric.getDatasetId() == null) {
            throw new IllegalArgumentException("核心指标验收当前仅支持有明确数据集的原子指标");
        }
        String suffix=lock?" FOR UPDATE":"";
        if(lock){
            var current=db.queryForList("SELECT version,definition_json FROM bi_metric WHERE id=? AND del_flag='0' FOR UPDATE",metric.getId());
            if(current.isEmpty()||((Number)current.get(0).get("version")).intValue()!=metric.getVersion()
                    ||!Objects.equals(current.get(0).get("definition_json"),metric.getDefinitionJson()))
                throw new BiAccessException(409,"指标定义已变化");
        }
        var rows=db.queryForList("SELECT id,type,datasource_id,warehouse_model_id,source_catalog,source_table,sql_text,union_sql,model_json FROM bi_dataset_table WHERE id=? AND del_flag='0'"+suffix,metric.getDatasetId());
        if(rows.isEmpty())throw new BiAccessException(409,"验收数据集已变化");
        var dataset=rows.get(0);
        var registeredFields=db.queryForList("SELECT id,origin_name,source_name,origin_type,show_name,dim_flag,ext_flag,ext_formula,date_format,group_name,status FROM bi_dataset_field WHERE dataset_id=? AND del_flag='0' ORDER BY id"+suffix,metric.getDatasetId());
        String sourceColumns="SELECT id,type,schema_name,source_schema,jdbc_url,username,driver_class FROM bi_datasource WHERE del_flag='0' AND status='0'";
        var connections="sql".equals(dataset.get("type"))||dataset.get("datasource_id")==null
                ?db.queryForList(sourceColumns+" ORDER BY id"+suffix)
                :db.queryForList(sourceColumns+" AND id=?"+suffix,dataset.get("datasource_id"));
        if(connections.isEmpty())throw new BiAccessException(409,"验收数据源不可用");
        var versions=new ArrayList<Object>();
        for(var source:connections)if(SnapshotRegistry.supports(Objects.toString(source.get("type")))){
            var snapshot=db.queryForList("SELECT version FROM bi_source_snapshot WHERE datasource_id=?"+suffix,source.get("id"));
            if(snapshot.isEmpty())throw new BiAccessException(409,"验收快照已变化");
            versions.add(List.of(source.get("id"),snapshot.get(0).get("version")));
        }
        var document=Arrays.asList(json.readValue(metric.getDefinitionJson(),Object.class),dataset,registeredFields,connections,versions);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(json.writeValueAsString(canonical(document)).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Called inside the publication transaction, at both submission and final approval. */
    public void requirePublish(BiMetricDO metric) {
        var policies = db.queryForList("SELECT * FROM bi_metric_acceptance_policy WHERE metric_id=? FOR UPDATE", metric.getId());
        if (policies.isEmpty() || !flag(policies.get(0).get("required"))) return;
        caps.require("bi:resource:admin");
        caps.require("bi:metric:query");
        var cases = db.queryForList("SELECT * FROM bi_metric_acceptance_case WHERE metric_id=? AND required=TRUE AND active=TRUE ORDER BY id", metric.getId());
        if (cases.isEmpty()) throw blocked();
        String signature = signature(metric, true);
        int minutes = ((Number)policies.get(0).get("valid_minutes")).intValue();
        var receipts=new ArrayList<Map<String,Object>>();
        for (var item : cases) {
            if (!Objects.equals(item.get("definition_hash"), signature)
                    || ((Number)item.get("metric_version")).intValue() != metric.getVersion()) throw blocked();
            var runs = db.queryForList("SELECT *,TIMESTAMPDIFF(SECOND,finished_at,UTC_TIMESTAMP(6)) AS age_seconds FROM bi_metric_acceptance_run WHERE case_id=? ORDER BY id DESC LIMIT 1", item.get("id"));
            if (runs.isEmpty()) throw blocked();
            var run = runs.get(0);
            if (!"PASSED".equals(run.get("status"))
                    || !Objects.equals(run.get("definition_hash"), signature)
                    || ((Number)run.get("case_version")).intValue() != ((Number)item.get("version")).intValue()
                    || ((Number)run.get("metric_version")).intValue() != metric.getVersion()
                    || !(run.get("age_seconds") instanceof Number age) || age.longValue() < 0
                    || age.longValue() >= minutes * 60L) throw blocked();
            receipts.add(Map.of("caseId",item.get("id"),"caseVersion",item.get("version"),"runId",run.get("id")));
        }
        audit.record("METRIC_ACCEPTANCE_RELEASE","METRIC",metric.getId(),null,Map.of("metricVersion",metric.getVersion(),"policyVersion",policies.get(0).get("version"),"validMinutes",minutes,"definitionHash",signature,"cases",receipts));
    }

    static boolean flag(Object value) { return Boolean.TRUE.equals(value) || value instanceof Number n && n.intValue() != 0; }
    private BiAccessException blocked() { return new BiAccessException(409, "核心指标缺少当前版本的有效验收通过记录；请核对独立基准并重新验收后发布"); }
}
