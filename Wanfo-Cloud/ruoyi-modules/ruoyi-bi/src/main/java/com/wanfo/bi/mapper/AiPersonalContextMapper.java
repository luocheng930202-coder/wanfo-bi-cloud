package com.wanfo.bi.mapper;
import org.apache.ibatis.annotations.*;import java.util.*;
public interface AiPersonalContextMapper {
 @Select("SELECT id,kind,version,payload_cipher AS payload FROM bi_ai_personal_context WHERE actor_source=#{source} AND actor_id=#{actor} AND deleted=FALSE ORDER BY update_time DESC,id DESC LIMIT 51")
 List<Map<String,Object>> list(@Param("source") String source,@Param("actor") long actor);
 @Select("SELECT id,kind,version,payload_cipher AS payload FROM bi_ai_personal_context WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND deleted=FALSE")
 Map<String,Object> get(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
 @Insert("INSERT INTO bi_ai_personal_context(id,actor_source,actor_id,kind,payload_cipher,create_time,update_time) VALUES(#{id},#{source},#{actor},#{kind},#{payload},UTC_TIMESTAMP(),UTC_TIMESTAMP())")
 int create(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("kind") String kind,@Param("payload") String payload);
 @Update("UPDATE bi_ai_personal_context SET payload_cipher=#{payload},version=version+1,update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND version=#{version} AND deleted=FALSE")
 int update(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("version") int version,@Param("payload") String payload);
 @Update("UPDATE bi_ai_personal_context SET deleted=TRUE,payload_cipher='',version=version+1,update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND version=#{version} AND deleted=FALSE")
 int delete(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("version") int version);
}
