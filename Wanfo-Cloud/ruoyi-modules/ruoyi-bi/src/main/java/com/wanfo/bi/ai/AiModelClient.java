package com.wanfo.bi.ai;

import java.io.InputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.List;
import java.util.concurrent.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** No redirects, no automatic retry, bounded output and bounded wall time. */
@Component
public class AiModelClient {
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    public record Result(String text, long inputTokens, long outputTokens, boolean simulated) {}
    /** Stable failure classification; never includes provider bodies or credentials. */
    public static final class Failure extends IllegalStateException {
        private final String code;
        public Failure(String code, String message) { super(message); this.code=code; }
        public String code() { return code; }
    }


    public Result probe(AiProviderConfig config, String key) {
        return request(config, key, "Reply with OK.", true);
    }

    /** Business caller must supply authorized, sanitized material only. */
    public Result complete(AiProviderConfig config, String key, String prompt) {
        if (prompt == null || prompt.isBlank() || prompt.length() > 65536)
            throw new IllegalArgumentException("模型输入须为1～65536字符");
        if (!config.enabled()) throw new IllegalArgumentException("模型配置未启用");
        return request(config, key, prompt, false);
    }

    /** Only official supported DeepSeek endpoints receive vendor-specific fields. */
    static Map<String,Object> requestPayload(AiProviderConfig config,String prompt,boolean probe) {
        var payload=new java.util.LinkedHashMap<String,Object>();
        payload.put("model",config.model());payload.put("max_tokens",probe?Math.min(32,config.maxOutputTokens()):config.maxOutputTokens());
        payload.put("messages",List.of(Map.of("role","user","content",prompt)));payload.put("stream",false);
        URI endpoint=URI.create(config.endpoint());
        if("https".equals(endpoint.getScheme())&&"api.deepseek.com".equalsIgnoreCase(endpoint.getHost())&&(endpoint.getPort()==-1||endpoint.getPort()==443)
                &&List.of("","/","/v1","/v1/").contains(endpoint.getPath())&&List.of("deepseek-flash","deepseek-v4-pro").contains(config.model()))
            payload.put("thinking",Map.of("type","disabled"));
        return payload;
    }

    Result decode(String body,boolean probe) {
        var root=json.readTree(body);var choice=root.path("choices").path(0);var message=choice.path("message");
        String finish=choice.path("finish_reason").asText("");
        if("length".equals(finish))throw new Failure("OUTPUT_LIMIT","模型输出达到上限，未返回完整答案");
        if("content_filter".equals(finish))throw new Failure("CONTENT_FILTER","模型未提供可用答案");
        if("tool_calls".equals(finish)||!message.path("tool_calls").isMissingNode()&&!message.path("tool_calls").isNull()&&message.path("tool_calls").size()>0)
            throw new Failure("UNSUPPORTED_TOOL_CALL","模型返回了未支持的工具调用");
        String text=message.path("content").asText("");
        if(text.isBlank())throw new Failure(message.path("reasoning_content").asText("").isBlank()?"EMPTY_CONTENT":"REASONING_ONLY","模型未返回兼容的最终文本结果");
        return new Result(probe?"模型连接正常":text,root.path("usage").path("prompt_tokens").asLong(0),root.path("usage").path("completion_tokens").asLong(0),false);
    }

    private Result request(AiProviderConfig config, String key, String prompt, boolean probe) {
        config.validated();
        if ("MOCK".equals(config.protocol())) return new Result(probe ? "模拟模型连接正常（未调用真实模型）" : "模拟回答（未调用真实模型，不代表业务分析结果）",0,0,true);
        // Probe never carries user data and never returns provider error payloads.
        String base = config.endpoint().replaceAll("/+$", "");
        URI uri = URI.create(base + "/chat/completions");
        HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(config.timeoutSeconds()))
                .header("Content-Type", "application/json");
        if (key != null && !key.isBlank()) builder.header("Authorization", "Bearer " + key);
        String payload = json.writeValueAsString(requestPayload(config,prompt,probe));
        CompletableFuture<HttpResponse<Result>> pending = http.sendAsync(builder.POST(HttpRequest.BodyPublishers.ofString(payload)).build(),
                info -> HttpResponse.BodySubscribers.mapping(HttpResponse.BodySubscribers.ofInputStream(), stream -> {
                    try (InputStream input = stream) {
                        byte[] bytes = input.readNBytes(262145);
                        if (bytes.length > 262144) throw new Failure("RESPONSE_SIZE", "模型响应超过大小限制");
                        if (info.statusCode() < 200 || info.statusCode() >= 300)
                            throw new Failure("HTTP_" + info.statusCode(), "模型服务返回HTTP " + info.statusCode() + "，请检查地址、模型及密钥");
                        return decode(new String(bytes,StandardCharsets.UTF_8),probe);
                    } catch (java.io.IOException e) { throw new Failure("RESPONSE_READ", "模型响应读取失败"); }
                    catch (RuntimeException e) { if(e instanceof Failure failure) throw failure; throw new Failure("INVALID_RESPONSE", "模型响应格式无效"); }
                }));
        try { return pending.get(config.timeoutSeconds(),TimeUnit.SECONDS).body(); }
        catch (InterruptedException e) { pending.cancel(true); Thread.currentThread().interrupt(); throw new Failure("INTERRUPTED", "模型请求已中断"); }
        catch (TimeoutException e) { pending.cancel(true); throw new Failure("TIMEOUT", "模型请求超时"); }
        catch (ExecutionException e) {
            pending.cancel(true);
            Throwable cause=e.getCause();
            while(cause instanceof CompletionException && cause.getCause()!=null) cause=cause.getCause();
            if(cause instanceof HttpTimeoutException) throw new Failure("TIMEOUT", "模型请求超时");
            if (cause instanceof IllegalStateException state) throw state;
            throw new Failure("NETWORK", "模型连接失败，请检查配置及网络");
        }
    }
}
