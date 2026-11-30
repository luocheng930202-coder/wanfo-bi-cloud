-- Synthetic data only. Execute in a dedicated test schema, never the platform/business schema.
-- Compatible with MySQL and H2 MODE=MySQL. Reruns preserve these deterministic rows.
CREATE TABLE IF NOT EXISTS qa_ai_school(id INT PRIMARY KEY,name VARCHAR(60),district VARCHAR(30));
CREATE TABLE IF NOT EXISTS qa_ai_purchase(id INT PRIMARY KEY,school_id INT,biz_date DATE,amount DECIMAL(12,2));
CREATE TABLE IF NOT EXISTS qa_ai_meal(id INT PRIMARY KEY,school_id INT,biz_date DATE,person_times INT);
CREATE TABLE IF NOT EXISTS qa_ai_budget(school_id INT PRIMARY KEY,budget_amount DECIMAL(12,2));
INSERT IGNORE INTO qa_ai_school VALUES(1,'学校A','北区'),(2,'学校B','南区'),(3,'学校C','北区');
INSERT IGNORE INTO qa_ai_purchase VALUES(101,1,'2026-11-01',120),(102,1,'2026-11-02',80),(103,2,'2026-11-01',150),(104,3,'2026-11-02',200),(105,99,'2026-11-02',50);
INSERT IGNORE INTO qa_ai_meal VALUES(201,1,'2026-11-01',10),(202,1,'2026-11-02',10),(203,2,'2026-11-01',0),(204,2,'2026-11-02',15),(205,3,'2026-11-01',20),(206,3,'2026-11-02',NULL);
INSERT IGNORE INTO qa_ai_budget VALUES(1,250),(2,180),(3,220);
