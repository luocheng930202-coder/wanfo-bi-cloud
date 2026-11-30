package com.wanfo.bi.mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
/** Mandatory privacy cleanup remains even after the orchestration extension is removed. */
public interface AiWorkflowRetentionMapper {
 @Update("UPDATE bi_ai_analysis_workflow SET payload_cipher='',state='ERASED',update_time=UTC_TIMESTAMP() WHERE actor_source=#{source} AND actor_id=#{actor} AND conversation_id=#{session}")
 int erase(@Param("source") String source,@Param("actor") long actor,@Param("session") String session);
}
