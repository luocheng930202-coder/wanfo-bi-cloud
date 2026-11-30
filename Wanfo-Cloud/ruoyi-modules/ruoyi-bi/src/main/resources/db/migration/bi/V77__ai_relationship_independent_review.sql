CREATE TABLE bi_ai_relationship_assignment (
 review_id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 owner_id BIGINT NOT NULL,
 reviewer_id BIGINT NOT NULL,
 contract_id VARCHAR(36) NOT NULL,
 contract_version INT NOT NULL,
 assigned_at DATETIME NOT NULL,
 INDEX idx_ai_assignment_inbox(actor_source,reviewer_id,assigned_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE bi_ai_relationship_decision (
 review_id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 reviewer_id BIGINT NOT NULL,
 outcome VARCHAR(32) NOT NULL,
 payload_cipher MEDIUMTEXT NOT NULL,
 decided_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
