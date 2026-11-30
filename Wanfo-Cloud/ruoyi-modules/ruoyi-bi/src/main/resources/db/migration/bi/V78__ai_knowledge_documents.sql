CREATE TABLE bi_ai_knowledge_document_scope (
 asset_type VARCHAR(32) NOT NULL,
 asset_id BIGINT NOT NULL,
 document_count INT NOT NULL DEFAULT 0,
 PRIMARY KEY(asset_type,asset_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_knowledge_document (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 asset_type VARCHAR(32) NOT NULL,
 asset_id BIGINT NOT NULL,
 version INT NOT NULL,
 published BOOLEAN NOT NULL DEFAULT FALSE,
 create_time DATETIME NOT NULL,
 update_time DATETIME NOT NULL,
 INDEX idx_ai_document_asset(asset_type,asset_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_knowledge_document_revision (
 document_id VARCHAR(36) NOT NULL,
 version INT NOT NULL,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 published BOOLEAN NOT NULL,
 payload_cipher MEDIUMTEXT NOT NULL,
 create_time DATETIME NOT NULL,
 PRIMARY KEY(document_id,version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
