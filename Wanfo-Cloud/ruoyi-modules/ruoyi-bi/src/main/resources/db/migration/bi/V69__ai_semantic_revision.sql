CREATE TABLE bi_ai_semantic_domain (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 code VARCHAR(64) NOT NULL UNIQUE,
 last_revision INT NOT NULL DEFAULT 0,
 published_revision INT NULL,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE bi_ai_semantic_revision (
 domain_id BIGINT NOT NULL,
 revision INT NOT NULL,
 definition_json TEXT NOT NULL,
 status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
 created_by BIGINT NOT NULL,
 published_by BIGINT NULL,
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 publish_time DATETIME NULL,
 PRIMARY KEY(domain_id, revision),
 FOREIGN KEY(domain_id) REFERENCES bi_ai_semantic_domain(id)
);
