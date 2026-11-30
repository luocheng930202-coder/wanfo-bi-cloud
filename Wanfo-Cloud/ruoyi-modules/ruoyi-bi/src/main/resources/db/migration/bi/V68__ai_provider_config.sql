-- AI configuration only; no business records or application budget limits.
CREATE TABLE bi_ai_provider (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 name VARCHAR(100) NOT NULL,
 protocol VARCHAR(32) NOT NULL,
 endpoint VARCHAR(2048) NULL,
 model VARCHAR(200) NOT NULL,
 enabled BOOLEAN NOT NULL DEFAULT FALSE,
 timeout_seconds INT NOT NULL DEFAULT 30,
 max_output_tokens INT NOT NULL DEFAULT 2048,
 api_key_cipher TEXT NULL,
 version INT NOT NULL DEFAULT 1,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
