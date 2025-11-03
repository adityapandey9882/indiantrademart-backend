-- V003__add_foreign_key_constraints.sql
-- Make types compatible and add FK safely (users.id = BIGINT signed)

-- 0) Make sure buyers.user_id matches users.id EXACTLY (BIGINT signed)
ALTER TABLE buyers
  MODIFY COLUMN user_id BIGINT NULL;

-- 1) Create index on buyers.user_id if missing
SET @idx_exists := (
  SELECT COUNT(*)
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'buyers'
    AND INDEX_NAME = 'idx_buyers_user_id'
);
SET @sql := IF(@idx_exists = 0,
  'CREATE INDEX idx_buyers_user_id ON buyers(user_id)',
  'SELECT 1'
);
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 2) Drop FK if it exists (safety when re-running)
SET @fk_exists := (
  SELECT COUNT(*)
  FROM information_schema.REFERENTIAL_CONSTRAINTS
  WHERE CONSTRAINT_SCHEMA = DATABASE()
    AND CONSTRAINT_NAME = 'fk_buyers_user'
);
SET @sql := IF(@fk_exists = 1,
  'ALTER TABLE buyers DROP FOREIGN KEY fk_buyers_user',
  'SELECT 1'
);
PREPARE s2 FROM @sql; EXECUTE s2; DEALLOCATE PREPARE s2;

-- 3) Add the FK (now types match)
ALTER TABLE buyers
  ADD CONSTRAINT fk_buyers_user
  FOREIGN KEY (user_id) REFERENCES users(id)
  ON UPDATE CASCADE
  ON DELETE SET NULL;
