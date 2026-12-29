-- 阶段九（Q-01～Q-18 定稿后）：F-13 调度任务表与字段补充（MySQL，utf8mb4）。
-- 脚本幂等；使用 information_schema 判断列是否存在后再执行 ALTER。

CREATE TABLE IF NOT EXISTS biz_dispatch_task (
    id BIGINT NOT NULL AUTO_INCREMENT,
    task_no VARCHAR(32) NOT NULL,
    plan_id BIGINT NOT NULL,
    item_id BIGINT NULL,
    vehicle_id BIGINT NOT NULL,
    from_area_id BIGINT NOT NULL,
    to_area_id BIGINT NOT NULL,
    assignee_id BIGINT NULL,
    status VARCHAR(20) NOT NULL,
    created_by BIGINT NULL,
    started_at DATETIME(3) NULL,
    finished_at DATETIME(3) NULL,
    result_remark VARCHAR(500) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_no (task_no),
    KEY idx_plan (plan_id),
    KEY idx_status_created (status, created_at),
    KEY idx_vehicle (vehicle_id),
    KEY idx_assignee_status (assignee_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

SET @battery_level_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_battery' AND COLUMN_NAME = 'battery_level');
SET @sql = IF(@battery_level_exists = 0, 'ALTER TABLE biz_battery ADD COLUMN battery_level TINYINT UNSIGNED NULL', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @verify_result_exists = (SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'biz_work_order' AND COLUMN_NAME = 'verify_result');
SET @sql = IF(@verify_result_exists = 0, 'ALTER TABLE biz_work_order ADD COLUMN verify_result VARCHAR(20) NULL', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
