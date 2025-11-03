-- V002__backfill_user_fk_data.sql
-- Backfill buyers.user_id from users(id), add index, and add FK safely (idempotent)

-- 0) Add column only if missing
SET @cnt := (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME   = 'buyers'
    AND COLUMN_NAME  = 'user_id'
);
SET @sql := IF(@cnt = 0,
  'ALTER TABLE `buyers` ADD COLUMN `user_id` BIGINT NULL',
  'SELECT 1'
);
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 1) Backfill by email
UPDATE buyers b
JOIN users  u ON u.email = b.email
SET b.user_id = u.id
WHERE b.user_id IS NULL
  AND b.email IS NOT NULL;

-- 2) Backfill by phone (only if you have these columns)
UPDATE buyers b
JOIN users  u ON u.phone = b.phone
SET b.user_id = u.id
WHERE b.user_id IS NULL
  AND b.phone IS NOT NULL;

-- 3) Create index if missing
SET @idx := (
  SELECT COUNT(*)
  FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME   = 'buyers'
    AND INDEX_NAME   = 'idx_buyers_user_id'
);
SET @sql := IF(@idx = 0,
  'CREATE INDEX `idx_buyers_user_id` ON `buyers`(`user_id`)',
  'SELECT 1'
);
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 4) (Optional) Add FK only if safe and not present
SET @orphans := (
  SELECT COUNT(*)
  FROM buyers b
  LEFT JOIN users u ON u.id = b.user_id
  WHERE b.user_id IS NOT NULL AND u.id IS NULL
);
SET @fk_exists := (
  SELECT COUNT(*)
  FROM information_schema.REFERENTIAL_CONSTRAINTS
  WHERE CONSTRAINT_SCHEMA = DATABASE()
    AND CONSTRAINT_NAME   = 'fk_buyers_user'
);
SET @sql := IF(@fk_exists = 0 AND @orphans = 0,
  'ALTER TABLE `buyers` ADD CONSTRAINT `fk_buyers_user` FOREIGN KEY (`user_id`) REFERENCES `users`(`id`)',
  'SELECT 1'
);
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
