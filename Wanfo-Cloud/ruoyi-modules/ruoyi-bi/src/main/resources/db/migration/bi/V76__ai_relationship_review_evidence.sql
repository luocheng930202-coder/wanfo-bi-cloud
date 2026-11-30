CREATE TABLE bi_ai_relationship_review (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 contract_id VARCHAR(36) NOT NULL,
 contract_version INT NOT NULL,
 payload_cipher MEDIUMTEXT NOT NULL,
 create_time DATETIME NOT NULL,
 INDEX idx_ai_review_owner (actor_source,actor_id,contract_id,create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE bi_ai_relationship_review_withdrawal (
 review_id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 create_time DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
