package com.wanfo.bi.mapper;
import java.util.*;
import org.apache.ibatis.annotations.*;
public interface AiPendingPlanMapper {
 @Select("SELECT version FROM bi_ai_conversation WHERE id=#{session} AND actor_source=#{source} AND actor_id=#{actor} AND deleted=FALSE FOR UPDATE")
 Integer lockConversation(@Param("session") String session,@Param("source") String source,@Param("actor") long actor);
 @Select("SELECT COUNT(*) FROM bi_ai_pending_plan WHERE conversation_id=#{session} AND actor_source=#{source} AND actor_id=#{actor}")
 int count(@Param("session") String session,@Param("source") String source,@Param("actor") long actor);
 @Insert("INSERT IGNORE INTO bi_ai_pending_plan(id,actor_source,actor_id,conversation_id,conversation_version,state,payload_cipher,create_time,update_time) VALUES(#{id},#{source},#{actor},#{session},#{version},'WAITING',#{payload},UTC_TIMESTAMP(),UTC_TIMESTAMP())")
 int create(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session,@Param("version") int version,@Param("payload") String payload);
 @Select("SELECT id,state,conversation_version AS version,payload_cipher AS payload,(TIMESTAMPDIFF(SECOND,create_time,UTC_TIMESTAMP())>=86400) AS expired FROM bi_ai_pending_plan WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} FOR UPDATE")
 Map<String,Object> lock(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session);
 @Select("SELECT id,state,(TIMESTAMPDIFF(SECOND,create_time,UTC_TIMESTAMP())>=86400) AS expired,create_time AS created FROM bi_ai_pending_plan WHERE actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} ORDER BY create_time DESC,id DESC LIMIT 20")
 List<Map<String,Object>> list(@Param("source") String source,@Param("actor") long actor,@Param("session") String session);
 @Update("UPDATE bi_ai_pending_plan SET state=#{next},update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} AND state=#{expected}")
 int advance(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session,@Param("expected") String expected,@Param("next") String next);
 @Update("UPDATE bi_ai_pending_plan SET payload_cipher='',state='ERASED',update_time=UTC_TIMESTAMP() WHERE actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session}")
 int erase(@Param("source") String source,@Param("actor") long actor,@Param("session") String session);
}
