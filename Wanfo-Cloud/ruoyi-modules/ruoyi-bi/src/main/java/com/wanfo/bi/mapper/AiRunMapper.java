package com.wanfo.bi.mapper;
import org.apache.ibatis.annotations.*;
import java.util.*;
public interface AiRunMapper {
 @Insert("INSERT INTO bi_ai_run(id,actor_source,actor_id,provider_id,provider_version,status,create_time) VALUES(#{id},#{source},#{actor},#{provider},#{version},'RUNNING',UTC_TIMESTAMP())")
 int create(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("provider") long provider,@Param("version") int version);
 @Update("UPDATE bi_ai_run SET status=#{status},usage_confirmed=(#{status}='SUCCEEDED'),simulated=#{simulated},input_tokens=#{input},output_tokens=#{output},duration_ms=#{duration},finish_time=UTC_TIMESTAMP() WHERE id=#{id} AND status='RUNNING' AND (#{status}!='SUCCEEDED' OR cancel_requested=FALSE)")
 int finish(@Param("id") String id,@Param("status") String status,@Param("simulated") boolean simulated,@Param("input") long input,@Param("output") long output,@Param("duration") long duration);
 @Update("UPDATE bi_ai_run SET cancel_requested=TRUE WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND status='RUNNING' AND cancel_requested=FALSE")
 int requestCancel(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
 @Select("SELECT COUNT(*) FROM bi_ai_run WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND status='RUNNING' AND cancel_requested=TRUE")
 int cancellationRequested(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
 @Update("UPDATE bi_ai_run SET phase=#{phase} WHERE id=#{id} AND status='RUNNING' AND cancel_requested=FALSE")
 int phase(@Param("id") String id,@Param("phase") String phase);
 @Update("UPDATE bi_ai_run SET status='EXPIRED',usage_confirmed=FALSE,finish_time=UTC_TIMESTAMP(),duration_ms=TIMESTAMPDIFF(MICROSECOND,create_time,UTC_TIMESTAMP()) DIV 1000 WHERE actor_source=#{source} AND actor_id=#{actor} AND status='RUNNING' AND create_time<DATE_SUB(UTC_TIMESTAMP(),INTERVAL 5 MINUTE) LIMIT 100")
 int expire(@Param("source") String source,@Param("actor") long actor);
 @Select("SELECT id,phase,cancel_requested AS cancelRequested,provider_id AS providerId,provider_version AS providerVersion,status,simulated,usage_confirmed AS usageConfirmed,input_tokens AS inputTokens,output_tokens AS outputTokens,duration_ms AS durationMs,DATE_FORMAT(create_time,'%Y-%m-%dT%H:%i:%sZ') AS createTime,DATE_FORMAT(finish_time,'%Y-%m-%dT%H:%i:%sZ') AS finishTime FROM bi_ai_run WHERE actor_source=#{source} AND actor_id=#{actor} ORDER BY create_time DESC,id DESC LIMIT 100")
 List<Map<String,Object>> list(@Param("source") String source,@Param("actor") long actor);
 @Update("UPDATE bi_ai_run SET status='CANCELLED',usage_confirmed=FALSE,finish_time=UTC_TIMESTAMP(),duration_ms=TIMESTAMPDIFF(MICROSECOND,create_time,UTC_TIMESTAMP()) DIV 1000 WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND status IN ('RUNNING','EXPIRED') AND cancel_requested=TRUE AND EXISTS(SELECT 1 FROM bi_ai_conversation_delivery d WHERE d.id=#{id} AND d.actor_source=#{source} AND d.actor_id=#{actor} AND d.status='CANCELLED' AND d.cancel_requested=TRUE)")
 int reconcileCancelled(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
}
