package com.wanfo.bi.ai;

import com.wanfo.bi.mapper.AiSemanticMapper;
import com.wanfo.bi.security.*;
import com.wanfo.bi.service.MetricDefinitionService;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Immutable semantic drafts bind existing metric IDs and published versions, never duplicate metric definitions. */
@Service
public class AiSemanticService {
    public record Binding(Long metricId,Integer publishedVersion,List<String> aliases) {}
    public record Definition(String name,String description,List<Binding> metrics) {}
    public record DraftRequest(Long domainId,String code,Integer expectedRevision,Definition definition) {}
    private final AiSemanticMapper mapper;
    private final MetricDefinitionService metrics;
    private final CapabilityProvider caps;
    private final CurrentActorProvider actors;
    private final AiSecretFilter secrets;
    private final boolean enabled;
    private final ObjectMapper json=new ObjectMapper();
    public AiSemanticService(AiSemanticMapper mapper,MetricDefinitionService metrics,CapabilityProvider caps,
                             CurrentActorProvider actors,AiSecretFilter secrets,@Value("${bi.ai.enabled:false}") boolean enabled) {
        this.mapper=mapper;this.metrics=metrics;this.caps=caps;this.actors=actors;this.secrets=secrets;this.enabled=enabled;
    }
    @Transactional
    public Map<String,Object> draft(DraftRequest request) {
        caps.require("bi:ai:manage"); long actor=actors.currentActor().userId();
        if(request==null) throw new IllegalArgumentException("缺少语义草稿");
        validate(request.definition());
        long domain; int expected;
        if(request.domainId()==null) {
            if(request.code()==null || !request.code().matches("[a-z][a-z0-9_]{1,63}")) throw new IllegalArgumentException("业务域编码须为2～64位小写字母、数字或下划线");
            if(request.expectedRevision()!=null && request.expectedRevision()!=0) throw new IllegalArgumentException("新业务域版本应为0");
            Map<String,Object> row=new HashMap<>();row.put("code",request.code());mapper.create(row);
            domain=((Number)row.get("id")).longValue();expected=0;
        } else {
            domain=request.domainId();var row=mapper.lock(domain);
            if(row==null) throw new IllegalArgumentException("业务域不存在");
            expected=((Number)row.get("lastRevision")).intValue();
            if(request.expectedRevision()==null || request.expectedRevision()!=expected) throw new IllegalArgumentException("语义版本已变化，请刷新");
            if(request.code()!=null && !request.code().equals(row.get("code"))) throw new IllegalArgumentException("业务域编码不可修改");
        }
        if(mapper.advance(domain,expected)!=1) throw new IllegalArgumentException("语义版本冲突");
        mapper.insert(domain,expected+1,json.writeValueAsString(request.definition()),actor);
        return Map.of("domainId",domain,"revision",expected+1,"status","DRAFT");
    }
    @Transactional
    public Map<String,Object> publish(long domain,int revision,int expectedRevision) {
        caps.require("bi:ai:manage");long actor=actors.currentActor().userId();
        Map<String,Object> state=mapper.lock(domain);
        if(state==null || ((Number)state.get("lastRevision")).intValue()!=expectedRevision || revision!=expectedRevision)
            throw new IllegalArgumentException("请仅发布最新语义草稿，刷新后重试");
        Map<String,Object> row=mapper.revision(domain,revision);
        if(row==null || !"DRAFT".equals(row.get("status"))) throw new IllegalArgumentException("语义草稿不存在或已发布");
        validate(decode(row));
        if(mapper.approve(domain,revision,actor)!=1 || mapper.activate(domain,revision)!=1) throw new IllegalArgumentException("语义发布冲突");
        return Map.of("domainId",domain,"revision",revision,"status","PUBLISHED");
    }
    public List<Map<String,Object>> visible() {
        caps.require("bi:ai:use");actors.currentActor();
        if(!enabled) throw new BiAccessException(403,"AI业务工具尚未启用");
        List<Map<String,Object>> out=new ArrayList<>();
        for(var row:mapper.published()) {
            Definition definition=decode(row);List<Binding> visible=new ArrayList<>();
            for(var binding:definition.metrics()) {
                try { checkMetric(binding);visible.add(binding); }
                catch(BiAccessException e) { if(e.getCode()!=403) throw e; }
                catch(IllegalArgumentException e) { /* deleted or stale metric is unavailable to AI */ }
            }
            if(!visible.isEmpty() && visible.size()==definition.metrics().size()) {
                Map<String,Object> item=new LinkedHashMap<>();item.put("domainId",row.get("id"));item.put("code",row.get("code"));
                item.put("revision",row.get("revision"));item.put("definition",secrets.sanitize(new Definition(definition.name(),definition.description(),visible)));out.add(item);
            }
        }
        return out;
    }
    private Definition decode(Map<String,Object> row) { return json.readValue((String)row.get("definitionJson"),Definition.class); }
    public List<Map<String,Object>> latest() {
        caps.require("bi:ai:manage");actors.currentActor();
        return exposeDefinitions(mapper.latest());
    }
    public List<Map<String,Object>> history(long domain) {
        caps.require("bi:ai:manage");actors.currentActor();
        return exposeDefinitions(mapper.history(domain));
    }
    private List<Map<String,Object>> exposeDefinitions(List<Map<String,Object>> rows) {
        List<Map<String,Object>> result=new ArrayList<>();
        for(var row:rows) {
            Definition definition=decode(row);boolean allowed=true;
            for(var binding:definition.metrics()) {
                try { metrics.consumerContext(binding.metricId()); }
                catch(BiAccessException e) {if(e.getCode()!=403) throw e;allowed=false;break;}
                catch(IllegalArgumentException e) {allowed=false;break;}
            }
            if(allowed) {Map<String,Object> out=new LinkedHashMap<>(row);out.remove("definitionJson");out.put("definition",secrets.sanitize(definition));result.add(out);}
        }
        return result;
    }
    private void validate(Definition definition) {
        if(definition==null || definition.name()==null || definition.name().isBlank() || definition.name().length()>100
                || definition.description()!=null && definition.description().length()>2000
                || definition.metrics()==null || definition.metrics().isEmpty() || definition.metrics().size()>20)
            throw new IllegalArgumentException("语义名称或指标列表无效（最多20个指标）");
        Set<Long> ids=new HashSet<>();
        for(var binding:definition.metrics()) {
            if(binding==null || binding.metricId()==null || binding.metricId()<1 || binding.publishedVersion()==null || binding.publishedVersion()<1 || !ids.add(binding.metricId()))
                throw new IllegalArgumentException("指标绑定或版本无效、重复");
            if(binding.aliases()==null || binding.aliases().size()>10 || binding.aliases().stream().anyMatch(a->a==null || a.isBlank() || a.length()>100))
                throw new IllegalArgumentException("每个指标最多10个有效别名");
            checkMetric(binding);
        }
    }
    private void checkMetric(Binding binding) {
        Map<String,Object> metric=metrics.consumerContext(binding.metricId());
        if(!"published".equals(metric.get("publishStatus")) || !(metric.get("publishedVersion") instanceof Number v) || v.intValue()!=binding.publishedVersion())
            throw new IllegalArgumentException("指标未发布或口径版本已变化，请重新认证");
        for(String key:List.of("businessDefinition","grain","unit","timeZone"))
            if(!(metric.get(key) instanceof String value) || value.isBlank()) throw new IllegalArgumentException("指标业务定义、粒度、单位和时区必须完整");
    }
}
