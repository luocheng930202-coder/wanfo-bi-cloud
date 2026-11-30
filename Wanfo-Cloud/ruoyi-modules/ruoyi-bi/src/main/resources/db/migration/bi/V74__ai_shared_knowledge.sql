CREATE TABLE bi_ai_shared_knowledge (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 asset_type VARCHAR(32) NOT NULL,
 asset_id BIGINT NOT NULL,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 payload_cipher MEDIUMTEXT NOT NULL,
 version INT NOT NULL DEFAULT 1,
 published BOOLEAN NOT NULL DEFAULT FALSE,
 deleted BOOLEAN NOT NULL DEFAULT FALSE,
 create_time DATETIME NOT NULL,
 update_time DATETIME NOT NULL,
 INDEX idx_ai_shared_asset(asset_type,asset_id,deleted,published)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
