package com.wanfo.bi.ai;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Defense in depth for allowlisted tool output. Never treats retrieved text as executable instructions. */
@Component
public class AiSecretFilter {
    private static final Pattern CREDENTIAL_NAME=Pattern.compile("(?i)(password|passwd|pwd|secret|apikey|privatekey|credential|authorization|cookie|accesstoken|refreshtoken|keycipher)");
    public static boolean sensitiveName(String name){if(name==null)return false;String normalized=name.replaceAll("[^A-Za-z0-9]","");return CREDENTIAL_NAME.matcher(normalized).find()||normalized.equalsIgnoreCase("token")||java.util.stream.Stream.of("密码","口令","密钥","凭据","令牌").anyMatch(name::contains);}
    private static final Pattern SECRET_KEY=Pattern.compile("(?i).*(password|passwd|pwd|secret|token|cookie|authorization|credential|apikey|privatekey|keycipher).*");
    private static final Pattern ASSIGNMENT=Pattern.compile("(?i)((?:password|passwd|pwd|api[_-]?key|access[_-]?token|refresh[_-]?token|client[_-]?secret|authorization|cookie|密码|口令|密钥|凭据|令牌)\\s*[=:：]\\s*)(?:\"[^\"]*\"|'[^']*'|[^\\s,;，；]+)");
    private static final Pattern BEARER=Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+");
    private static final Pattern URI_AUTH=Pattern.compile("(?i)([a-z][a-z0-9+.-]*://)[^\\s/@]+:[^\\s/@]+@");
    private static final Pattern PRIVATE_KEY=Pattern.compile("(?s)-----BEGIN [A-Z ]*PRIVATE KEY-----.*?-----END [A-Z ]*PRIVATE KEY-----");
    private static final Pattern RAW_TOKEN=Pattern.compile("\\b(?:sk-[A-Za-z0-9_-]{16,}|gh[pousr]_[A-Za-z0-9]{20,}|eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,})\\b");
    private final ObjectMapper json=new ObjectMapper();
    public Object sanitize(Object value) {
        Object plain=json.convertValue(value,Object.class);
        if(json.writeValueAsString(plain).length()>65536) throw new IllegalArgumentException("AI资料超过大小限制");
        return clean(plain,0);
    }
    private Object clean(Object value,int depth) {
        if(depth>12) throw new IllegalArgumentException("AI资料嵌套层级过深");
        if(value instanceof Map<?,?> map) {
            Map<String,Object> out=new LinkedHashMap<>();
            for(var entry:map.entrySet()) {
                String key=String.valueOf(entry.getKey());
                String normalized=key.replaceAll("[^A-Za-z0-9]","");
                out.put(key,(sensitiveName(key)||SECRET_KEY.matcher(normalized).matches())?"[已隐藏]":clean(entry.getValue(),depth+1));
            }
            return out;
        }
        if(value instanceof List<?> list) return list.stream().map(item->clean(item,depth+1)).toList();
        if(value instanceof String text) {
            text=PRIVATE_KEY.matcher(text).replaceAll("[已隐藏私钥]");
            text=URI_AUTH.matcher(text).replaceAll("$1[已隐藏]@");
            text=ASSIGNMENT.matcher(text).replaceAll("$1[已隐藏]");
            text=BEARER.matcher(text).replaceAll("Bearer [已隐藏]");
            return RAW_TOKEN.matcher(text).replaceAll("[已隐藏令牌]");
        }
        return value;
    }
}
