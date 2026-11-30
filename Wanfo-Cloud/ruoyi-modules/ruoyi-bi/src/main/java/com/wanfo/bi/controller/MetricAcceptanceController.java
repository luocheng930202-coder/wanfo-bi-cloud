package com.wanfo.bi.controller;

import com.wanfo.bi.security.BiPermission;
import com.wanfo.bi.service.MetricAcceptanceService;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/bi/metric/{id}/acceptance")
public class MetricAcceptanceController {
    private final MetricAcceptanceService service;
    public MetricAcceptanceController(MetricAcceptanceService service){this.service=service;}
    @GetMapping @BiPermission("bi:metric:list")
    public Map<String,Object> overview(@PathVariable long id){return service.overview(id);}
    @PostMapping("/policy") @BiPermission("bi:metric:publish")
    public Map<String,Object> policy(@PathVariable long id,@RequestBody MetricAcceptanceService.Policy command){return service.configure(id,command);}
    @PostMapping("/cases") @BiPermission("bi:metric:edit")
    public Map<String,Object> save(@PathVariable long id,@RequestBody MetricAcceptanceService.SaveCase command){return service.save(id,command);}
    public record Run(int expectedVersion) { }
    @PostMapping("/cases/{caseId}/runs") @BiPermission("bi:metric:query")
    public Map<String,Object> run(@PathVariable long id,@PathVariable long caseId,@RequestBody Run command){if(command==null)throw new IllegalArgumentException("缺少验收用例版本");return service.run(id,caseId,command.expectedVersion());}
}
