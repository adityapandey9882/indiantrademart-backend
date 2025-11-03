-- add column only if not exists
SET @c := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'buyers'
    AND COLUMN_NAME = 'user_id'
);
SET @sql := IF(@c = 0,
  'ALTER TABLE buyers ADD COLUMN user_id BIGINT NULL',
  'SELECT 1'
);
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- add index only if not exists
SET @i := (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'buyers'
    AND INDEX_NAME = 'idx_buyers_user_id'
);
SET @sql := IF(@i = 0,
  'CREATE INDEX idx_buyers_user_id ON buyers (user_id)',
  'SELECT 1'
);
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- add FK only if not exists
SET @fk := (
  SELECT COUNT(*)
  FROM information_schema.REFERENTIAL_CONSTRAINTS
  WHERE CONSTRAINT_SCHEMA = DATABASE()
    AND CONSTRAINT_NAME = 'fk_buyers_user'
);
SET @sql := IF(@fk = 0,
  'ALTER TABLE buyers ADD CONSTRAINT fk_buyers_user FOREIGN KEY (user_id) REFERENCES users(id)',
  'SELECT 1'
);
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
