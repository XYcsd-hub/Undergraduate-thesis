-- 阶段六及后续业务模块：系统支持表与业务表（MySQL，utf8mb4）。
-- 字段与索引以 docs/database.md 第 3～7 节为准；脚本幂等。
-- 未纳入：F-13 调度任务、F-14 预警规则、F-15 通知、F-16 多校区。

CREATE TABLE IF NOT EXISTS sys_file (
    id BIGINT NOT NULL AUTO_INCREMENT,
    original_name VARCHAR(255) NOT NULL,
    storage_name VARCHAR(100) NOT NULL,
    relative_path VARCHAR(500) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL,
    uploader_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_storage_name (storage_name),
    KEY idx_uploader_id (uploader_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_config (
    id BIGINT NOT NULL AUTO_INCREMENT,
    config_key VARCHAR(100) NOT NULL,
    config_value TEXT NOT NULL,
    value_type VARCHAR(20) NOT NULL,
    description VARCHAR(200) NULL,
    updated_by BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_key (config_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_area (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    area_type VARCHAR(20) NOT NULL,
    boundary_json JSON NOT NULL,
    center_lng DECIMAL(10, 7) NULL,
    center_lat DECIMAL(10, 7) NULL,
    capacity INT NULL,
    status TINYINT NOT NULL DEFAULT 1,
    sort_order INT NOT NULL DEFAULT 0,
    created_by BIGINT NULL,
    updated_by BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_area_type_status (area_type, status),
    KEY idx_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_battery (
    id BIGINT NOT NULL AUTO_INCREMENT,
    battery_no VARCHAR(32) NOT NULL,
    status VARCHAR(20) NULL,
    remark VARCHAR(200) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_battery_no (battery_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_vehicle (
    id BIGINT NOT NULL AUTO_INCREMENT,
    vehicle_no VARCHAR(32) NOT NULL,
    current_battery_id BIGINT NULL,
    current_area_id BIGINT NULL,
    status VARCHAR(20) NOT NULL,
    battery_level TINYINT UNSIGNED NULL,
    longitude DECIMAL(10, 7) NULL,
    latitude DECIMAL(10, 7) NULL,
    location_updated_at DATETIME(3) NULL,
    data_source VARCHAR(16) NULL,
    fault_flag TINYINT NOT NULL DEFAULT 0,
    fault_code VARCHAR(32) NULL,
    status_updated_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_vehicle_no (vehicle_no),
    UNIQUE KEY uk_current_battery_id (current_battery_id),
    KEY idx_current_area_id (current_area_id),
    KEY idx_status (status),
    KEY idx_location_updated_at (location_updated_at),
    KEY idx_fault_flag (fault_flag)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_reservation (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    vehicle_id BIGINT NOT NULL,
    area_id BIGINT NULL,
    status VARCHAR(20) NOT NULL,
    reserved_at DATETIME(3) NOT NULL,
    expires_at DATETIME(3) NOT NULL,
    cancelled_at DATETIME(3) NULL,
    converted_at DATETIME(3) NULL,
    active_vehicle_id BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_active_vehicle (active_vehicle_id),
    KEY idx_user_created (user_id, created_at),
    KEY idx_vehicle_created (vehicle_id, created_at),
    KEY idx_expire (status, expires_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_rental (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    vehicle_id BIGINT NOT NULL,
    reservation_id BIGINT NULL,
    start_area_id BIGINT NULL,
    start_lng DECIMAL(10, 7) NULL,
    start_lat DECIMAL(10, 7) NULL,
    start_time DATETIME(3) NOT NULL,
    end_area_id BIGINT NULL,
    end_lng DECIMAL(10, 7) NULL,
    end_lat DECIMAL(10, 7) NULL,
    end_time DATETIME(3) NULL,
    status VARCHAR(20) NOT NULL,
    active_vehicle_id BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_active_vehicle (active_vehicle_id),
    KEY idx_user_start (user_id, start_time),
    KEY idx_vehicle_start (vehicle_id, start_time),
    KEY idx_reservation (reservation_id),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_fault_report (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reporter_id BIGINT NOT NULL,
    vehicle_id BIGINT NOT NULL,
    fault_type VARCHAR(32) NOT NULL,
    description VARCHAR(500) NOT NULL,
    longitude DECIMAL(10, 7) NULL,
    latitude DECIMAL(10, 7) NULL,
    photo_file_id BIGINT NULL,
    reported_at DATETIME(3) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_vehicle_reported (vehicle_id, reported_at),
    KEY idx_reporter (reporter_id),
    KEY idx_status (status),
    KEY idx_photo_file (photo_file_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_inspection (
    id BIGINT NOT NULL AUTO_INCREMENT,
    inspector_id BIGINT NOT NULL,
    vehicle_id BIGINT NOT NULL,
    area_id BIGINT NULL,
    inspection_time DATETIME(3) NOT NULL,
    inspection_result VARCHAR(16) NOT NULL,
    issue_description VARCHAR(500) NULL,
    photo_file_id BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_vehicle_time (vehicle_id, inspection_time),
    KEY idx_inspector_time (inspector_id, inspection_time),
    KEY idx_result (inspection_result)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_work_order (
    id BIGINT NOT NULL AUTO_INCREMENT,
    work_order_no VARCHAR(32) NOT NULL,
    vehicle_id BIGINT NOT NULL,
    source_type VARCHAR(20) NOT NULL,
    source_id BIGINT NULL,
    description VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL,
    assignee_id BIGINT NULL,
    creator_id BIGINT NOT NULL,
    accepted_at DATETIME(3) NULL,
    started_at DATETIME(3) NULL,
    completed_at DATETIME(3) NULL,
    repair_result VARCHAR(500) NULL,
    verified_by BIGINT NULL,
    verified_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_work_order_no (work_order_no),
    KEY idx_vehicle_created (vehicle_id, created_at),
    KEY idx_assignee_status (assignee_id, status),
    KEY idx_source (source_type, source_id),
    KEY idx_status_created (status, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_battery_swap (
    id BIGINT NOT NULL AUTO_INCREMENT,
    vehicle_id BIGINT NOT NULL,
    old_battery_id BIGINT NOT NULL,
    new_battery_id BIGINT NOT NULL,
    old_battery_level TINYINT UNSIGNED NULL,
    new_battery_level TINYINT UNSIGNED NULL,
    operator_id BIGINT NOT NULL,
    area_id BIGINT NULL,
    longitude DECIMAL(10, 7) NULL,
    latitude DECIMAL(10, 7) NULL,
    swap_time DATETIME(3) NOT NULL,
    remark VARCHAR(200) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_vehicle_time (vehicle_id, swap_time),
    KEY idx_old_battery (old_battery_id, swap_time),
    KEY idx_new_battery (new_battery_id, swap_time),
    KEY idx_operator (operator_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_dispatch_plan (
    id BIGINT NOT NULL AUTO_INCREMENT,
    plan_no VARCHAR(32) NOT NULL,
    status VARCHAR(20) NOT NULL,
    trigger_reason VARCHAR(500) NULL,
    generated_at DATETIME(3) NOT NULL,
    confirmed_by BIGINT NULL,
    confirmed_at DATETIME(3) NULL,
    rejected_by BIGINT NULL,
    reject_reason VARCHAR(500) NULL,
    created_by BIGINT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_plan_no (plan_no),
    KEY idx_status_generated (status, generated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_dispatch_plan_item (
    id BIGINT NOT NULL AUTO_INCREMENT,
    plan_id BIGINT NOT NULL,
    from_area_id BIGINT NOT NULL,
    to_area_id BIGINT NOT NULL,
    vehicle_id BIGINT NOT NULL,
    reason VARCHAR(200) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_plan_vehicle (plan_id, vehicle_id),
    KEY idx_plan (plan_id),
    KEY idx_route (from_area_id, to_area_id),
    KEY idx_vehicle (vehicle_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_alert (
    id BIGINT NOT NULL AUTO_INCREMENT,
    alert_type VARCHAR(30) NOT NULL,
    vehicle_id BIGINT NOT NULL,
    area_id BIGINT NULL,
    rental_id BIGINT NULL,
    longitude DECIMAL(10, 7) NULL,
    latitude DECIMAL(10, 7) NULL,
    detected_at DATETIME(3) NOT NULL,
    description VARCHAR(500) NULL,
    status VARCHAR(20) NOT NULL,
    handled_by BIGINT NULL,
    handled_at DATETIME(3) NULL,
    handle_result VARCHAR(500) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_status_detected (status, detected_at),
    KEY idx_vehicle_detected (vehicle_id, detected_at),
    KEY idx_type_detected (alert_type, detected_at),
    KEY idx_area (area_id),
    KEY idx_rental (rental_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS biz_operation_log (
    id BIGINT NOT NULL AUTO_INCREMENT,
    biz_type VARCHAR(30) NOT NULL,
    biz_id BIGINT NOT NULL,
    action VARCHAR(30) NOT NULL,
    from_status VARCHAR(20) NULL,
    to_status VARCHAR(20) NULL,
    operator_id BIGINT NULL,
    remark VARCHAR(500) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_biz (biz_type, biz_id, created_at),
    KEY idx_operator_time (operator_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
