CREATE TABLE bi_ai_knowledge_space_quota (
 actor_source VARCHAR(100) NOT NULL,
 organization_id BIGINT NOT NULL,
 owner_id BIGINT NOT NULL,
 space_count INT NOT NULL DEFAULT 0,
 PRIMARY KEY(actor_source,organization_id,owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_knowledge_space (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 actor_source VARCHAR(100) NOT NULL,
 organization_id BIGINT NOT NULL,
 owner_id BIGINT NOT NULL,
 title_cipher TEXT NOT NULL,
 version INT NOT NULL DEFAULT 1,
 active BOOLEAN NOT NULL DEFAULT TRUE,
 create_time DATETIME NOT NULL,
 update_time DATETIME NOT NULL,
 INDEX idx_ai_space_owner(actor_source,organization_id,owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_knowledge_space_member (
 space_id VARCHAR(36) NOT NULL,
 user_id BIGINT NOT NULL,
 create_time DATETIME NOT NULL,
 PRIMARY KEY(space_id,user_id),
 INDEX idx_ai_space_member(user_id,space_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_knowledge_space_document (
 space_id VARCHAR(36) NOT NULL,
 document_id VARCHAR(36) NOT NULL,
 document_version INT NOT NULL,
 create_time DATETIME NOT NULL,
 PRIMARY KEY(space_id,document_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_ai_knowledge_space_audit (
 space_id VARCHAR(36) NOT NULL,
 version INT NOT NULL,
 actor_id BIGINT NOT NULL,
 action VARCHAR(32) NOT NULL,
 payload_cipher TEXT NOT NULL,
 create_time DATETIME NOT NULL,
 PRIMARY KEY(space_id,version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
