-- Metadata-only audit: never stores prompts, answers, credentials or tool material.
CREATE TABLE bi_ai_run (
 id VARCHAR(36) PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 provider_id BIGINT NOT NULL,
 provider_version INT NOT NULL,
 status VARCHAR(24) NOT NULL,
 simulated BOOLEAN NOT NULL DEFAULT FALSE,
 usage_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
 input_tokens BIGINT NOT NULL DEFAULT 0,
 output_tokens BIGINT NOT NULL DEFAULT 0,
 duration_ms BIGINT NOT NULL DEFAULT 0,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 finish_time DATETIME NULL,
 INDEX idx_ai_run_actor(actor_source,actor_id,create_time)
);
