CREATE TABLE bi_ai_relationship_contract (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 actor_id BIGINT NOT NULL,
 left_dataset_id BIGINT NOT NULL,
 right_dataset_id BIGINT NOT NULL,
 version INT NOT NULL DEFAULT 1,
 payload_cipher MEDIUMTEXT NOT NULL,
 create_time DATETIME NOT NULL,
 update_time DATETIME NOT NULL,
 INDEX idx_ai_relation_owner(actor_source,actor_id,left_dataset_id,right_dataset_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
