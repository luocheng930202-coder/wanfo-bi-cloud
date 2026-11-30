-- Per-user encrypted conversations; no shared long-term memory.
CREATE TABLE bi_ai_conversation (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 payload_cipher MEDIUMTEXT NOT NULL,
 version INT NOT NULL DEFAULT 0,
 deleted BOOLEAN NOT NULL DEFAULT FALSE,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_ai_conversation_actor(actor_source,actor_id,deleted,update_time)
);
