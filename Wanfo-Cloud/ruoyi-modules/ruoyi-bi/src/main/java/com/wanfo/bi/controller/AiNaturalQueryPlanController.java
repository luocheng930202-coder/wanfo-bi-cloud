package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiNaturalQueryPlan;import com.wanfo.bi.security.BiPermission;import org.springframework.web.bind.annotation.*;import java.util.Map;
@RestController @RequestMapping("/bi/ai/query-plan")
public class AiNaturalQueryPlanController {
 private final AiNaturalQueryPlan service;public AiNaturalQueryPlanController(AiNaturalQueryPlan service){this.service=service;}
 @PostMapping("/propose") @BiPermission("bi:ai:use") public Map<String,Object> propose(@RequestBody AiNaturalQueryPlan.Request request){return service.propose(request);}
}
