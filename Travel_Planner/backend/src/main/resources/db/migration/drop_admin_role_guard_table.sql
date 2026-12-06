-- Migration: remove the legacy admin-role mutex after all backend instances use AdminLockService.
-- Apply to the primary DB and every test DB only after stopping old backend versions.
-- This affects only the infrastructure mutex table; no users/roles are modified.
DROP TABLE IF EXISTS admin_role_guard;

-- Verification: this query must return 0.
SELECT COUNT(*) AS remaining_admin_role_guard_tables
FROM information_schema.tables
WHERE table_schema = DATABASE()
  AND table_name = 'admin_role_guard';
