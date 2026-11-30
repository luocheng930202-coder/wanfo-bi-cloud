package com.wanfo.bi.mapper;

import com.wanfo.bi.ai.AiProviderConfig;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.*;

public interface AiProviderMapper {
    @Select("SELECT id,name,protocol,endpoint,model,enabled,timeout_seconds AS timeoutSeconds,max_output_tokens AS maxOutputTokens,version,CASE WHEN api_key_cipher IS NULL THEN 0 ELSE 1 END AS keyConfigured FROM bi_ai_provider ORDER BY id")
    List<Map<String,Object>> list();

    @Select("SELECT id,name,protocol,endpoint,model,enabled,timeout_seconds AS timeoutSeconds,max_output_tokens AS maxOutputTokens,version,api_key_cipher AS keyCipher FROM bi_ai_provider WHERE id=#{id}")
    Map<String,Object> find(long id);

    @Insert("INSERT INTO bi_ai_provider(name,protocol,endpoint,model,enabled,timeout_seconds,max_output_tokens,api_key_cipher,version) VALUES(#{c.name},#{c.protocol},#{c.endpoint},#{c.model},#{c.enabled},#{c.timeoutSeconds},#{c.maxOutputTokens},#{key},1)")
    int insert(@Param("c") AiProviderConfig config, @Param("key") String encryptedKey);

    @Update("UPDATE bi_ai_provider SET name=#{c.name},protocol=#{c.protocol},endpoint=#{c.endpoint},model=#{c.model},enabled=#{c.enabled},timeout_seconds=#{c.timeoutSeconds},max_output_tokens=#{c.maxOutputTokens},api_key_cipher=#{key},version=version+1,update_time=CURRENT_TIMESTAMP WHERE id=#{c.id} AND version=#{c.version}")
    int update(@Param("c") AiProviderConfig config, @Param("key") String encryptedKey);
}
