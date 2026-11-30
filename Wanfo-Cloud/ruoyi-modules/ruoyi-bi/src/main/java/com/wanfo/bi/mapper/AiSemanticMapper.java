package com.wanfo.bi.mapper;

import java.util.*;
import org.apache.ibatis.annotations.*;

public interface AiSemanticMapper {
    @Select("SELECT d.id,d.code,d.last_revision AS lastRevision,d.published_revision AS publishedRevision,r.definition_json AS definitionJson,r.status FROM bi_ai_semantic_domain d JOIN bi_ai_semantic_revision r ON r.domain_id=d.id AND r.revision=d.last_revision ORDER BY d.id DESC LIMIT 200")
    List<Map<String,Object>> latest();
    @Select("SELECT revision,status,created_by AS createdBy,published_by AS publishedBy,create_time AS createTime,publish_time AS publishTime,definition_json AS definitionJson FROM bi_ai_semantic_revision WHERE domain_id=#{domain} ORDER BY revision DESC LIMIT 100")
    List<Map<String,Object>> history(long domain);
    @Select("SELECT id,code,last_revision AS lastRevision,published_revision AS publishedRevision FROM bi_ai_semantic_domain WHERE id=#{id} FOR UPDATE")
    Map<String,Object> lock(long id);
    @Insert("INSERT INTO bi_ai_semantic_domain(code) VALUES(#{code})")
    @Options(useGeneratedKeys=true,keyProperty="id")
    int create(Map<String,Object> row);
    @Update("UPDATE bi_ai_semantic_domain SET last_revision=last_revision+1 WHERE id=#{id} AND last_revision=#{expected}")
    int advance(@Param("id") long id,@Param("expected") int expected);
    @Insert("INSERT INTO bi_ai_semantic_revision(domain_id,revision,definition_json,created_by) VALUES(#{domain},#{revision},#{json},#{actor})")
    int insert(@Param("domain") long domain,@Param("revision") int revision,@Param("json") String json,@Param("actor") long actor);
    @Select("SELECT definition_json AS definitionJson,status FROM bi_ai_semantic_revision WHERE domain_id=#{domain} AND revision=#{revision}")
    Map<String,Object> revision(@Param("domain") long domain,@Param("revision") int revision);
    @Update("UPDATE bi_ai_semantic_revision SET status='PUBLISHED',published_by=#{actor},publish_time=CURRENT_TIMESTAMP WHERE domain_id=#{domain} AND revision=#{revision} AND status='DRAFT'")
    int approve(@Param("domain") long domain,@Param("revision") int revision,@Param("actor") long actor);
    @Update("UPDATE bi_ai_semantic_domain SET published_revision=#{revision} WHERE id=#{domain}")
    int activate(@Param("domain") long domain,@Param("revision") int revision);
    @Select("SELECT d.id,d.code,d.published_revision AS revision,r.definition_json AS definitionJson FROM bi_ai_semantic_domain d JOIN bi_ai_semantic_revision r ON r.domain_id=d.id AND r.revision=d.published_revision WHERE r.status='PUBLISHED' ORDER BY d.id")
    List<Map<String,Object>> published();
}
