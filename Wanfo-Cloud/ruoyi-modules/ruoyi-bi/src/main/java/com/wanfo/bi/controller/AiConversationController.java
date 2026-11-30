package com.wanfo.bi.controller;
import com.wanfo.bi.ai.AiConversationService;import com.wanfo.bi.security.BiPermission;import org.springframework.web.bind.annotation.*;import java.util.*;
@RestController @RequestMapping("/bi/ai/conversations")
public class AiConversationController {
 private final AiConversationService service;public AiConversationController(AiConversationService service){this.service=service;}
 @GetMapping("/capabilities") @BiPermission("bi:ai:use") public Map<String,Object> capabilities(){return Map.of("events",true,"tokenStreaming",false,"replay",false,"requestRecovery",true,"durableAdmission",true,"progressReplay",true,"durableCancellation",true);}
 @GetMapping @BiPermission("bi:ai:use") public List<Map<String,Object>> list(){return service.list();}
 @PostMapping @BiPermission("bi:ai:use") public Map<String,Object> create(){return service.create();}
 @GetMapping("/{id}") @BiPermission("bi:ai:use") public Map<String,Object> get(@PathVariable String id){return service.get(id);}
 @GetMapping("/{id}/requests/{requestId}") @BiPermission("bi:ai:use") public Map<String,Object> requestStatus(@PathVariable String id,@PathVariable String requestId){return service.deliveryStatus(id,requestId);}
 @GetMapping("/{id}/requests/{requestId}/events") @BiPermission("bi:ai:use") public Map<String,Object> requestEvents(@PathVariable String id,@PathVariable String requestId,@RequestParam(defaultValue="0") int after){return service.deliveryEvents(id,requestId,after);}
 @PostMapping("/{id}/requests/{requestId}/cancel") @BiPermission("bi:ai:use") public Map<String,Object> cancelRequest(@PathVariable String id,@PathVariable String requestId){return service.cancelDelivery(id,requestId);}
 @DeleteMapping("/{id}") @BiPermission("bi:ai:use") public Map<String,Object> delete(@PathVariable String id){return service.delete(id);}
 @PostMapping("/{id}/messages") @BiPermission("bi:ai:use") public Map<String,Object> send(@PathVariable String id,@RequestBody AiConversationService.Send command){return service.send(id,command);}
 @PostMapping(value="/{id}/events",produces="text/event-stream") @BiPermission("bi:ai:use")
 public void events(@PathVariable String id,@RequestBody AiConversationService.Send command,jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
  response.setCharacterEncoding("UTF-8");response.setContentType("text/event-stream");response.setHeader("Cache-Control","no-store");response.setHeader("X-Accel-Buffering","no");
  var writer=response.getWriter();var disconnected=new java.util.concurrent.atomic.AtomicBoolean();var sequence=new java.util.concurrent.atomic.AtomicLong();var json=new tools.jackson.databind.ObjectMapper();
  java.util.function.BiConsumer<String,Object> emit=(type,data)->{if(disconnected.get())return;try{long n=sequence.incrementAndGet();writer.write("id: "+n+"\nevent: "+type+"\ndata: "+json.writeValueAsString(Map.of("sequence",n,"type",type,"data",data))+"\n\n");writer.flush();if(writer.checkError())throw new java.io.IOException("client disconnected");response.flushBuffer();}catch(java.io.IOException e){disconnected.set(true);}};
  try {var result=service.sendWithEvents(id,command,phase->emit.accept("phase",Map.of("phase",phase)));emit.accept("completed",result);}
  catch(RuntimeException error){int code=error instanceof com.wanfo.bi.security.BiAccessException denied?denied.getCode():error instanceof IllegalArgumentException?400:500;try{emit.accept("failed",Map.of("code",code,"message","请求未完成，请检查权限或刷新会话后重试。"));}catch(java.io.UncheckedIOException ignored){}}
 }
}
