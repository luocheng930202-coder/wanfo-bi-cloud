package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiRelationshipReview;
import com.wanfo.bi.security.BiPermission;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/bi/ai/relationship-contracts/{contract}/reviews")
public class AiRelationshipReviewController {
 private final AiRelationshipReview service;
 public AiRelationshipReviewController(AiRelationshipReview service){this.service=service;}
 @GetMapping @BiPermission("bi:ai:manage") public List<Map<String,Object>> list(@PathVariable String contract,@RequestParam int expectedVersion){return service.list(contract,expectedVersion);}
 @PostMapping @BiPermission("bi:ai:manage") public Map<String,Object> submit(@PathVariable String contract,@RequestBody AiRelationshipReview.Submit command){return service.submit(contract,command);}
 @PostMapping("/{id}/withdraw") @BiPermission("bi:ai:manage") public Map<String,Object> withdraw(@PathVariable String contract,@PathVariable String id,@RequestBody AiRelationshipReview.Withdraw command){return service.withdraw(contract,id,command);}
}
