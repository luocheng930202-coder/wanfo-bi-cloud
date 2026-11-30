package com.wanfo.bi.controller;
import com.wanfo.bi.service.DashboardMediaAssetService;
import com.wanfo.bi.security.BiPermission;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
@RestController @RequestMapping("/bi/dashboard-media")
public class DashboardMediaAssetController {
 private final DashboardMediaAssetService service;
 public DashboardMediaAssetController(DashboardMediaAssetService service){this.service=service;}
 @BiPermission(anyOf={"bi:dashboard:add","bi:dashboard:edit","bi:dashboard:consume"}) @GetMapping public java.util.List<Map<String,Object>> list(@RequestParam String kind,jakarta.servlet.http.HttpServletResponse response){response.setHeader("Cache-Control","no-store");return service.list(kind);}
 @BiPermission(anyOf={"bi:dashboard:add","bi:dashboard:edit","bi:dashboard:consume"}) @GetMapping("/{id}/access") public Map<String,Object> access(@PathVariable String id,@RequestParam(required=false) Long dashboardId,@RequestParam(defaultValue="false") boolean draft,jakarta.servlet.http.HttpServletResponse response){response.setHeader("Cache-Control","no-store");return service.access(id,dashboardId,draft);}
 @BiPermission(anyOf={"bi:dashboard:add","bi:dashboard:edit"}) @PostMapping public Map<String,Object> upload(@RequestParam String kind,@RequestParam MultipartFile file){return service.upload(kind,file);}
 @BiPermission(anyOf={"bi:dashboard:add","bi:dashboard:edit","bi:dashboard:consume"}) @GetMapping("/{id}/content") public ResponseEntity<byte[]> content(@PathVariable String id,@RequestParam(required=false) Long dashboardId,@RequestParam(defaultValue="false") boolean draft){var result=service.content(id,dashboardId,draft);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff").header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.inline().filename(result.name(),StandardCharsets.UTF_8).build().toString()).contentType(MediaType.parseMediaType(result.mime())).body(result.bytes());}
}
