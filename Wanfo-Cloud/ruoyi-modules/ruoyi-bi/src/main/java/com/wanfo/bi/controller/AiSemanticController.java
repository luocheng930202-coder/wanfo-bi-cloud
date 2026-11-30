package com.wanfo.bi.controller;

import com.wanfo.bi.ai.AiSemanticService;
import com.wanfo.bi.security.BiPermission;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/bi/ai/semantics")
public class AiSemanticController {
    private final AiSemanticService service;
    public AiSemanticController(AiSemanticService service) { this.service=service; }
    public record PublishRequest(int expectedRevision) {}
    @GetMapping("/management") @BiPermission("bi:ai:manage")
    public List<Map<String,Object>> latest() { return service.latest(); }
    @GetMapping("/{domainId}/history") @BiPermission("bi:ai:manage")
    public List<Map<String,Object>> history(@PathVariable long domainId) { return service.history(domainId); }
    @PostMapping("/drafts") @BiPermission("bi:ai:manage")
    public Map<String,Object> draft(@RequestBody AiSemanticService.DraftRequest request) { return service.draft(request); }
    @PostMapping("/{domainId}/revisions/{revision}/publish") @BiPermission("bi:ai:manage")
    public Map<String,Object> publish(@PathVariable long domainId,@PathVariable int revision,@RequestBody PublishRequest request) {
        return service.publish(domainId,revision,request.expectedRevision());
    }
    @GetMapping @BiPermission("bi:ai:use")
    public List<Map<String,Object>> visible() { return service.visible(); }
}
