-- REQ-001 LOG-001-01、02，2026-12-10负责人确认。
-- 当前账号默认未发生登录失败、无暂停。写入在同一账号行锁下进行。
ALTER TABLE account
    ADD COLUMN failed_login_count TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '连续登录失败次数',
    ADD COLUMN login_blocked_until DATETIME(6) NULL DEFAULT NULL COMMENT '暂停登录截止时刻，UTC',
    ADD CONSTRAINT ck_account_login_attempts CHECK (
        (failed_login_count BETWEEN 0 AND 4 AND login_blocked_until IS NULL)
        OR (failed_login_count = 5 AND login_blocked_until IS NOT NULL)
    );
