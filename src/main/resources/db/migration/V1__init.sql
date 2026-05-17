CREATE TABLE IF NOT EXISTS "file" (
    file_id VARCHAR(512) PRIMARY KEY,
    file_unique_id VARCHAR(512),
    sent_on TIMESTAMP,
    file_type VARCHAR(100),
    file_name VARCHAR(512),
    file_size BIGINT,
    chat_id BIGINT,
    message_id BIGINT
    );
