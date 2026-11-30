package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiDialogue;
import com.wanfo.bi.security.BiPermission;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/bi/ai/conversations/{id}/dialogue")
public class AiDialogueController {
 private final AiDialogue service;
 public AiDialogueController(AiDialogue service){this.service=service;}
 @PostMapping @BiPermission("bi:ai:use") public Map<String,Object> message(@PathVariable String id,@RequestBody AiDialogue.Message command){return service.message(id,command);}
 @PostMapping("/execute") @BiPermission("bi:ai:use") public Map<String,Object> execute(@PathVariable String id,@RequestBody AiDialogue.Execute command){return service.execute(id,command);}
 @GetMapping("/plans") @BiPermission("bi:ai:use") public java.util.List<Map<String,Object>> plans(@PathVariable String id){return service.plans(id);}
 @GetMapping("/plans/{planId}") @BiPermission("bi:ai:use") public Map<String,Object> restore(@PathVariable String id,@PathVariable String planId){return service.restorePlan(id,planId);}
 @PostMapping("/plans") @BiPermission("bi:ai:use") public Map<String,Object> savePlan(@PathVariable String id,@RequestBody AiDialogue.SavePlan command){return service.savePlan(id,command);}
 @PostMapping("/plans/{planId}/cancel") @BiPermission("bi:ai:use") public Map<String,Object> cancelPlan(@PathVariable String id,@PathVariable String planId){return service.cancelPlan(id,planId);}
}
