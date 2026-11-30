package com.wanfo.bi.controller;

import com.wanfo.bi.ai.AiReadTools;
import com.wanfo.bi.security.BiPermission;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/bi/ai/tools")
public class AiToolController {
    private final AiReadTools tools;
    public AiToolController(AiReadTools tools) { this.tools=tools; }
    @PostMapping("/execute") @BiPermission("bi:ai:use")
    public Map<String,Object> execute(@RequestBody AiReadTools.Request request) { return tools.execute(request); }
}
