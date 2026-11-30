package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiRelationshipContracts;import com.wanfo.bi.security.BiPermission;import java.util.*;import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/bi/ai/relationship-contracts")
public class AiRelationshipContractController {
 private final AiRelationshipContracts service;public AiRelationshipContractController(AiRelationshipContracts service){this.service=service;}
 @GetMapping @BiPermission("bi:ai:manage") public List<Map<String,Object>> list(@RequestParam long datasetId){return service.list(datasetId);}
 @PostMapping @BiPermission("bi:ai:manage") public Map<String,Object> create(@RequestBody AiRelationshipContracts.Save command){return service.save(null,command);}
 @PutMapping("/{id}") @BiPermission("bi:ai:manage") public Map<String,Object> update(@PathVariable String id,@RequestBody AiRelationshipContracts.Save command){return service.save(id,command);}
 private com.wanfo.bi.ai.AiRelationshipObservation observations;
 @org.springframework.beans.factory.annotation.Autowired public void configureObservations(com.wanfo.bi.ai.AiRelationshipObservation observations){this.observations=observations;}
 @PostMapping("/{id}/observe") @BiPermission("bi:ai:manage") public Map<String,Object> observe(@PathVariable String id,@RequestBody com.wanfo.bi.ai.AiRelationshipObservation.Request command){return observations.observe(id,command);}
}
