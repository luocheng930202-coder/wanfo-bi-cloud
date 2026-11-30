package com.wanfo.bi.ai;

import com.wanfo.bi.datasource.CredentialCipher;
import com.wanfo.bi.mapper.AiProviderMapper;
import com.wanfo.bi.security.*;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiProviderService {
    private final AiProviderMapper mapper;
    private final CredentialCipher cipher;
    private final CapabilityProvider capabilities;
    private final AiModelClient client;
    private final Semaphore probes = new Semaphore(2);
    public AiProviderService(AiProviderMapper mapper, CredentialCipher cipher, CapabilityProvider capabilities, AiModelClient client) {
        this.mapper=mapper; this.cipher=cipher; this.capabilities=capabilities; this.client=client;
    }
    public List<Map<String,Object>> list() { capabilities.require("bi:resource:admin"); return mapper.list(); }
    @Transactional
    public Map<String,Object> save(AiProviderConfig config, String apiKey, boolean clearKey) {
        capabilities.require("bi:resource:admin"); config.validated();
        if (clearKey && apiKey != null && !apiKey.isBlank()) throw new IllegalArgumentException("清除与更新密钥不能同时选择");
        if (apiKey != null && (apiKey.length()>8192 || apiKey.chars().anyMatch(c -> c < 33 || c > 126))) throw new IllegalArgumentException("密钥格式无效");
        Map<String,Object> old = config.id()==null ? null : mapper.find(config.id());
        if (config.id()!=null && old==null) throw new IllegalArgumentException("模型配置不存在");
        String encrypted=clearKey?null:apiKey!=null&&!apiKey.isBlank()?cipher.encrypt(apiKey):old==null?null:(String)old.get("keyCipher");
        int changed=config.id()==null?mapper.insert(config,encrypted):mapper.update(config,encrypted);
        if(changed!=1) throw new IllegalArgumentException("模型配置已变化，请刷新后重试");
        return Map.of("saved",true);
    }
    public AiModelClient.Result probe(long id) {
        capabilities.require("bi:resource:admin");
        Map<String,Object> row=mapper.find(id);
        if(row==null) throw new IllegalArgumentException("模型配置不存在");
        if(!probes.tryAcquire()) throw new IllegalStateException("模型连接测试繁忙，请稍后重试");
        try {
            AiProviderConfig config=new AiProviderConfig(id,(String)row.get("name"),(String)row.get("protocol"),
                    (String)row.get("endpoint"),(String)row.get("model"),true,
                    ((Number)row.get("timeoutSeconds")).intValue(),((Number)row.get("maxOutputTokens")).intValue(),((Number)row.get("version")).intValue());
            String key=(String)row.get("keyCipher");
            return client.probe(config,key==null?null:cipher.decrypt(key));
        } finally { probes.release(); }
    }
}
