CREATE TABLE IF NOT EXISTS bi_ai_personal_context (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(32) NOT NULL,
 actor_id BIGINT NOT NULL,
 kind VARCHAR(16) NOT NULL,
 payload_cipher MEDIUMTEXT NOT NULL,
 version INT NOT NULL DEFAULT 1,
 deleted BOOLEAN NOT NULL DEFAULT FALSE,
 create_time DATETIME NOT NULL,
 update_time DATETIME NOT NULL,
 KEY idx_ai_personal_owner (actor_source,actor_id,deleted,kind)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
