-- Metadata only. Cleanup preserves conversations, delivery receipts, events and model audit.
CREATE TABLE bi_ai_cleanup_audit (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 retention_days INT NOT NULL,
 cutoff_time DATETIME NOT NULL,
 fingerprint VARCHAR(64) NOT NULL,
 erased_count INT NOT NULL,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_ai_cleanup_owner(actor_source,actor_id,create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX idx_ai_plan_retention ON bi_ai_pending_plan(actor_source,actor_id,create_time);
CREATE INDEX idx_ai_workflow_retention ON bi_ai_analysis_workflow(actor_source,actor_id,create_time);
