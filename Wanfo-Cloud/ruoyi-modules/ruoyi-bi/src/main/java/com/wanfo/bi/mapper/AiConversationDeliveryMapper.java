package com.wanfo.bi.mapper;
import org.apache.ibatis.annotations.*;
import java.util.Map;
public interface AiConversationDeliveryMapper {
 @Insert("INSERT IGNORE INTO bi_ai_conversation_delivery(id,actor_source,actor_id,conversation_id,fingerprint_cipher,status,phase,create_time,update_time) VALUES(#{id},#{source},#{actor},#{session},#{fingerprint},'RUNNING','accepted',UTC_TIMESTAMP(),UTC_TIMESTAMP())")
 int claim(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session,@Param("fingerprint") String fingerprint);
 @Select("SELECT id,conversation_id AS conversationId,fingerprint_cipher AS fingerprint,status,phase,event_seq AS eventSeq,cancel_requested AS cancelRequested,update_time AS updateTime FROM bi_ai_conversation_delivery WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session}")
 Map<String,Object> get(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session);
 @Update("UPDATE bi_ai_conversation_delivery SET phase=#{phase},update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} AND status='RUNNING' AND cancel_requested=FALSE")
 int phase(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session,@Param("phase") String phase);
 @Update("UPDATE bi_ai_conversation_delivery SET status=#{status},phase=#{phase},update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} AND status='RUNNING' AND (#{status} IN ('FAILED','CANCELLED') OR cancel_requested=FALSE)")
 int finish(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session,@Param("status") String status,@Param("phase") String phase);
 @Update("UPDATE bi_ai_conversation_delivery SET status='INTERRUPTED',phase='uncertain',update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} AND status='RUNNING' AND TIMESTAMPDIFF(SECOND,create_time,UTC_TIMESTAMP())>300")
 int expire(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session);

 @Select("SELECT id FROM bi_ai_conversation_delivery WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} FOR UPDATE")
 String lock(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session);
 @Update("UPDATE bi_ai_conversation_delivery SET cancel_requested=TRUE,update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session} AND status='RUNNING' AND cancel_requested=FALSE")
 int cancel(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session);
 @Update("UPDATE bi_ai_conversation_delivery SET event_seq=event_seq+1 WHERE id=#{id} AND event_seq=#{expected} AND event_seq<64")
 int advanceEvent(@Param("id") String id,@Param("expected") int expected);
 @Insert("INSERT INTO bi_ai_delivery_event(request_id,event_seq,status,phase,cancel_requested,create_time) SELECT id,event_seq,status,phase,cancel_requested,UTC_TIMESTAMP() FROM bi_ai_conversation_delivery WHERE id=#{id}")
 int appendEvent(@Param("id") String id);
 @Select("SELECT e.event_seq AS sequence,e.status,e.phase,e.cancel_requested AS cancelRequested FROM bi_ai_delivery_event e JOIN bi_ai_conversation_delivery d ON d.id=e.request_id WHERE d.id=#{id} AND d.actor_source=#{source} AND d.actor_id=#{actor} AND d.conversation_id=#{session} AND e.event_seq>#{after} ORDER BY e.event_seq LIMIT 64")
 java.util.List<Map<String,Object>> events(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("session") String session,@Param("after") int after);
 @Select("SELECT status,cancel_requested AS cancelRequested FROM bi_ai_conversation_delivery WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor}")
 Map<String,Object> ownedState(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
}
