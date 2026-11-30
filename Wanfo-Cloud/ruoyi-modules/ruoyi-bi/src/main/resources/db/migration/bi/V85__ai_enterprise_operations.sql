-- Reversible ciphertext archival and metadata-only incidents. No original conversation deletion.
CREATE TABLE bi_ai_ops_policy (
 id INT PRIMARY KEY, version INT NOT NULL, archive_enabled BOOLEAN NOT NULL DEFAULT FALSE,
 alerts_enabled BOOLEAN NOT NULL DEFAULT FALSE, retention_days INT NOT NULL DEFAULT 90,
 batch_size INT NOT NULL DEFAULT 50, stalled_minutes INT NOT NULL DEFAULT 5,
 failure_threshold INT NOT NULL DEFAULT 5, window_minutes INT NOT NULL DEFAULT 15,
 global_hold BOOLEAN NOT NULL DEFAULT FALSE, last_cycle DATETIME NULL, update_time DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO bi_ai_ops_policy(id,version,update_time) VALUES(1,1,UTC_TIMESTAMP());
CREATE TABLE bi_ai_checkpoint_archive (
 id VARCHAR(36) PRIMARY KEY, source_table VARCHAR(40) NOT NULL, source_id VARCHAR(36) NOT NULL,
 actor_source VARCHAR(100) NOT NULL, actor_id BIGINT NOT NULL, conversation_id VARCHAR(36) NOT NULL, original_state VARCHAR(24) NOT NULL,
 payload_cipher LONGTEXT NOT NULL, payload_hash VARCHAR(64) NOT NULL,
 status VARCHAR(24) NOT NULL, generation INT NOT NULL DEFAULT 1, archived_at DATETIME NOT NULL, restored_at DATETIME NULL,
 UNIQUE KEY uk_ai_archive_source(source_table,source_id),INDEX idx_ai_archive_status(status,archived_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_ops_hold (
 source_table VARCHAR(40) NOT NULL, source_id VARCHAR(36) NOT NULL, enabled BOOLEAN NOT NULL,
 update_time DATETIME NOT NULL, PRIMARY KEY(source_table,source_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_ops_incident (
 code VARCHAR(40) PRIMARY KEY, id VARCHAR(36) NOT NULL, state VARCHAR(24) NOT NULL,
 measured_value BIGINT NOT NULL, occurrences BIGINT NOT NULL,
 first_seen DATETIME NOT NULL,last_seen DATETIME NOT NULL,resolved_at DATETIME NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_ops_audit (
 id VARCHAR(36) PRIMARY KEY, actor_source VARCHAR(100) NOT NULL, actor_id BIGINT NOT NULL,
 action VARCHAR(40) NOT NULL, target_id VARCHAR(100) NOT NULL, affected_count INT NOT NULL,
 create_time DATETIME NOT NULL, INDEX idx_ai_ops_audit_time(create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
