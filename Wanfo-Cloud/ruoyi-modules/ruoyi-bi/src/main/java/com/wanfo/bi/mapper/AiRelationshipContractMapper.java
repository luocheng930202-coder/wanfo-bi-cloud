package com.wanfo.bi.mapper;
import org.apache.ibatis.annotations.*;import java.util.*;
public interface AiRelationshipContractMapper {
 @Select("SELECT id,left_dataset_id AS leftId,right_dataset_id AS rightId,version,payload_cipher AS payload FROM bi_ai_relationship_contract WHERE actor_source=#{source} AND actor_id=#{actor} AND (left_dataset_id=#{dataset} OR right_dataset_id=#{dataset}) ORDER BY update_time DESC,id LIMIT 51")
 List<Map<String,Object>> list(@Param("source") String source,@Param("actor") long actor,@Param("dataset") long dataset);
 @Select("SELECT id,left_dataset_id AS leftId,right_dataset_id AS rightId,version,payload_cipher AS payload FROM bi_ai_relationship_contract WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor}")
 Map<String,Object> get(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
 @Insert("INSERT INTO bi_ai_relationship_contract(id,actor_source,actor_id,left_dataset_id,right_dataset_id,payload_cipher,create_time,update_time) VALUES(#{id},#{source},#{actor},#{left},#{right},#{payload},UTC_TIMESTAMP(),UTC_TIMESTAMP())")
 int create(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("left") long left,@Param("right") long right,@Param("payload") String payload);
 @Update("UPDATE bi_ai_relationship_contract SET payload_cipher=#{payload},version=version+1,update_time=UTC_TIMESTAMP() WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} AND version=#{version} AND left_dataset_id=#{left} AND right_dataset_id=#{right}")
 int update(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("version") int version,@Param("left") long left,@Param("right") long right,@Param("payload") String payload);
}
