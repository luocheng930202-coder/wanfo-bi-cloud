package com.wanfo.bi.mapper;
import java.util.*;
import org.apache.ibatis.annotations.*;

/** Append-only evidence and withdrawal events. No payload update or deletion path. */
public interface AiRelationshipReviewMapper {
 @Select("SELECT contract_version FROM bi_ai_relationship_review WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor} FOR UPDATE")
 Integer lockReview(@Param("id")String id,@Param("source")String source,@Param("actor")long actor);
 @Select("SELECT version FROM bi_ai_relationship_contract WHERE id=#{contract} AND actor_source=#{source} AND actor_id=#{actor} FOR UPDATE")
 Integer lockContract(@Param("contract") String contract,@Param("source") String source,@Param("actor") long actor);
 String COLUMNS="r.id,r.contract_id AS contractId,r.contract_version AS version,r.payload_cipher AS payload,CASE WHEN w.review_id IS NULL THEN 0 ELSE 1 END AS withdrawn";
 String JOIN=" FROM bi_ai_relationship_review r LEFT JOIN bi_ai_relationship_review_withdrawal w ON w.review_id=r.id AND w.actor_source=r.actor_source AND w.actor_id=r.actor_id ";
 @Select("SELECT "+COLUMNS+JOIN+" WHERE r.id=#{id} AND r.actor_source=#{source} AND r.actor_id=#{actor}")
 Map<String,Object> get(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
 @Select("SELECT "+COLUMNS+JOIN+" WHERE r.contract_id=#{contract} AND r.actor_source=#{source} AND r.actor_id=#{actor} ORDER BY r.create_time DESC,r.id DESC LIMIT 51")
 List<Map<String,Object>> list(@Param("contract") String contract,@Param("source") String source,@Param("actor") long actor);
 @Insert("INSERT INTO bi_ai_relationship_review(id,actor_source,actor_id,contract_id,contract_version,payload_cipher,create_time) VALUES(#{id},#{source},#{actor},#{contract},#{version},#{payload},UTC_TIMESTAMP())")
 int create(@Param("id") String id,@Param("source") String source,@Param("actor") long actor,@Param("contract") String contract,@Param("version") int version,@Param("payload") String payload);
 @Insert("INSERT INTO bi_ai_relationship_review_withdrawal(review_id,actor_source,actor_id,create_time) SELECT id,actor_source,actor_id,UTC_TIMESTAMP() FROM bi_ai_relationship_review WHERE id=#{id} AND actor_source=#{source} AND actor_id=#{actor}")
 int withdraw(@Param("id") String id,@Param("source") String source,@Param("actor") long actor);
}
