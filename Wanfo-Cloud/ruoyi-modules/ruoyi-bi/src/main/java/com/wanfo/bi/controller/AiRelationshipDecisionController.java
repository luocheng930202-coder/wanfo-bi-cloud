package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiRelationshipDecision;
import com.wanfo.bi.security.BiPermission;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/bi/ai")
public class AiRelationshipDecisionController {
 private final AiRelationshipDecision service;public AiRelationshipDecisionController(AiRelationshipDecision service){this.service=service;}
 @GetMapping("/relationship-reviews/candidates") @BiPermission("bi:ai:manage") public List<Map<String,Object>> candidates(@RequestParam String query){return service.candidates(query);}
 @GetMapping("/relationship-reviews/inbox") @BiPermission("bi:ai:use") public List<Map<String,Object>> inbox(){return service.inbox();}
 @GetMapping("/relationship-reviews/{id}") @BiPermission("bi:ai:use") public Map<String,Object> detail(@PathVariable String id){return service.detail(id);}
 @PostMapping("/relationship-reviews/{id}/decision") @BiPermission("bi:ai:use") public Map<String,Object> decide(@PathVariable String id,@RequestBody AiRelationshipDecision.Decide command){return service.decide(id,command);}
 @PostMapping("/relationship-contracts/{contract}/reviews/{id}/assignment") @BiPermission("bi:ai:manage") public Map<String,Object> assign(@PathVariable String contract,@PathVariable String id,@RequestBody AiRelationshipDecision.Assign command){return service.assign(contract,id,command);}
 @GetMapping("/relationship-contracts/{contract}/reviews/{id}/decision-status") @BiPermission("bi:ai:manage") public Map<String,Object> status(@PathVariable String contract,@PathVariable String id,@RequestParam int expectedVersion){return service.ownerStatus(contract,id,expectedVersion);}
}
