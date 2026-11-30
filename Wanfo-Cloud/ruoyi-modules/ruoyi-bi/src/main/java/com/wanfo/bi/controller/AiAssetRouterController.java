package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiAssetRouter;
import com.wanfo.bi.security.BiPermission;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController @RequestMapping("/bi/ai/route")
public class AiAssetRouterController {
 private final AiAssetRouter router;
 public AiAssetRouterController(AiAssetRouter router){this.router=router;}
 @PostMapping @BiPermission("bi:ai:use")
 public Map<String,Object> resolve(@RequestBody AiAssetRouter.Question question){return router.resolve(question);}
}
