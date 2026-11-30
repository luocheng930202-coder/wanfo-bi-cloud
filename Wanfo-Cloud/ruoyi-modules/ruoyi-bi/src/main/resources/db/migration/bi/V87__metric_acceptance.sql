-- Opt-in core metric acceptance. Existing metric definitions and publications are not modified.
CREATE TABLE bi_metric_acceptance_policy (
 metric_id BIGINT PRIMARY KEY, version INT NOT NULL DEFAULT 1,
 required BOOLEAN NOT NULL DEFAULT TRUE, valid_minutes INT NOT NULL DEFAULT 60,
 update_by VARCHAR(128) NOT NULL, change_reason VARCHAR(1000) NOT NULL,
 update_time DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_metric_acceptance_case (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, metric_id BIGINT NOT NULL, version INT NOT NULL DEFAULT 1,
 metric_version INT NOT NULL, definition_hash VARCHAR(64) NOT NULL,
 title VARCHAR(200) NOT NULL, period_label VARCHAR(200) NOT NULL,
 baseline_kind VARCHAR(32) NOT NULL, baseline_reference VARCHAR(500) NOT NULL,
 baseline_sha256 VARCHAR(64) NOT NULL, baseline_owner VARCHAR(200) NOT NULL,
 baseline_unit VARCHAR(50) NOT NULL, baseline_timezone VARCHAR(64) NOT NULL,
 query_json LONGTEXT NOT NULL, expected_value VARCHAR(100) NOT NULL,
 absolute_tolerance VARCHAR(100) NOT NULL, relative_tolerance VARCHAR(100) NOT NULL,
 required BOOLEAN NOT NULL DEFAULT TRUE, active BOOLEAN NOT NULL DEFAULT TRUE,
 update_by VARCHAR(128) NOT NULL, update_time DATETIME(6) NOT NULL,
 INDEX idx_metric_acceptance_case(metric_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_metric_acceptance_revision (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, case_id BIGINT NOT NULL, version INT NOT NULL,
 payload_json LONGTEXT NOT NULL, actor_source VARCHAR(100) NOT NULL, actor_id BIGINT NOT NULL,
 created_at DATETIME(6) NOT NULL, UNIQUE KEY uk_metric_acceptance_revision(case_id,version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE bi_metric_acceptance_run (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, metric_id BIGINT NOT NULL, case_id BIGINT NOT NULL,
 case_version INT NOT NULL, metric_version INT NOT NULL, definition_hash VARCHAR(64) NOT NULL,
 status VARCHAR(16) NOT NULL, expected_value VARCHAR(100) NOT NULL,
 actual_value VARCHAR(100) NULL, difference_value VARCHAR(200) NULL,
 relative_difference VARCHAR(200) NULL, permitted_difference VARCHAR(200) NULL,
 actor_source VARCHAR(100) NOT NULL, actor_id BIGINT NOT NULL,
 error_code VARCHAR(40) NULL, started_at DATETIME(6) NOT NULL, finished_at DATETIME(6) NULL,
 INDEX idx_metric_acceptance_run(case_id,id), INDEX idx_metric_acceptance_run_metric(metric_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
