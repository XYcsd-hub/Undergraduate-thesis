# 数据库设计
> 最后更新：2026-12-25｜对应决策：ADR-002、ADR-003、ADR-005、ADR-006、ADR-008、ADR-009、ADR-010

本文件是 `docs/architecture.md` 第 4 节的拆分文档。**字段类型与索引以本文件为设计基线，最终以迁移脚本为准**；所有状态类取值在 Q-11 等业务规则确认前均为暂定值，不视为最终业务规则。

当前迁移脚本：`V1__auth_rbac.sql`（认证/RBAC 表）、`V2__seed_permissions.sql`（API 权限目录）、`V3__business_tables.sql`（站点、车辆、电池、预约租还、故障/巡检/工单/换电、调度、告警、文件、配置、业务操作日志）；业务表已按本文件落地，约束与索引已由数据库集成测试验证。

## 1. 设计约定

- 数据库：MySQL（InnoDB，`utf8mb4`）；MySQL 版本在 T-012 锁定。设计使用 `JSON` 存储围栏顶点；如锁定版本不支持 JSON，迁移脚本改用 `TEXT` 并在应用层解析。
- 主键：统一 `BIGINT` 自增；时间：`DATETIME(3)`；坐标：GCJ-02 经纬度，`DECIMAL(10,7)`；布尔/启用状态：`TINYINT`；枚举使用 `VARCHAR` 并在应用层校验，避免数据库 ENUM 阻塞后续状态调整。
- 关系：默认使用逻辑外键 + 索引，迁移脚本可按需要添加物理外键；所有关联字段均建索引。
- 缓存：Redis 只做读缓存，不建 Redis 持久化业务表，不以缓存作为唯一事实来源（ADR-006）。
- 文件：文件内容存本地磁盘；数据库只保存 `sys_file` 元数据及业务表引用的 `file_id`（ADR-010），不存 BLOB。
- 多校区：单校区及四川大学锦江学院校内地图已确认，因此本期不设计 `campus_id`/租户隔离字段；如未来扩展多校区，另行迁移。
- 状态暂定值：车辆、预约、租车、工单、告警等状态在 Q-11/Q-06/Q-07/Q-08 确认前均为“设计暂定”，不得作为最终业务规则对外宣称。
- 表清单（20 张）：

| 分组 | 表 | 用途 | 本期 |
|---|---|---|---|
| 认证权限 | `sys_user` | 用户账号 | 是 |
| 认证权限 | `sys_role` | 角色 | 是 |
| 认证权限 | `sys_user_role` | 用户-角色关联 | 是 |
| 认证权限 | `sys_permission` | 菜单/接口/按钮权限 | 是 |
| 认证权限 | `sys_role_permission` | 角色-权限关联 | 是 |
| 系统支持 | `sys_file` | 本地文件元数据 | 是 |
| 系统支持 | `sys_config` | 业务阈值/开关配置 | 是 |
| 基础数据 | `biz_area` | 站点/停车/禁停/充电区域与围栏 | 是 |
| 基础数据 | `biz_vehicle` | 车辆档案与最新状态快照 | 是 |
| 基础数据 | `biz_battery` | 电池档案 | 是 |
| 运维 | `biz_battery_swap` | 换电记录 | 是 |
| 租还 | `biz_reservation` | 预约记录 | 是 |
| 租还 | `biz_rental` | 租车/还车记录 | 是 |
| 运维 | `biz_fault_report` | 故障上报 | 是 |
| 运维 | `biz_inspection` | 巡检记录 | 是 |
| 运维 | `biz_work_order` | 维修工单 | 是 |
| 调度 | `biz_dispatch_plan` | 调度方案头 | 是 |
| 调度 | `biz_dispatch_plan_item` | 调度方案明细 | 是 |
| 安全监管 | `biz_alert` | 违停/充电异常告警 | 是 |
| 系统支持 | `biz_operation_log` | 业务状态/操作留痕 | 是 |

未纳入本期表结构的内容：F-13 调度任务（`biz_dispatch_task` 等）、F-14 预警规则、F-15 通知、F-16 多校区/多运营区域隔离、支付/押金/保险、独立安全审计日志；仅在确认纳入后通过新迁移脚本追加。

## 2. 认证与权限表

### 2.1 `sys_user`
用途：登录账号和账号状态；不在此表保存学号/工号/手机号等未确认的个人信息字段（待 Q-14 确认后扩展）。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 用户 ID |
| `username` | VARCHAR(50) | NOT NULL, UNIQUE | 登录名（建议学号/工号或管理员分配，Q-09 待确认） |
| `password_hash` | VARCHAR(100) | NOT NULL | BCrypt 哈希，不存明文 |
| `display_name` | VARCHAR(50) | NOT NULL | 显示名称 |
| `status` | TINYINT | NOT NULL DEFAULT 1 | 1 启用，0 停用 |
| `last_login_at` | DATETIME(3) | NULL | 最近登录时间 |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 创建时间 |
| `updated_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) | 更新时间 |

索引：`uk_username(username)`、`idx_status(status)`。

### 2.2 `sys_role`
| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 角色 ID |
| `code` | VARCHAR(50) | NOT NULL, UNIQUE | 角色编码，如 ADMIN、OPS（最终角色清单待 Q-09） |
| `name` | VARCHAR(50) | NOT NULL | 角色名称 |
| `description` | VARCHAR(200) | NULL | 说明 |
| `status` | TINYINT | NOT NULL DEFAULT 1 | 1 启用，0 停用 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_code(code)`。初始化仅创建管理员角色与超级管理员账号；其他角色待 Q-09 确认后配置。

### 2.3 `sys_user_role`
| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `user_id` | BIGINT | NOT NULL | 用户 ID |
| `role_id` | BIGINT | NOT NULL | 角色 ID |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 分配时间 |

索引：`PRIMARY KEY(user_id, role_id)`、`idx_role_id(role_id)`。

### 2.4 `sys_permission`
| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 权限 ID |
| `code` | VARCHAR(100) | NOT NULL, UNIQUE | 权限码，如 `sys:user:list`、`dispatch:plan:confirm` |
| `name` | VARCHAR(50) | NOT NULL | 权限/菜单名称 |
| `permission_type` | VARCHAR(20) | NOT NULL | MENU、API、BUTTON 等 |
| `parent_id` | BIGINT | NULL | 父权限 ID，顶级为 NULL |
| `route_path` | VARCHAR(200) | NULL | 前端路由路径（菜单类权限可用） |
| `sort_order` | INT | NOT NULL DEFAULT 0 | 排序 |
| `status` | TINYINT | NOT NULL DEFAULT 1 | 1 启用，0 停用 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_code(code)`、`idx_parent_id(parent_id)`、`idx_type_status(permission_type,status)`。初始化：`V2__seed_permissions.sql` 幂等写入 `docs/api.md` 第 2 节列出的 API 权限目录；角色与用户仍由管理员/引导流程创建。

### 2.5 `sys_role_permission`
| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `role_id` | BIGINT | NOT NULL | 角色 ID |
| `permission_id` | BIGINT | NOT NULL | 权限 ID |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 分配时间 |

索引：`PRIMARY KEY(role_id, permission_id)`、`idx_permission_id(permission_id)`。

数据范围（按区域/站点）待 Q-09 确认，当前不增加 `data_scope` 字段；确认后在迁移脚本中追加。师生“仅本人数据”通过业务表 `user_id` 归属校验实现，不依赖 RBAC 数据范围字段。

## 3. 系统支持表

### 3.1 `sys_file`
用途：本地文件元数据，对应 ADR-010；实际文件存于配置的本地根目录。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 文件 ID |
| `original_name` | VARCHAR(255) | NOT NULL | 原始文件名（仅展示，不用于路径） |
| `storage_name` | VARCHAR(100) | NOT NULL, UNIQUE | 随机生成的文件名 |
| `relative_path` | VARCHAR(500) | NOT NULL | 相对存储根目录的路径，禁止包含 `..` |
| `content_type` | VARCHAR(100) | NOT NULL | MIME 类型 |
| `size_bytes` | BIGINT | NOT NULL | 文件大小 |
| `uploader_id` | BIGINT | NOT NULL | 上传用户 ID |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 上传时间 |

索引：`uk_storage_name(storage_name)`、`idx_uploader_id(uploader_id)`。上传根目录、允许类型和大小上限由配置/`sys_config` 控制，待 Q-15 确认。

### 3.2 `sys_config`
用途：业务阈值和开关，承载 ADR-008 的可配置调度规则等；不存密钥。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 配置 ID |
| `config_key` | VARCHAR(100) | NOT NULL, UNIQUE | 配置键，如 `dispatch.shortage_threshold` |
| `config_value` | TEXT | NOT NULL | 配置值（字符串/JSON 文本） |
| `value_type` | VARCHAR(20) | NOT NULL | STRING、INT、DECIMAL、BOOLEAN、JSON |
| `description` | VARCHAR(200) | NULL | 说明 |
| `updated_by` | BIGINT | NULL | 最近修改人 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_config_key(config_key)`。建议初始键（值待确认，不预设业务数字）：`reservation.hold_minutes`、`geofence.tolerance_m`、`vehicle.low_battery_threshold`、`vehicle.offline_seconds`、`dispatch.shortage_threshold`、`dispatch.surplus_threshold`、`dispatch.min_battery_level`、`safety.scan_enabled`。密钥、数据库口令、高德 Key/安全密钥等不得放入本表。

### 3.3 `biz_operation_log`
用途：业务操作/状态留痕，支持 F-07 工单状态每次变化记录和 F-09 方案确认/驳回留痕；不等同于完整安全审计系统（Q-14 待确认）。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 记录 ID |
| `biz_type` | VARCHAR(30) | NOT NULL | 业务类型：WORK_ORDER、DISPATCH_PLAN、ALERT 等 |
| `biz_id` | BIGINT | NOT NULL | 业务记录 ID |
| `action` | VARCHAR(30) | NOT NULL | 动作，如 ASSIGN、START、COMPLETE、CONFIRM、REJECT、HANDLE |
| `from_status` | VARCHAR(20) | NULL | 变更前状态 |
| `to_status` | VARCHAR(20) | NULL | 变更后状态 |
| `operator_id` | BIGINT | NULL | 操作人；系统自动任务可空或填系统标识 |
| `remark` | VARCHAR(500) | NULL | 备注/驳回原因等 |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 操作时间 |

索引：`idx_biz(biz_type, biz_id, created_at)`、`idx_operator_time(operator_id, created_at)`。

## 4. 基础数据表

### 4.1 `biz_area`
用途：统一管理站点、允许停车区、禁停区、充电区，承载 F-02 和地图围栏。区域类型为暂定，最终类型与判定规则待 Q-07/Q-08 确认。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 区域 ID |
| `name` | VARCHAR(100) | NOT NULL | 区域名称 |
| `area_type` | VARCHAR(20) | NOT NULL | STATION、PARKING、NO_PARKING、CHARGING（暂定） |
| `boundary_json` | JSON | NOT NULL | GCJ-02 顶点数组，如 `[[lng,lat],...]`；至少 3 个点 |
| `center_lng` | DECIMAL(10,7) | NULL | 中心经度，GCJ-02 |
| `center_lat` | DECIMAL(10,7) | NULL | 中心纬度，GCJ-02 |
| `capacity` | INT | NULL | 站点/区域容量，站点类使用；是否使用待 Q-06 确认 |
| `status` | TINYINT | NOT NULL DEFAULT 1 | 1 启用，0 停用 |
| `sort_order` | INT | NOT NULL DEFAULT 0 | 排序 |
| `created_by` | BIGINT | NULL | 创建人 |
| `updated_by` | BIGINT | NULL | 修改人 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`idx_area_type_status(area_type, status)`、`idx_name(name)`。被 `biz_vehicle.current_area_id`、`biz_dispatch_plan_item.from_area_id/to_area_id`、`biz_alert.area_id` 等引用。围栏顶点数组由服务端校验格式与闭合性；不建立空间索引（区域数量小，使用应用层点/多边形判定）。

### 4.2 `biz_vehicle`
用途：车辆档案 + 最新状态快照（F-01）；不保存历史轨迹。`status` 为暂定枚举，最终车辆状态集合和转换条件待 Q-11 确认。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 车辆 ID |
| `vehicle_no` | VARCHAR(32) | NOT NULL, UNIQUE | 车辆编号 |
| `current_battery_id` | BIGINT | NULL, UNIQUE | 当前电池 ID；可空唯一，保证一块电池不能同时装在两辆车上 |
| `current_area_id` | BIGINT | NULL | 当前所在站点/区域 ID，用于站点库存；由位置/还车/调度更新 |
| `status` | VARCHAR(20) | NOT NULL | 暂定：AVAILABLE、RESERVED、IN_USE、FAULT、CHARGING、MAINTENANCE、DISABLED（Q-11） |
| `battery_level` | TINYINT UNSIGNED | NULL | 电量 0～100 |
| `longitude` | DECIMAL(10,7) | NULL | 最新经度，GCJ-02 |
| `latitude` | DECIMAL(10,7) | NULL | 最新纬度，GCJ-02 |
| `location_updated_at` | DATETIME(3) | NULL | 最新状态/位置上报时间 |
| `data_source` | VARCHAR(16) | NULL | SIMULATED、MANUAL、DEVICE（预留）；模拟数据必须为 SIMULATED |
| `fault_flag` | TINYINT | NOT NULL DEFAULT 0 | 最新故障标记：0 正常，1 故障 |
| `fault_code` | VARCHAR(32) | NULL | 故障码/类型（可选） |
| `status_updated_at` | DATETIME(3) | NULL | 最近一次车辆业务状态变更时间 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_vehicle_no(vehicle_no)`、`uk_current_battery_id(current_battery_id)`、`idx_current_area_id(current_area_id)`、`idx_status(status)`、`idx_location_updated_at(location_updated_at)`、`idx_fault_flag(fault_flag)`。关系：`current_battery_id → biz_battery.id`；`current_area_id → biz_area.id`。

### 4.3 `biz_battery`
| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 电池 ID |
| `battery_no` | VARCHAR(32) | NOT NULL, UNIQUE | 电池编号 |
| `status` | VARCHAR(20) | NULL | 预留状态（Q-16 待确认），如 IDLE、IN_USE、MAINTENANCE、RETIRED；未确认前不强制枚举 |
| `remark` | VARCHAR(200) | NULL | 备注 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_battery_no(battery_no)`。当前绑定关系由 `biz_vehicle.current_battery_id` 唯一键保证；换电历史由 `biz_battery_swap` 保存。

## 5. 租还业务表

### 5.1 `biz_reservation`
用途：预约记录；支持 F-03 和 ADR-005 并发控制。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 预约 ID |
| `user_id` | BIGINT | NOT NULL | 预约用户 ID |
| `vehicle_id` | BIGINT | NOT NULL | 车辆 ID |
| `area_id` | BIGINT | NULL | 预约时起始站点/区域（可选） |
| `status` | VARCHAR(20) | NOT NULL | 暂定：ACTIVE、CANCELLED、EXPIRED、CONVERTED |
| `reserved_at` | DATETIME(3) | NOT NULL | 预约时间 |
| `expires_at` | DATETIME(3) | NOT NULL | 预约过期时间（由 `reservation.hold_minutes` 计算，Q-04 待确认） |
| `cancelled_at` | DATETIME(3) | NULL | 取消时间 |
| `converted_at` | DATETIME(3) | NULL | 转为租车的时间 |
| `active_vehicle_id` | BIGINT | NULL, UNIQUE | 仅 `ACTIVE` 时等于 `vehicle_id`，其他状态置 NULL；可空唯一键防同一车辆多条有效预约 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_active_vehicle(active_vehicle_id)`、`idx_user_created(user_id, created_at)`、`idx_vehicle_created(vehicle_id, created_at)`、`idx_expire(status, expires_at)`。关系：`user_id → sys_user.id`、`vehicle_id → biz_vehicle.id`。

### 5.2 `biz_rental`
用途：租车/还车记录；支持 F-04 和 ADR-005 并发控制。`active_vehicle_id` 与 `biz_reservation.active_vehicle_id` 分表唯一，**跨表互斥**由车辆状态事务更新保证。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 租车记录 ID |
| `user_id` | BIGINT | NOT NULL | 租车用户 ID |
| `vehicle_id` | BIGINT | NOT NULL | 车辆 ID |
| `reservation_id` | BIGINT | NULL | 关联预约 ID（如有） |
| `start_area_id` | BIGINT | NULL | 开始用车所在区域/站点 |
| `start_lng` | DECIMAL(10,7) | NULL | 开始经度，GCJ-02 |
| `start_lat` | DECIMAL(10,7) | NULL | 开始纬度，GCJ-02 |
| `start_time` | DATETIME(3) | NOT NULL | 开始用车时间 |
| `end_area_id` | BIGINT | NULL | 还车时所在区域（若在区域内） |
| `end_lng` | DECIMAL(10,7) | NULL | 归还经度，GCJ-02 |
| `end_lat` | DECIMAL(10,7) | NULL | 归还纬度，GCJ-02 |
| `end_time` | DATETIME(3) | NULL | 结束用车时间 |
| `status` | VARCHAR(20) | NOT NULL | 暂定：IN_PROGRESS、COMPLETED |
| `active_vehicle_id` | BIGINT | NULL, UNIQUE | 仅 `IN_PROGRESS` 时等于 `vehicle_id`，结束后置 NULL |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_active_vehicle(active_vehicle_id)`、`idx_user_start(user_id, start_time)`、`idx_vehicle_start(vehicle_id, start_time)`、`idx_reservation(reservation_id)`、`idx_status(status)`。关系：`user_id → sys_user.id`、`vehicle_id → biz_vehicle.id`、`reservation_id → biz_reservation.id`；还车违规写入 `biz_alert`。

## 6. 运维业务表

### 6.1 `biz_fault_report`
用途：F-05 故障上报。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 上报 ID |
| `reporter_id` | BIGINT | NOT NULL | 上报人 ID |
| `vehicle_id` | BIGINT | NOT NULL | 车辆 ID |
| `fault_type` | VARCHAR(32) | NOT NULL | 故障类型（字典待确认，可由前端/字典维护） |
| `description` | VARCHAR(500) | NOT NULL | 故障描述 |
| `longitude` | DECIMAL(10,7) | NULL | 上报位置经度，GCJ-02 |
| `latitude` | DECIMAL(10,7) | NULL | 上报位置纬度，GCJ-02 |
| `photo_file_id` | BIGINT | NULL | 可选照片，关联 `sys_file.id` |
| `reported_at` | DATETIME(3) | NOT NULL | 上报时间 |
| `status` | VARCHAR(20) | NOT NULL DEFAULT 'SUBMITTED' | 暂定：SUBMITTED、IN_WORK_ORDER、CLOSED（Q-11 待确认） |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`idx_vehicle_reported(vehicle_id, reported_at)`、`idx_reporter(reporter_id)`、`idx_status(status)`、`idx_photo_file(photo_file_id)`。

### 6.2 `biz_inspection`
用途：F-06 巡检记录。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 巡检记录 ID |
| `inspector_id` | BIGINT | NOT NULL | 巡检人 ID |
| `vehicle_id` | BIGINT | NOT NULL | 车辆 ID |
| `area_id` | BIGINT | NULL | 巡检站点/区域 |
| `inspection_time` | DATETIME(3) | NOT NULL | 巡检时间 |
| `inspection_result` | VARCHAR(16) | NOT NULL | NORMAL、ABNORMAL |
| `issue_description` | VARCHAR(500) | NULL | 异常问题描述；是否必填待 Q-11 |
| `photo_file_id` | BIGINT | NULL | 可选照片，关联 `sys_file.id` |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 创建时间 |

索引：`idx_vehicle_time(vehicle_id, inspection_time)`、`idx_inspector_time(inspector_id, inspection_time)`、`idx_result(inspection_result)`。异常巡检是否/如何转工单待 Q-11，记录本身不强制生成工单。

### 6.3 `biz_work_order`
用途：F-07 维修工单；状态流转记录写入 `biz_operation_log`。状态流转暂定待 Q-11。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 工单 ID |
| `work_order_no` | VARCHAR(32) | NOT NULL, UNIQUE | 工单编号 |
| `vehicle_id` | BIGINT | NOT NULL | 车辆 ID |
| `source_type` | VARCHAR(20) | NOT NULL | FAULT_REPORT、INSPECTION、MANUAL |
| `source_id` | BIGINT | NULL | 来源记录 ID；MANUAL 时为空 |
| `description` | VARCHAR(500) | NOT NULL | 故障/维修描述 |
| `status` | VARCHAR(20) | NOT NULL | 暂定：PENDING、ASSIGNED、REPAIRING、PENDING_VERIFY、COMPLETED（Q-11 待确认） |
| `assignee_id` | BIGINT | NULL | 指派维修人员 ID |
| `creator_id` | BIGINT | NOT NULL | 创建人 ID |
| `accepted_at` | DATETIME(3) | NULL | 受理/指派确认时间（按 Q-11 语义） |
| `started_at` | DATETIME(3) | NULL | 开始维修时间 |
| `completed_at` | DATETIME(3) | NULL | 维修完成时间 |
| `repair_result` | VARCHAR(500) | NULL | 维修结果；完成时是否必填待 Q-11（建议必填） |
| `verified_by` | BIGINT | NULL | 验收人 ID |
| `verified_at` | DATETIME(3) | NULL | 验收时间 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_work_order_no(work_order_no)`、`idx_vehicle_created(vehicle_id, created_at)`、`idx_assignee_status(assignee_id, status)`、`idx_source(source_type, source_id)`、`idx_status_created(status, created_at)`。`source_id` 为多态来源，无物理外键；工单每次状态变化必须写入 `biz_operation_log`。

### 6.4 `biz_battery_swap`
用途：F-08 换电记录。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 换电记录 ID |
| `vehicle_id` | BIGINT | NOT NULL | 车辆 ID |
| `old_battery_id` | BIGINT | NOT NULL | 更换前电池 ID |
| `new_battery_id` | BIGINT | NOT NULL | 更换后电池 ID；不得与旧电池相同 |
| `old_battery_level` | TINYINT UNSIGNED | NULL | 更换前电量 0～100 |
| `new_battery_level` | TINYINT UNSIGNED | NULL | 更换后电量 0～100 |
| `operator_id` | BIGINT | NOT NULL | 操作人 ID |
| `area_id` | BIGINT | NULL | 换电站点/区域 |
| `longitude` | DECIMAL(10,7) | NULL | 换电位置经度，GCJ-02 |
| `latitude` | DECIMAL(10,7) | NULL | 换电位置纬度，GCJ-02 |
| `swap_time` | DATETIME(3) | NOT NULL | 换电时间 |
| `remark` | VARCHAR(200) | NULL | 备注 |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 创建时间 |

索引：`idx_vehicle_time(vehicle_id, swap_time)`、`idx_old_battery(old_battery_id, swap_time)`、`idx_new_battery(new_battery_id, swap_time)`、`idx_operator(operator_id)`。事务内同步更新 `biz_vehicle.current_battery_id` 并校验唯一绑定。

## 7. 调度与安全监管表

### 7.1 `biz_dispatch_plan`
用途：F-09 调度方案头；人工确认/驳回留痕写入 `biz_operation_log`。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 方案 ID |
| `plan_no` | VARCHAR(32) | NOT NULL, UNIQUE | 方案编号 |
| `status` | VARCHAR(20) | NOT NULL | 暂定：DRAFT、CONFIRMED、REJECTED、CANCELLED |
| `trigger_reason` | VARCHAR(500) | NULL | 生成触发原因/规则摘要 |
| `generated_at` | DATETIME(3) | NOT NULL | 生成时间 |
| `confirmed_by` | BIGINT | NULL | 确认人 |
| `confirmed_at` | DATETIME(3) | NULL | 确认时间 |
| `rejected_by` | BIGINT | NULL | 驳回人 |
| `reject_reason` | VARCHAR(500) | NULL | 驳回原因 |
| `created_by` | BIGINT | NULL | 创建人（系统生成可空） |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`uk_plan_no(plan_no)`、`idx_status_generated(status, generated_at)`。

### 7.2 `biz_dispatch_plan_item`
用途：调度方案明细；一行代表一辆建议调度车辆，便于执行与库存核对。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 明细 ID |
| `plan_id` | BIGINT | NOT NULL | 方案 ID |
| `from_area_id` | BIGINT | NOT NULL | 调出站点/区域 |
| `to_area_id` | BIGINT | NOT NULL | 调入站点/区域 |
| `vehicle_id` | BIGINT | NOT NULL | 建议调度的车辆 ID |
| `reason` | VARCHAR(200) | NULL | 调度依据（缺车/堆积/电量等可解释说明） |
| `sort_order` | INT | NOT NULL DEFAULT 0 | 展示顺序 |
| `created_at` | DATETIME(3) | NOT NULL DEFAULT CURRENT_TIMESTAMP(3) | 创建时间 |

索引：`uk_plan_vehicle(plan_id, vehicle_id)`、`idx_plan(plan_id)`、`idx_route(from_area_id, to_area_id)`、`idx_vehicle(vehicle_id)`。关系：`plan_id → biz_dispatch_plan.id`、`from_area_id/to_area_id → biz_area.id`、`vehicle_id → biz_vehicle.id`。

### 7.3 `biz_alert`
用途：F-10 违停与充电安全告警记录；如 F-14 批准，可在此基础上扩展规则来源，但不改变核心字段语义。

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 告警 ID |
| `alert_type` | VARCHAR(30) | NOT NULL | 暂定：ILLEGAL_PARKING、CHARGING_ANOMALY；可扩展 |
| `vehicle_id` | BIGINT | NOT NULL | 车辆 ID |
| `area_id` | BIGINT | NULL | 相关区域/站点 |
| `rental_id` | BIGINT | NULL | 关联租车记录（还车违规时） |
| `longitude` | DECIMAL(10,7) | NULL | 告警位置经度，GCJ-02 |
| `latitude` | DECIMAL(10,7) | NULL | 告警位置纬度，GCJ-02 |
| `detected_at` | DATETIME(3) | NOT NULL | 发现时间 |
| `description` | VARCHAR(500) | NULL | 描述与判定依据 |
| `status` | VARCHAR(20) | NOT NULL | 暂定：OPEN、CONFIRMED、HANDLED、DISMISSED |
| `handled_by` | BIGINT | NULL | 处理人 |
| `handled_at` | DATETIME(3) | NULL | 处理时间 |
| `handle_result` | VARCHAR(500) | NULL | 处理结果/复核说明 |
| `created_at` / `updated_at` | DATETIME(3) | 同 sys_user | 时间 |

索引：`idx_status_detected(status, detected_at)`、`idx_vehicle_detected(vehicle_id, detected_at)`、`idx_type_detected(alert_type, detected_at)`、`idx_area(area_id)`、`idx_rental(rental_id)`。关系：`vehicle_id → biz_vehicle.id`、`area_id → biz_area.id`、`rental_id → biz_rental.id`、`handled_by → sys_user.id`。

## 8. 关键约束与数据库层保证

| 业务约束 | 数据库/事务保证 | 相关 ADR/需求 |
|---|---|---|
| 同一车辆不能有两条有效预约 | `biz_reservation.active_vehicle_id` 可空唯一键；预约/取消/超时均在事务中维护 | ADR-005、F-03 |
| 同一车辆不能有两个进行中租车 | `biz_rental.active_vehicle_id` 可空唯一键；开始/结束用车事务维护 | ADR-005、F-04 |
| 预约与租车不能同时占用同一车辆 | 车辆状态条件更新/行锁 + 事务内跨表校验；两个唯一键分别兜底同类记录 | ADR-005 |
| 一块电池不能同时装在两辆车 | `biz_vehicle.current_battery_id` 可空唯一键 | F-08 |
| 工单状态每次变化可追溯 | 每次状态变更写 `biz_operation_log`（操作人、时间、前后状态） | F-07、ADR-005 的通用事务规范 |
| 调度方案确认/驳回可追溯 | `biz_dispatch_plan` 字段 + `biz_operation_log` | F-09、ADR-008 |
| 站点库存与车辆状态一致 | 库存按 `biz_vehicle.current_area_id/status` 汇总；更新车辆/还车/调度时同事务维护 `current_area_id` | F-09 |
| 缓存不作为事实来源 | Redis 缓存读取失败回退 MySQL；写操作先提交数据库再失效缓存 | ADR-006 |
| 文件不存数据库 BLOB | 本地文件 + `sys_file` 路径元数据 | ADR-010 |

## 9. 待确认的数据库相关事项

- 车辆状态、预约/租车/工单/告警的完整枚举与转换条件（Q-11）；当前字段值和状态动作不得当作最终业务规则。
- 预约保留时长、每用户有效预约数量、还车围栏判定容差（Q-04、Q-08）。
- 调度方案阈值、站点容量、可用车辆过滤条件（Q-06、ADR-008）。
- 是否需要为 F-13 调度任务、F-14 预警规则、F-15 站内消息建表；当前不纳入迁移脚本。
- 是否需要个人信息字段（学号/工号、手机号）、安全审计日志、数据保留/清理策略（Q-14、Q-12）。
- MySQL 精确版本（是否支持 JSON）在 T-012 锁定；如不支持则 `boundary_json` 改为 `TEXT`。

## 10. 阶段九数据库补充（2026-12-28，Q-01～Q-18 定稿）

迁移脚本：`backend/src/main/resources/db/migration/V4__stage9_dispatch_task_and_fields.sql`（幂等；测试与 dev 环境已加入 `spring.sql.init.schema-locations`）。

### 10.1 新增表 `biz_dispatch_task`（F-13，ADR-013）

| 字段 | 类型 | 约束 / 默认 | 说明 |
|---|---|---|---|
| `id` | BIGINT | PK, AUTO_INCREMENT | 任务 ID |
| `task_no` | VARCHAR(32) | NOT NULL, UNIQUE | 任务编号（DT 前缀） |
| `plan_id` | BIGINT | NOT NULL | 来源调度方案 ID |
| `item_id` | BIGINT | NULL | 来源方案明细 ID |
| `vehicle_id` | BIGINT | NOT NULL | 调度车辆 ID |
| `from_area_id` / `to_area_id` | BIGINT | NOT NULL | 调出/调入站点 ID |
| `assignee_id` | BIGINT | NULL | 执行人用户 ID |
| `status` | VARCHAR(20) | NOT NULL | `PENDING`、`IN_PROGRESS`、`COMPLETED`、`FAILED` |
| `created_by` | BIGINT | NULL | 创建人 |
| `started_at` / `finished_at` | DATETIME(3) | NULL | 开始/完成（或失败）时间 |
| `result_remark` | VARCHAR(500) | NULL | 执行结果或失败原因 |
| `created_at` / `updated_at` | DATETIME(3) | 默认当前时间 | 时间戳 |

索引：`uk_task_no(task_no)`、`idx_plan(plan_id)`、`idx_status_created(status, created_at)`、`idx_vehicle(vehicle_id)`、`idx_assignee_status(assignee_id, status)`。完成任务时事务内行锁车辆行，仅当车辆仍为 `AVAILABLE` 且 `current_area_id = from_area_id` 时将其 `current_area_id` 更新为 `to_area_id`；站点库存仍由 `biz_vehicle.current_area_id/status` 派生。

### 10.2 字段补充

- `biz_battery.battery_level TINYINT UNSIGNED NULL`：电池当前电量 0～100（Q-16）。`biz_battery.status` 枚举定稿为 `IDLE/IN_USE/CHARGING/FAULT/RETIRED`；换电时旧电池置 `IDLE`、新电池置 `IN_USE`，并同步更新前后电池电量。
- `biz_work_order.verify_result VARCHAR(20) NULL`：验收结论 `PASS/FAIL/SCRAP`（Q-11）；`FAIL` 退回 `REPAIRING`，`SCRAP` 工单 `COMPLETED` 且车辆 `DISABLED`。
- `biz_fault_report` 不新增字段：同车已有未完成工单时新上报状态置 `IN_WORK_ORDER`，关联关系记录在 `biz_operation_log`（`biz_type=WORK_ORDER`、`action=APPEND_REPORT`、备注含故障上报 ID）。

### 10.3 状态枚举定稿（ADR-012）

- 车辆：`AVAILABLE`、`RESERVED`、`IN_USE`、`FAULT`、`MAINTENANCE`、`CHARGING`、`DISABLED`（保留代码值 `MAINTENANCE`）。
- 工单：`PENDING`、`ASSIGNED`、`REPAIRING`、`PENDING_VERIFY`、`COMPLETED`（保留代码值 `PENDING_VERIFY`）。
- 故障上报：`SUBMITTED`、`IN_WORK_ORDER`、`CLOSED`。
- 配置：`sys_config` 暂不接入业务阈值，阈值由 `app.*` 配置/环境变量提供。

### 10.4 权限种子补充（V2，幂等）

新增权限码：`workorder:verify`、`dispatch:task`、`dispatch:execute`、`audit:read`、`demo:reset`；预置默认角色 `USER/MAINTENANCE/OPERATOR/ADMIN` 及角色-权限矩阵（`ADMIN` 由 PermissionService 放行全部权限）。
