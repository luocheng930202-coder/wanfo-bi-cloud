package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiDocumentPreview;import com.wanfo.bi.security.BiPermission;import org.springframework.web.bind.annotation.*;import org.springframework.web.multipart.MultipartFile;import java.util.Map;
@RestController @RequestMapping("/bi/ai/shared-knowledge")
public class AiDocumentPreviewController {
 private final AiDocumentPreview service;public AiDocumentPreviewController(AiDocumentPreview service){this.service=service;}
 @PostMapping(value="/import-preview",consumes="multipart/form-data") @BiPermission("bi:ai:manage")
 public Map<String,Object> preview(@RequestParam String assetType,@RequestParam long assetId,@RequestPart("file") MultipartFile file){return service.preview(assetType,assetId,file);}
 @PostMapping(value="/import-chunks-preview",consumes="multipart/form-data") @BiPermission("bi:ai:manage")
 public Map<String,Object> chunks(@RequestParam String assetType,@RequestParam long assetId,@RequestPart("file") MultipartFile file){return service.previewChunks(assetType,assetId,file);}
}
