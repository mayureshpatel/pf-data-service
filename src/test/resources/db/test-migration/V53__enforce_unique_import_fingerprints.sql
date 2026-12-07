ALTER TABLE file_import_history
    ADD COLUMN content_hash VARCHAR(64);

DROP INDEX IF EXISTS idx_import_account_hash;

CREATE UNIQUE INDEX uq_import_account_file_hash ON file_import_history (account_id, file_hash);

CREATE UNIQUE INDEX uq_import_account_content_hash ON file_import_history (account_id, content_hash);
