package com.wanfo.bi.controller;

import com.wanfo.bi.ai.*;
import com.wanfo.bi.security.BiPermission;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/bi/ai/providers")
public class AiProviderController {
    private final AiProviderService service;
    public AiProviderController(AiProviderService service) { this.service=service; }
    public record SaveRequest(AiProviderConfig config,String apiKey,boolean clearKey) {}
    @GetMapping @BiPermission("bi:resource:admin")
    public List<Map<String,Object>> list() { return service.list(); }
    @PostMapping @BiPermission("bi:resource:admin")
    public Map<String,Object> save(@RequestBody SaveRequest request) {
        if(request.config()==null) throw new IllegalArgumentException("缺少模型配置");
        return service.save(request.config(),request.apiKey(),request.clearKey());
    }
    @PostMapping("/{id}/probe") @BiPermission("bi:resource:admin")
    public AiModelClient.Result probe(@PathVariable long id) { return service.probe(id); }
}
