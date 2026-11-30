package com.wanfo.bi.ai;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipFile;
import tools.jackson.databind.ObjectMapper;

/** Heap/CPU deadline isolation for text-only PDF extraction, not an OS sandbox or OCR service. */
@Service
public class AiPdfPreview implements AutoCloseable {
 private final ExecutorService io=new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4),r->{var t=new Thread(r,"ai-pdf-io");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
 private final Set<Process> children=ConcurrentHashMap.newKeySet();
 private AiLocalKnowledge local;
 @org.springframework.beans.factory.annotation.Autowired public void configureLocalKnowledge(AiLocalKnowledge value){local=value;}
 private final ObjectMapper json=new ObjectMapper();
 private List<String> command(){
  String executable=Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java").toString();
  String cp=System.getProperty("java.class.path");boolean boot=false;
  if(!cp.contains(java.io.File.pathSeparator)&&cp.endsWith(".jar"))try(var archive=new ZipFile(cp)){boot=archive.getEntry("org/springframework/boot/loader/launch/PropertiesLauncher.class")!=null;}catch(java.io.IOException ignored){}
  var args=new ArrayList<>(List.of(executable,"-Xmx128m","-XX:MaxMetaspaceSize=96m","-XX:MaxDirectMemorySize=16m","-Dfile.encoding=UTF-8"));
  if(boot)args.add("-Dloader.main="+AiPdfWorker.class.getName());
  args.addAll(List.of("-cp",cp,boot?"org.springframework.boot.loader.launch.PropertiesLauncher":AiPdfWorker.class.getName()));return args;
 }
 @SuppressWarnings("unchecked")
 Map<String,Object> preview(byte[] input,AiSecretFilter secrets){
  if(input==null||input.length<5||input.length>2*1024*1024)throw new IllegalArgumentException("请选择2MB以内的PDF");
  Process process=null;Future<?> writer=null;Future<byte[]> output=null;Path arguments=null;
  try{
   // Java argument files avoid Windows command-length limits for IDE/test classpaths.
   var command=command();arguments=java.nio.file.Files.createTempFile("ai-pdf-", ".args");
   var encoded=new ArrayList<String>();for(String value:command.subList(1,command.size()))encoded.add("\""+value.replace("\\","\\\\").replace("\"","\\\"")+"\"");
   java.nio.file.Files.writeString(arguments,String.join(System.lineSeparator(),encoded),StandardCharsets.UTF_8);
   var builder=new ProcessBuilder(command.get(0),"@"+arguments).redirectError(ProcessBuilder.Redirect.DISCARD);String systemRoot=System.getenv("SystemRoot");builder.environment().clear();if(systemRoot!=null)builder.environment().put("SystemRoot",systemRoot);
   process=builder.start();children.add(process);Process child=process;
   writer=io.submit(()->{try(var stream=child.getOutputStream()){stream.write(input);}catch(java.io.IOException failed){throw new java.io.UncheckedIOException(failed);}});
   output=io.submit(()->{try(var stream=child.getInputStream()){byte[] bytes=stream.readNBytes(1024*1024+1);if(bytes.length>1024*1024)throw new java.io.IOException("output limit");return bytes;}});
   if(!process.waitFor(15,TimeUnit.SECONDS))throw new IllegalArgumentException("PDF提取超时，请拆分后重试");
   writer.get(1,TimeUnit.SECONDS);if(process.exitValue()!=0)throw new IllegalArgumentException("PDF无法提取，请使用50页、100000字符以内的非加密普通PDF；活动内容和附件不支持");
   var pages=json.readValue(new String(output.get(1,TimeUnit.SECONDS),StandardCharsets.UTF_8),List.class);
   if(pages.isEmpty()||pages.size()>50)throw new IllegalArgumentException("PDF页数无效");
   boolean ocr=pages.stream().anyMatch(value->value instanceof String text&&text.strip().length()<20);
   if(ocr){if(local==null)throw new IllegalArgumentException("PDF缺少可提取文字，本机OCR组件未就绪");pages=local.ocrPdf(input,(List<String>)pages);}
   var normalized=new ArrayList<String>();int characters=0;for(Object value:pages){if(!(value instanceof String text))throw new IllegalArgumentException("PDF内容无效");String safe=(String)secrets.sanitize(text);characters+=safe.length();if(characters>100000)throw new IllegalArgumentException("PDF提取文字超过100000字符");normalized.add(safe);}
   if(normalized.stream().allMatch(String::isBlank))throw new IllegalArgumentException("PDF没有可提取文字，扫描件需OCR，本次未保存");
   String fingerprint=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(json.writeValueAsString(normalized).getBytes(StandardCharsets.UTF_8)));
   var chunks=new ArrayList<Map<String,Object>>();for(int page=0;page<normalized.size();page++){String text=normalized.get(page);if(text.isBlank())continue;for(var raw:(List<Map<String,Object>>)AiDocumentChunks.preview(text).get("chunks")){var chunk=new LinkedHashMap<>(raw);chunk.put("index",chunks.size()+1);chunk.put("page",page+1);chunk.put("reference",fingerprint+":page:"+(page+1)+":"+raw.get("start")+":"+raw.get("end"));chunks.add(Collections.unmodifiableMap(chunk));if(chunks.size()>200)throw new IllegalArgumentException("PDF分块超过200，请拆分文件");}}
   return Map.of("fingerprint",fingerprint,"characters",characters,"pages",normalized.size(),"chunks",List.copyOf(chunks),"offsetUnit","UTF-16","ocrApplied",ocr,"locationNotice","PDF页码为文件物理页序号（从1开始）；区间是该页提取并过滤后的文字，不是版面坐标。缺少文字的页面自动本机OCR，识别结果需人工核对；不保证阅读顺序、表格结构或版面坐标。");
  }catch(IllegalArgumentException invalid){throw invalid;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IllegalStateException("PDF提取已中断");}catch(Exception failure){throw new IllegalArgumentException("PDF提取未完成，请检查文件或拆分后重试；本次未保存");}
  finally{if(process!=null){process.destroyForcibly();children.remove(process);}if(writer!=null)writer.cancel(true);if(output!=null)output.cancel(true);if(arguments!=null)try{java.nio.file.Files.deleteIfExists(arguments);}catch(java.io.IOException ignored){}}
 }
 @Override @jakarta.annotation.PreDestroy public void close(){children.forEach(Process::destroyForcibly);io.shutdownNow();}
}
