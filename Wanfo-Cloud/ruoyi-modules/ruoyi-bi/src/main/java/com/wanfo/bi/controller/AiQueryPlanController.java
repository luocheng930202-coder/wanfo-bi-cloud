package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiQueryPlanner;
import com.wanfo.bi.security.BiPermission;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController @RequestMapping("/bi/ai/query-plan")
public class AiQueryPlanController {
 private final AiQueryPlanner planner;private final com.wanfo.bi.ai.AiQueryExecution execution;public AiQueryPlanController(AiQueryPlanner planner,com.wanfo.bi.ai.AiQueryExecution execution){this.planner=planner;this.execution=execution;}
 @GetMapping("/{id}/fields") @BiPermission("bi:ai:use") public List<Map<String,Object>> fields(@PathVariable long id){return planner.fields(id);}
 @PostMapping @BiPermission("bi:ai:use") public Map<String,Object> plan(@RequestBody AiQueryPlanner.Request request){return execution.prepare(request);}
 @PostMapping("/{ticket}/execute") @BiPermission("bi:ai:use") public Map<String,Object> execute(@PathVariable String ticket){return execution.execute(ticket);}
 @PostMapping("/{snapshotId}/explain") @BiPermission("bi:ai:use") public com.wanfo.bi.ai.AiRunService.Answer explain(@PathVariable String snapshotId,@RequestBody com.wanfo.bi.ai.AiQueryExecution.Explain command){return execution.explain(snapshotId,command);}
 @GetMapping("/metric/{id}") @BiPermission("bi:ai:use") public Map<String,Object> metric(@PathVariable long id){return execution.metricOptions(id);}
 @PostMapping("/metric/{id}") @BiPermission("bi:ai:use") public Map<String,Object> metric(@PathVariable long id,@RequestBody com.wanfo.bi.ai.AiQueryExecution.MetricPlan command){return execution.prepareMetric(id,command);}
}
