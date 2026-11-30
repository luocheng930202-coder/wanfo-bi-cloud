package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiPersonalContext;import com.wanfo.bi.security.BiPermission;import org.springframework.web.bind.annotation.*;import java.util.*;
@RestController @RequestMapping("/bi/ai/personal-context")
public class AiPersonalContextController {
 private final AiPersonalContext service;public AiPersonalContextController(AiPersonalContext service){this.service=service;}
 @GetMapping @BiPermission("bi:ai:use") public List<Map<String,Object>> list(){return service.list();}
 @PostMapping @BiPermission("bi:ai:use") public Map<String,Object> create(@RequestBody AiPersonalContext.Save command){return service.save(null,command);}
 @PutMapping("/{id}") @BiPermission("bi:ai:use") public Map<String,Object> update(@PathVariable String id,@RequestBody AiPersonalContext.Save command){return service.save(id,command);}
 @DeleteMapping("/{id}") @BiPermission("bi:ai:use") public Map<String,Object> delete(@PathVariable String id,@RequestParam int version){return service.delete(id,version);}
}
