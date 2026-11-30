package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiLifecycle;
import com.wanfo.bi.security.BiPermission;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/bi/ai/lifecycle")
public class AiLifecycleController {
 private final AiLifecycle service;
 public AiLifecycleController(AiLifecycle service){this.service=service;}
 @GetMapping @BiPermission("bi:ai:use") public Map<String,Object> overview(){return service.overview();}
 @PostMapping("/preview") @BiPermission("bi:ai:use") public Map<String,Object> preview(@RequestBody AiLifecycle.Preview command){return service.preview(command);}
 @PostMapping("/confirm") @BiPermission("bi:ai:use") public Map<String,Object> confirm(@RequestBody AiLifecycle.Confirm command){return service.confirm(command);}
}
