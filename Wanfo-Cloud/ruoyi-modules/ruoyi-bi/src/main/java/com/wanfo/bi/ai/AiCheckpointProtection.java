package com.wanfo.bi.ai;

import com.wanfo.bi.security.BiAccessException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Edition-independent preservation rules. Removing an extension must never bypass an existing hold. */
@Service
public class AiCheckpointProtection {
 private final JdbcTemplate db;
 private static final List<String> TABLES=List.of("bi_ai_pending_plan","bi_ai_analysis_workflow");
 public AiCheckpointProtection(JdbcTemplate db){this.db=db;}
 private boolean global(boolean lock){var row=db.queryForMap("SELECT global_hold FROM bi_ai_ops_policy WHERE id=1"+(lock?" FOR UPDATE":""));Object value=row.get("global_hold");return Boolean.TRUE.equals(value)||value instanceof Number n&&n.intValue()!=0;}
 public boolean heldForOwnerCleanup(String table,String id){if(!TABLES.contains(table))throw new IllegalArgumentException("检查点类型无效");return global(false)||db.queryForObject("SELECT COUNT(*) FROM bi_ai_ops_hold WHERE source_table=? AND source_id=? AND enabled=TRUE",Integer.class,table,id)>0;}
 public void lockForOwnerCleanup(){if(global(true))throw new BiAccessException(409,"全局保留锁生效，暂不能永久清理正文");}
 public void beforeConversationDelete(String source,long actor,String session){
  boolean held=global(true);
  if(db.queryForList("SELECT id FROM bi_ai_conversation WHERE id=? AND actor_source=? AND actor_id=? AND deleted=FALSE FOR UPDATE",session,source,actor).isEmpty())throw new BiAccessException(404,"会话不存在");
  if(held)throw new BiAccessException(409,"全局保留锁生效，暂不能永久删除会话");
  for(String table:TABLES)for(String id:db.queryForList("SELECT id FROM "+table+" WHERE conversation_id=? AND actor_source=? AND actor_id=?",String.class,session,source,actor))if(db.queryForObject("SELECT COUNT(*) FROM bi_ai_ops_hold WHERE source_table=? AND source_id=? AND enabled=TRUE",Integer.class,table,id)>0)throw new BiAccessException(409,"会话检查点保留锁生效，暂不能永久删除");
  int erased=db.update("UPDATE bi_ai_checkpoint_archive SET payload_cipher='',status='ERASED' WHERE conversation_id=? AND actor_source=? AND actor_id=? AND status='ARCHIVED'",session,source,actor);
  if(erased>0)db.update("INSERT INTO bi_ai_ops_audit VALUES(?,?,?,?,?,?,UTC_TIMESTAMP())",UUID.randomUUID().toString(),source,actor,"CONVERSATION_ERASURE",session,erased);
 }
}
