CREATE TABLE bi_ai_conversation_delivery (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 conversation_id VARCHAR(36) NOT NULL,
 fingerprint_cipher TEXT NOT NULL,
 status VARCHAR(20) NOT NULL,
 phase VARCHAR(32) NOT NULL,
 create_time DATETIME NOT NULL,
 update_time DATETIME NOT NULL,
 INDEX idx_ai_delivery_owner(actor_source,actor_id,conversation_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
