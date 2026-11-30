ALTER TABLE bi_ai_conversation_delivery ADD COLUMN event_seq INT NOT NULL DEFAULT 0;
ALTER TABLE bi_ai_conversation_delivery ADD COLUMN cancel_requested BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE bi_ai_delivery_event (
 request_id VARCHAR(36) NOT NULL,
 event_seq INT NOT NULL,
 status VARCHAR(20) NOT NULL,
 phase VARCHAR(32) NOT NULL,
 cancel_requested BOOLEAN NOT NULL,
 create_time DATETIME NOT NULL,
 PRIMARY KEY(request_id,event_seq)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
