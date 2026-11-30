package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiRunService;
import com.wanfo.bi.ai.AiAssetTools;
import com.wanfo.bi.security.BiPermission;
import org.springframework.web.bind.annotation.*;
import java.util.*;
@RestController
@RequestMapping("/bi/ai/runs")
public class AiRunController {
 private final AiRunService service;private final AiAssetTools assets;
 public AiRunController(AiRunService service,AiAssetTools assets){this.service=service;this.assets=assets;}
 @GetMapping("/assets/{type}/{id}") @BiPermission("bi:ai:use") public Map<String,Object> evidence(@PathVariable String type,@PathVariable long id){return assets.evidence(type,id);}
 @GetMapping("/assets") @BiPermission("bi:ai:use") public Map<String,Object> assets(@RequestParam(defaultValue="") String query){return assets.search(query);}
 @GetMapping @BiPermission("bi:ai:use") public List<Map<String,Object>> history(){return service.history();}
 @GetMapping("/providers") @BiPermission("bi:ai:use") public Map<String,Object> providers(){return service.providers();}
 @PostMapping @BiPermission("bi:ai:use") public AiRunService.Answer run(@RequestBody AiRunService.Request request){return service.execute(request);}
 @PostMapping("/{id}/cancel") @BiPermission("bi:ai:use") public Map<String,Object> cancel(@PathVariable String id){return service.cancel(id);}
}
