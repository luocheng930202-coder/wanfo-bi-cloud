package com.wanfo.bi.ai;

import java.net.URI;

/** Public configuration deliberately has no readable credential property. */
public record AiProviderConfig(Long id, String name, String protocol, String endpoint, String model,
                               boolean enabled, int timeoutSeconds, int maxOutputTokens, int version) {
    public AiProviderConfig validated() {
        if (name == null || name.isBlank() || name.length() > 100) throw new IllegalArgumentException("请输入100字以内的配置名称");
        if (!"OPENAI_COMPATIBLE".equals(protocol) && !"MOCK".equals(protocol)) throw new IllegalArgumentException("不支持的模型协议");
        if (model == null || model.isBlank() || model.length() > 200) throw new IllegalArgumentException("请输入模型名称");
        if (timeoutSeconds < 1 || timeoutSeconds > 90 || maxOutputTokens < 1 || maxOutputTokens > 32768)
            throw new IllegalArgumentException("超时应为1～90秒，单次输出上限应为1～32768 token");
        if (!"MOCK".equals(protocol)) {
            if (endpoint == null || endpoint.length() > 2048) throw new IllegalArgumentException("模型地址无效或过长");
            URI uri;
            try { uri = URI.create(endpoint); } catch (Exception e) { throw new IllegalArgumentException("模型地址无效"); }
            if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                    || !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())))
                throw new IllegalArgumentException("模型地址须为HTTP(S)，不能包含凭据、查询参数或片段");
        }
        return this;
    }
}
