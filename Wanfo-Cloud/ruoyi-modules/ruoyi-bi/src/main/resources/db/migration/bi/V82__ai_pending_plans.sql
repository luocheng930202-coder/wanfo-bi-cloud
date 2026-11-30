CREATE TABLE bi_ai_pending_plan (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 conversation_id VARCHAR(36) NOT NULL,
 conversation_version INT NOT NULL,
 state VARCHAR(20) NOT NULL,
 payload_cipher LONGTEXT NOT NULL,
 create_time DATETIME NOT NULL,
 update_time DATETIME NOT NULL,
 INDEX idx_ai_pending_owner(actor_source,actor_id,conversation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
