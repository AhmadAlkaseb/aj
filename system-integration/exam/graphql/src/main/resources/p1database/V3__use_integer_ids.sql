-- Match the Java int fields and Integer repository identifiers.
-- PostgreSQL rejects out-of-range values rather than truncating them.
-- Drop and recreate the foreign key while changing both referenced columns.
ALTER TABLE auth_tokens DROP CONSTRAINT auth_tokens_user_id_fkey;

ALTER TABLE users ALTER COLUMN id TYPE INTEGER;
ALTER TABLE books ALTER COLUMN id TYPE INTEGER;
ALTER TABLE auth_tokens ALTER COLUMN id TYPE INTEGER;
ALTER TABLE auth_tokens ALTER COLUMN user_id TYPE INTEGER;

-- Identity sequences must also stop at the INTEGER limit.
ALTER SEQUENCE users_id_seq AS INTEGER;
ALTER SEQUENCE books_id_seq AS INTEGER;
ALTER SEQUENCE auth_tokens_id_seq AS INTEGER;

ALTER TABLE auth_tokens
    ADD CONSTRAINT auth_tokens_user_id_fkey
    FOREIGN KEY (user_id) REFERENCES users(id);
