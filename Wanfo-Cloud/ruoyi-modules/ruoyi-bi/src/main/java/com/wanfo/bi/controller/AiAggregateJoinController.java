package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiAggregateJoinQueries;
import com.wanfo.bi.security.BiPermission;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/bi/ai/aggregate-joins")
public class AiAggregateJoinController {
 private final AiAggregateJoinQueries queries;
 public AiAggregateJoinController(AiAggregateJoinQueries queries){this.queries=queries;}
 @PostMapping("/plan") @BiPermission("bi:ai:use") public Map<String,Object> plan(@RequestBody AiAggregateJoinQueries.Plan command){return queries.plan(command);}
 @PostMapping("/execute") @BiPermission("bi:ai:use") public Map<String,Object> execute(@RequestBody AiAggregateJoinQueries.Execute command){return queries.execute(command);}
}
