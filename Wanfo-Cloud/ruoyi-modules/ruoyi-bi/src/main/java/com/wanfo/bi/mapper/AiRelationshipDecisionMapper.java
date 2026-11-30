package com.wanfo.bi.mapper;
import org.apache.ibatis.annotations.*;
import java.util.*;

public interface AiRelationshipDecisionMapper {
 @Select("SELECT id,display_name AS name FROM bi_principal WHERE source=#{source} AND principal_type='user' AND id!=#{owner} AND display_name LIKE CONCAT('%',#{query},'%') ORDER BY id LIMIT 20")
 List<Map<String,Object>> candidates(@Param("source")String source,@Param("owner")long owner,@Param("query")String query);
 @Select("SELECT COUNT(*) FROM bi_principal WHERE source=#{source} AND principal_type='user' AND id=#{id}")
 int userExists(@Param("source")String source,@Param("id")long id);
 String COLUMNS="a.review_id AS id,a.actor_source AS source,a.owner_id AS ownerId,a.reviewer_id AS reviewerId,a.contract_id AS contractId,a.contract_version AS version,d.outcome,d.payload_cipher AS decisionPayload";
 String JOIN=" FROM bi_ai_relationship_assignment a LEFT JOIN bi_ai_relationship_decision d ON d.review_id=a.review_id AND d.actor_source=a.actor_source AND d.reviewer_id=a.reviewer_id ";
 @Select("SELECT "+COLUMNS+JOIN+" WHERE a.review_id=#{id} AND a.actor_source=#{source} AND a.reviewer_id=#{reviewer}")
 Map<String,Object> assigned(@Param("id")String id,@Param("source")String source,@Param("reviewer")long reviewer);
 @Select("SELECT "+COLUMNS+JOIN+" WHERE a.actor_source=#{source} AND a.reviewer_id=#{reviewer} ORDER BY a.assigned_at DESC,a.review_id LIMIT 100")
 List<Map<String,Object>> inbox(@Param("source")String source,@Param("reviewer")long reviewer);
 @Select("SELECT "+COLUMNS+JOIN+" WHERE a.review_id=#{id} AND a.actor_source=#{source} AND a.owner_id=#{owner}")
 Map<String,Object> owned(@Param("id")String id,@Param("source")String source,@Param("owner")long owner);
 @Insert("INSERT INTO bi_ai_relationship_assignment(review_id,actor_source,owner_id,reviewer_id,contract_id,contract_version,assigned_at) VALUES(#{id},#{source},#{owner},#{reviewer},#{contract},#{version},UTC_TIMESTAMP())")
 int assign(@Param("id")String id,@Param("source")String source,@Param("owner")long owner,@Param("reviewer")long reviewer,@Param("contract")String contract,@Param("version")int version);
 @Insert("INSERT INTO bi_ai_relationship_decision(review_id,actor_source,reviewer_id,outcome,payload_cipher,decided_at) VALUES(#{id},#{source},#{reviewer},#{outcome},#{payload},UTC_TIMESTAMP())")
 int decide(@Param("id")String id,@Param("source")String source,@Param("reviewer")long reviewer,@Param("outcome")String outcome,@Param("payload")String payload);
}
