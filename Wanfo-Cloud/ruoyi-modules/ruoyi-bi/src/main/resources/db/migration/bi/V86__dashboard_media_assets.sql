CREATE TABLE bi_dashboard_media_quota (actor_source VARCHAR(100) NOT NULL,actor_id BIGINT NOT NULL,PRIMARY KEY(actor_source,actor_id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_dashboard_media_asset (
 id VARCHAR(36) PRIMARY KEY,actor_source VARCHAR(100) NOT NULL,actor_id BIGINT NOT NULL,
 kind VARCHAR(16) NOT NULL,file_name VARCHAR(150) NOT NULL,mime VARCHAR(64) NOT NULL,
 byte_size INT NOT NULL,sha256 VARCHAR(64) NOT NULL,payload_cipher LONGTEXT NOT NULL,
 create_time DATETIME NOT NULL,INDEX idx_dashboard_media_owner(actor_source,actor_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
