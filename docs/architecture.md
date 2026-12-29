# 系统架构
> 最后更新：2026-12-25｜对应决策：ADR-001～ADR-011（均已批准）

## 1. 架构概览
```mermaid
flowchart LR
    U[师生用户] --> FE[Vue3 前端 SPA]
    O[运维/运营/管理员] --> FE
    subgraph FE["Vue3 前端"]
      STU[师生端页面]
      ADM[管理后台页面]
      MAPC[高德地图组件]
    end
    FE -->|REST/JSON + JWT| NG[Nginx]
    FE -.高德 JS API 2.0.-> AMAP[高德地图服务]
    NG -->|/api 反向代理| SEC
    subgraph BE["Spring Boot 单体应用"]
      SEC[Spring Security + JWT] --> CTRL[Controller]
      CTRL --> SVC[应用服务 + 领域规则]
      SVC --> MAPPER[MyBatis-Plus Mapper]
      JOB[Spring Task] --> SVC
    end
    MAPPER --> DB[(MySQL)]
    SVC --> CACHE[缓存访问] --> REDIS[(Redis 读缓存)]
    SVC --> FS[(本地文件目录)]
```

系统采用**前后端分离的单体模块化架构**：

- **前端**：Vue3 SPA，分为师生端和管理后台；通过 Axios 调用后端 REST 接口；高德地图 Web JS API 2.0 直接在前端加载，用于校园地图展示、车辆点位和围栏覆盖层。
- **接入层**：Nginx 托管前端构建产物并反向代理 `/api` 到 Spring Boot；部署为单台 Linux 服务器（ADR-011，**由用户手动部署，AI 不执行上线操作**）。
- **后端**：Spring Boot 单体应用，按业务模块划分包结构，模块内使用 Controller → 应用服务 → 领域规则 → MyBatis-Plus Mapper 的分层；跨模块只通过应用服务接口调用，不直接操作其他模块的 Mapper。
- **数据层**：MySQL 是唯一事实来源；Redis 仅作为可降级的读缓存（ADR-006）；故障/巡检等照片存本地文件目录（ADR-010），数据库只保存路径和元数据。
- **外部服务**：高德地图在前端用于显示和可选定位；一期不调用高德 Web 服务 API，不接真实车载设备、MQTT、BMS 或支付/短信服务。车辆状态由后台模拟任务、人工录入/导入和预留的上报服务提供（ADR-002）。
- **专项能力**：本系统不涉及 RAG、Memory、Agent、LLM，不设计相关运行时、知识库、向量库或工具调用。地图与空间判定作为本项目专项设计见第 8 节。

## 2. 技术栈
| 层 | 技术 | 职责 | 依据（ADR） |
|---|---|---|---|
| 前端框架 | Vue3 + Vite + Vue Router + Pinia | SPA 页面、路由与权限守卫、全局登录态和筛选状态 | ADR-001；Vite/Router/Pinia 为 L1 基础设施 |
| 前端 UI | Element Plus | 管理后台和师生端组件、表单与表格 | ADR-001 |
| 网络请求 | Axios | HTTP 封装、JWT 请求头、401/403 拦截 | ADR-001、ADR-007 |
| 数据可视化 | ECharts | 运营看板指标卡与图表 | ADR-001 |
| 地图 | 高德 Web 端 JS API 2.0 | 校园地图展示、车辆点位、围栏覆盖层、可选定位 | ADR-003 |
| 后端语言/框架 | Java + Spring Boot | REST API、事务、校验、安全整合、定时任务 | ADR-001 |
| 持久层 | MyBatis-Plus | CRUD、分页、条件查询、SQL 控制 | ADR-001 |
| 数据库 | MySQL | 用户、车辆、区域、预约租还、工单、调度、告警等业务数据 | ADR-001 |
| 缓存 | Redis | 车辆实时快照、站点库存汇总、看板的短时读缓存，故障时降级到数据库 | ADR-006 |
| 认证安全 | Spring Security + JWT + BCrypt | 登录认证、RBAC 权限控制、密码哈希 | ADR-001、ADR-007 |
| 定时任务 | Spring Task | 预约超时释放、模拟状态生成、违规扫描、调度建议等短任务 | ADR-009 |
| 文件存储 | 本地文件目录 | 故障/巡检照片等文件，数据库保存元数据与路径 | ADR-010 |
| 构建与测试 | Maven、JUnit 5、Postman、JMeter | 构建、单元/冒烟测试、接口调试、并发压力测试 | ADR-001；JUnit 5 为 L1 基础设施 |
| 部署 | Linux + Nginx | 运行后端、托管前端静态资源、反向代理、HTTPS 终止；由用户手动部署 | ADR-011 |

版本基线在 T-012 锁定并验证兼容性；上表不引入 RAG、LLM、Agent、向量数据库、消息队列、微服务、搜索引擎或支付/短信组件。

## 3. 目录结构与模块职责
规划目录如下（包名中的 `<base>` 在工程初始化时确定；目录为设计约定，不是已存在的代码）：

```text
backend/
  src/main/java/<base>/
    common/          统一响应、错误码、分页、校验、时间/坐标工具
    config/          Spring、MyBatis-Plus、Redis、Web/CORS、文件、任务配置
    security/        JWT 过滤器、Token 服务、认证/鉴权入口
    module/
      auth/          登录、用户、角色、权限、菜单
      area/          区域/站点/充电区、围栏与空间服务
      vehicle/       车辆、电池、状态接入与实时快照
      rental/        预约、租车、还车
      maintenance/   故障上报、巡检、维修工单、换电
      dispatch/      站点库存、自动调度建议
      safety/        违停与充电安全告警
      dashboard/     运营统计与看板查询
      file/          文件上传、元数据与鉴权访问
    job/             Spring Task 定时任务
  src/main/resources/
    application.yml、application-dev.yml、application-prod.yml
    mapper/          需要手写 SQL 时的 Mapper XML
frontend/
  src/
    api/             按模块封装的 Axios 请求
    stores/          Pinia 登录态、权限、字典、筛选状态
    router/          路由表与权限守卫
    layouts/         管理后台与师生端布局
    views/
      student/       车辆查询、地图、预约、租还、报修、我的记录
      admin/         基础数据、运维、调度、监管、看板
    components/
      map/           高德地图组件、点位与围栏图层
      charts/        ECharts 封装组件
    utils/           时间、坐标、下载、校验工具
docs/                需求、决策、任务、架构、数据库、接口等文档
```

| 模块 / 目录 | 职责 | 依赖 |
|---|---|---|
| `common` | 统一响应体、错误码、分页对象、参数校验、时间与坐标工具、常量 | 无业务依赖 |
| `config` | Spring、MyBatis-Plus、Redis、Web/CORS、文件上传、Spring Task 配置 | `common` |
| `security` | JWT 解析与校验、认证过滤器、未认证/无权限处理器 | `common`、`config` |
| `module/auth` | 登录、当前用户、用户/角色/权限/菜单管理（F-12） | `security`、`common` |
| `module/area` | 站点/停车/禁停/充电区域 CRUD；GCJ-02 围栏点/多边形判定（F-02） | `common` |
| `module/vehicle` | 车辆、电池档案；状态接收/模拟写入；实时快照与筛选（F-01、F-08 车辆侧） | `area`、`common` |
| `module/rental` | 预约、超时释放、开始/结束用车、还车位置校验、并发控制（F-03、F-04） | `vehicle`、`area`、`common` |
| `module/maintenance` | 故障上报、巡检记录、维修工单与状态留痕、换电记录（F-05～F-08） | `vehicle`、`file`、`common` |
| `module/dispatch` | 站点库存汇总、规则化调度建议、方案确认/驳回（F-09） | `vehicle`、`area`、`common` |
| `module/safety` | 违停识别、人工充电异常登记、告警处理（F-10；F-14 仅在批准后扩展） | `vehicle`、`area`、`common` |
| `module/dashboard` | 使用率、故障频次、站点供需、工单/调度统计的只读查询（F-11） | 各业务模块查询服务 |
| `module/file` | 文件上传、类型/大小校验、随机命名、元数据、鉴权下载（ADR-010） | `common`、`config` |
| `job` | 预约超时、模拟状态、违规扫描、调度建议生成等短任务（ADR-009） | `rental`、`vehicle`、`safety`、`dispatch` |
| `frontend/src/views/student` | 师生端页面（F-01、F-03、F-04、F-05） | `frontend/src/api`、`stores`、`components/map` |
| `frontend/src/views/admin` | 管理后台页面（F-02、F-05～F-12） | `frontend/src/api`、`stores`、`components/map`、`charts` |
| `frontend/src/components/map` | 高德 JS API 地图容器、点位、围栏、定位；Key 空白时的提示态 | 高德 JS API 2.0 |
| `frontend/src/api`、`stores`、`router` | 请求封装、JWT 存储与拦截、登录态、路由权限 | 后端 REST API |

## 4. 数据模型
完整字段、类型、约束与索引见 **`docs/database.md`**（字段细节以迁移脚本为准）。本节给出 20 张核心表概览；状态类字段的最终枚举以 **Q-11** 等需求确认为准，当前只给出可落地的暂定值。

| 表 | 用途 | 关键字段 | 关系 / 索引 |
|---|---|---|---|
| `sys_user` | 用户账号 | `id`、`username`、`password_hash`、`display_name`、`status` | `uk_username`；`idx_status` |
| `sys_role` | 角色 | `id`、`code`、`name`、`status` | `uk_code` |
| `sys_user_role` | 用户-角色 | `user_id`、`role_id` | 联合主键；`idx_role_id` |
| `sys_permission` | 菜单/接口/按钮权限 | `id`、`code`、`permission_type`、`parent_id`、`route_path` | `uk_code`；`idx_parent_id` |
| `sys_role_permission` | 角色-权限 | `role_id`、`permission_id` | 联合主键；`idx_permission_id` |
| `sys_file` | 本地文件元数据 | `id`、`storage_name`、`relative_path`、`content_type`、`size_bytes`、`uploader_id` | `uk_storage_name`；`idx_uploader_id` |
| `sys_config` | 业务阈值/开关配置 | `id`、`config_key`、`config_value`、`value_type`、`updated_by` | `uk_config_key` |
| `biz_area` | 站点/停车/禁停/充电区域 | `id`、`name`、`area_type`、`boundary_json`、`capacity`、`status` | `idx_area_type_status`；被 `biz_vehicle.current_area_id` 引用 |
| `biz_vehicle` | 车辆与最新状态快照 | `id`、`vehicle_no`、`status`、`battery_level`、`longitude`、`latitude`、`location_updated_at`、`data_source`、`fault_flag`、`current_battery_id`、`current_area_id` | `uk_vehicle_no`；`uk_current_battery_id`（可空）；`idx_current_area_id`；`idx_status`；`idx_location_updated_at` |
| `biz_battery` | 电池档案 | `id`、`battery_no`、`status`、`remark` | `uk_battery_no` |
| `biz_battery_swap` | 换电记录 | `id`、`vehicle_id`、`old_battery_id`、`new_battery_id`、`operator_id`、`swap_time` | `idx_vehicle_time`；`idx_old_battery`；`idx_new_battery` |
| `biz_reservation` | 预约记录 | `id`、`user_id`、`vehicle_id`、`status`、`reserved_at`、`expires_at`、`active_vehicle_id` | `uk_active_vehicle`（可空）；`idx_user_created`；`idx_expire` |
| `biz_rental` | 租车/还车记录 | `id`、`user_id`、`vehicle_id`、`reservation_id`、`status`、`start_time`、`end_time`、`active_vehicle_id` | `uk_active_vehicle`（可空）；`idx_user_start`；`idx_vehicle_start` |
| `biz_fault_report` | 故障上报 | `id`、`reporter_id`、`vehicle_id`、`fault_type`、`description`、`photo_file_id`、`status`、`reported_at` | `idx_vehicle_reported`；`idx_status` |
| `biz_inspection` | 巡检记录 | `id`、`inspector_id`、`vehicle_id`、`inspection_result`、`issue_description`、`photo_file_id` | `idx_vehicle_time`；`idx_inspector_time` |
| `biz_work_order` | 维修工单 | `id`、`work_order_no`、`vehicle_id`、`source_type`、`source_id`、`status`、`assignee_id`、`repair_result` | `uk_work_order_no`；`idx_vehicle_created`；`idx_assignee_status`；`idx_source` |
| `biz_dispatch_plan` | 调度方案头 | `id`、`plan_no`、`status`、`generated_at`、`confirmed_by`、`rejected_by`、`reject_reason` | `uk_plan_no`；`idx_status_generated` |
| `biz_dispatch_plan_item` | 调度方案明细（每行一辆建议调度车辆） | `id`、`plan_id`、`from_area_id`、`to_area_id`、`vehicle_id`、`reason` | `uk_plan_vehicle`；`idx_route` |
| `biz_alert` | 违停/充电安全告警 | `id`、`alert_type`、`vehicle_id`、`area_id`、`rental_id`、`longitude`、`latitude`、`status`、`handled_by` | `idx_status_detected`；`idx_vehicle_detected`；`idx_type_detected` |
| `biz_operation_log` | 业务留痕（工单状态、方案确认/驳回等） | `id`、`biz_type`、`biz_id`、`action`、`from_status`、`to_status`、`operator_id`、`remark` | `idx_biz`（`biz_type,biz_id,created_at`）；`idx_operator_time` |

数据模型约定：

- 主键统一使用 `BIGINT` 自增；时间使用 `DATETIME(3)`；坐标使用 GCJ-02 经纬度，`DECIMAL(10,7)`；围栏以 GCJ-02 顶点数组存入 `biz_area.boundary_json`。
- `biz_reservation.active_vehicle_id`、`biz_rental.active_vehicle_id` 仅在记录处于有效/进行中状态时等于 `vehicle_id`，结束后置 `NULL`；可空唯一索引用于保证同一车辆只有一条有效记录，跨表状态互斥由事务 + 车辆状态更新保证（ADR-005）。
- 站点库存不建冗余库存表：按 `biz_vehicle.current_area_id` 和 `status` 汇总；在车辆位置、还车、调度等写入时更新 `current_area_id`。
- 未批准功能（F-13 调度任务、F-14 预警规则、F-15 通知、F-16 多校区）不纳入本期表结构；若批准，需通过新的迁移脚本追加 `biz_dispatch_task`、告警规则/通知等表。
- 数据范围（按区域/站点隔离）待 Q-09 确认；当前先通过功能权限与“本人数据”校验实现，区域数据范围字段留待需求确认后追加。

## 5. 接口契约
完整接口清单、请求/响应字段与错误码见 **`docs/api.md`**（细节以代码 / OpenAPI 为准）。通用约定如下：

- Base URL：`/api/v1`；JSON 编码 UTF-8；文件上传使用 `multipart/form-data`。
- 认证：除 `/auth/login` 外均需 `Authorization: Bearer <JWT>`；角色权限待 Q-09 确认，接口按权限码控制。
- 统一响应：成功 `{ "code": 0, "message": "ok", "data": ..., "requestId": "..." }`；失败使用 HTTP 状态码 + `{ "code": 错误码, "message": "...", "requestId": "...", "details": ... }`。
- 错误码：`0` 成功；`40001` 参数校验失败；`40101` 未认证/Token 无效或过期；`40301` 无权限；`40401` 资源不存在；`40901` 资源被占用或并发冲突；`40902` 状态流转不允许；`42201` 业务规则不满足；`50000` 服务内部错误。
- 分页：请求 `page`（默认 1）、`size`（默认 20，上限 100）；响应 `{ "list": [], "total": 0, "page": 1, "size": 20 }`。
- 时间：ISO-8601 带 `+08:00`；坐标：GCJ-02 经纬度；ID：JSON 数字（BIGINT）。

| 方法 | 路径 | 请求 | 响应 | 错误码 |
|---|---|---|---|---|
| POST | `/auth/login` | `{username, password}` | `{token, expiresAt, user, roles, permissions}` | 40001、40101、40301 |
| GET | `/vehicles/live` | 查询 `areaId`、`status`、`batteryMin`、`batteryMax`、`updatedAfter` | `VehicleLiveVO[]` | 40001、40101 |
| POST | `/reservations` | `{vehicleId}` | `ReservationVO` | 40001、40101、40401、40901、40902 |
| POST | `/rentals` | `{vehicleId, reservationId?}` | `RentalVO` | 40001、40101、40401、40901、40902、42201 |
| POST | `/rentals/{id}/finish` | `{longitude, latitude}` | `{rental, areaId, allowed, alertId?}` | 40001、40101、40301、40401、40902 |
| POST | `/fault-reports` | `{vehicleId, faultType, description, longitude?, latitude?, photoFileId?}` | `FaultReportVO` | 40001、40101、40401 |
| POST | `/work-orders/{id}/transitions` | `{action, repairResult?, remark?}` | `WorkOrderVO` | 40001、40101、40301、40401、40902、42201 |
| POST | `/battery-swaps` | `{vehicleId, oldBatteryId, newBatteryId, oldBatteryLevel?, newBatteryLevel?, areaId?, longitude?, latitude?, remark?}` | `BatterySwapVO` | 40001、40101、40301、40401、40901 |
| POST | `/dispatch/plans/generate` | `{areaIds?, ruleOverrides?}` | `{plan: DispatchPlanVO 或 null, message}` | 40001、40101、40301、42201 |
| POST | `/dispatch/plans/{id}/confirm` | `{remark?}` | `DispatchPlanVO` | 40101、40301、40401、40902 |
| GET | `/alerts` | 查询 `alertType`、`status`、`vehicleId`、`areaId`、时间范围 | 分页 `AlertVO` | 40001、40101、40301 |
| POST | `/alerts/{id}/handle` | `{status, handleResult?}` | `AlertVO` | 40001、40101、40301、40401、40902 |
| GET | `/dashboard/overview` | 查询 `startDate`、`endDate`、`areaId?` | `DashboardOverviewVO` | 40001、40101、40301 |
| POST | `/files` | `multipart/form-data: file` | `FileVO` | 40001、40101、40301、42201 |

管理端基础 CRUD（`/users`、`/roles`、`/areas`、`/vehicles`、`/batteries`）、文件下载、完整请求/响应 DTO 和条件接口（F-13 等）见 `docs/api.md`。

## 6. 核心流程
1. **登录与鉴权**
   - 用户提交账号密码 → `Spring Security` 进行 BCrypt 校验 → 检查账号状态 → 生成 JWT（含用户 ID、用户名、角色，建议有效期 2 小时，待确认）→ 返回 Token 与用户/权限信息；前端存于 `Pinia + sessionStorage`。
   - 后续请求携带 `Authorization: Bearer` → JWT 过滤器验签、验过期 → 加载用户状态与权限 → 通过则进入 Controller，未登录/失效返回 `40101`，无权限返回 `40301`；注销由前端丢弃 Token（ADR-007，无服务端黑名单）。

2. **车辆状态模拟/接入、实时刷新与围栏**
   - 后台 `Spring Task` 模拟任务按可配置周期生成车辆位置、电量、故障变化 → 调用车辆状态服务 → 校验车辆、更新 `biz_vehicle` 最新字段（`data_source=SIMULATED`）、按区域围栏更新 `current_area_id` → 失效 Redis 读缓存。
   - 运维也可通过受保护的 `/vehicles/{id}/status` 手工录入；真实设备接入不在本期（ADR-002）。
   - 前端每 5 秒（建议，Q-03 待确认）轮询 `/vehicles/live`，页面隐藏时暂停 → 后端优先读 Redis 快照，未命中/Redis 异常回退 MySQL → 返回 GCJ-02 点位 → 前端高德 JS API 渲染车辆点位与 `biz_area` 围栏。Key/安全密钥未配置时地图组件显示提示态，车辆列表仍可使用。

3. **预约—租车—还车（核心交易流程）**
   - **预约**：师生 `POST /reservations {vehicleId}` → 服务开启事务，对车辆做行锁/条件更新并校验 `status=AVAILABLE` 且无有效预约/租车 → 将车辆置为 `RESERVED`，写入 `biz_reservation`（`status=ACTIVE`、`expires_at`、`active_vehicle_id=vehicle_id`）→ 提交。冲突返回 `40901`。
   - **超时释放**：`Spring Task` 扫描 `status=ACTIVE` 且 `expires_at` 已过的预约 → 事务内复核并置 `EXPIRED`、清空 `active_vehicle_id`，仅当车辆仍为 `RESERVED` 时恢复 `AVAILABLE`。
   - **开始用车**：师生 `POST /rentals {vehicleId, reservationId?}` → 事务内校验预约归属/状态（若有）与车辆状态 → 车辆置为 `IN_USE`，预约标记 `CONVERTED` 并清空活动键，新增 `biz_rental`（`IN_PROGRESS`、`active_vehicle_id=vehicle_id`）→ 提交；冲突返回 `40901`，非法状态返回 `40902`。
   - **还车**：师生 `POST /rentals/{id}/finish {longitude, latitude}` → 事务内结束租车（`COMPLETED`、清空活动键），按 `biz_area` 围栏 + 容差判定归还位置 → 更新车辆 `current_area_id` 和状态（状态规则待 Q-11）→ 如不在允许停车区/位于禁停区，按 Q-08 确认规则创建 `biz_alert`（`ILLEGAL_PARKING`）并返回提示 → 提交。
   - 异常：重复操作返回 `40902`；车辆已被占用返回 `40901`；位置非法返回 `40001`；权限/归属不符返回 `40301`。

4. **故障上报—维修工单—验收**
   - 师生/运维 `POST /fault-reports` → 校验车辆与字段、保存故障上报（可关联 `sys_file` 照片）→ 运营端可查。
   - 运维/调度创建工单 `POST /work-orders`（来源可关联故障上报/巡检或人工）→ 指派 → 通过 `/work-orders/{id}/transitions` 执行状态动作（暂定：待受理→已指派→维修中→待验收→已完成）→ 每次变化写入 `biz_operation_log`（操作人、时间、前后状态）→ 完成时填写维修结果。
   - 是否自动建单、何时把车辆置为故障/维修、验收后是否自动恢复可用按 **Q-11** 确认；服务层预留状态变更钩子，未确认前不默认自动执行不可逆动作。

5. **巡检与电池更换**
   - 运维 `POST /inspections` 保存巡检记录（车辆、结果、问题描述、照片）→ 异常记录进入处理范围；是否自动/一键转维修工单待 Q-11。
   - 运维 `POST /battery-swaps` → 事务内校验车辆与前后电池、保存换电记录 → 更新 `biz_vehicle.current_battery_id`（唯一约束防止同一电池绑定多车）→ 记录操作人、时间、位置；按车辆/电池查询历史。

6. **站点库存—自动调度方案**
   - 运营人员触发 `POST /dispatch/plans/generate`（或经确认后的定时触发）→ 读取站点库存（按 `biz_vehicle.current_area_id` 与状态聚合）、站点容量/阈值（`sys_config`）→ 按 ADR-008 规则计算缺口/盈余并选取可调车辆 → 生成 `DRAFT` 方案及 `biz_dispatch_plan_item`（每行一辆车，含调出/调入站点、原因）→ 记录生成依据。
   - 调度员查看、调整、确认或驳回 → 写 `biz_operation_log`；方案仅作为建议，不自动执行、不自动修改车辆位置（ADR-008）。如 F-13 经确认纳入，确认后可生成调度任务（条件设计，不在本期核心流程）。

7. **停车规范与充电安全监管**
   - 车辆在还车时及 Spring Task 周期扫描时，将 GCJ-02 位置与允许停车/禁停/充电区域围栏比对（带容差）→ 命中违规规则时生成 `biz_alert`（`ILLEGAL_PARKING` / `CHARGING_ANOMALY`）→ 运维/管理员复核、处理或撤销 → 记录处理人、时间、结果。
   - 人工巡检发现的充电异常通过受保护的告警登记接口写入；本期不接入 BMS/充电桩传感器，不覆盖私人车辆与宿舍“飞线充电”（ADR-002、Q-07）。

8. **运营数据看板**
   - 运营人员选择时间范围、区域 → `GET /dashboard/overview` → 后端按确认口径聚合租还、故障工单、站点/车辆、调度等数据（可按区域过滤，索引化 SQL）→ 可选 Redis 短缓存 → 返回指标卡与图表数据 → 前端 ECharts 展示；空数据返回 0/空数组。指标口径待 Q-10 确认，未确认前以配置/文档标注为准。

## 7. 横切设计

### 7.1 认证与权限
- **认证**：Spring Security + 无状态 JWT；BCrypt 校验密码；`Authorization: Bearer` 传递；Token 含 `sub`（用户 ID）、`username`、`roles`、`iat`、`exp`；密钥与有效期通过环境变量/配置注入（建议 2 小时，待确认）。
- **权限**：RBAC（`sys_user`、`sys_role`、`sys_permission`、`sys_user_role`、`sys_role_permission`）；接口/菜单按权限码控制；`@PreAuthorize` 或等价授权器校验。角色清单、教师/学生是否拆分、区域数据范围按 **Q-09** 确认；当前设计只假定“管理员/运维/调度/师生”能力由角色配置，不将其写成固定枚举。
- **数据归属**：师生只能访问本人预约、租车、故障上报等数据（Service 层校验 `user_id`）；运维/调度/管理员按授权范围访问；区域数据范围字段待 Q-09 后追加迁移。
- **账号状态**：每次认证请求校验用户 `status`；禁用账号不能继续访问；角色/权限变更后重新登录刷新前端菜单（F-12 验收）。
- **安全边界**：不记录明文密码或 Token；前端不存 refresh token；公网部署必须 HTTPS（ADR-007、ADR-011）；高德 Key/安全密钥通过前端环境变量注入，空占位可用，不提交真实密钥。

### 7.2 异常处理
- 全局异常处理器统一捕获参数校验、认证/授权、资源不存在、业务冲突、状态非法、文件校验和系统异常，输出统一错误体 `{code,message,requestId,details?}`。
- 业务异常使用明确业务码（`40901` 冲突、`40902` 状态不允许、`42201` 业务规则不满足）；数据库/内部异常返回 `50000` 并记录完整堆栈到服务端日志，不向前端暴露堆栈和 SQL。
- 事务方法遇运行时异常回滚；预约/租车/换电/调度确认等关键写操作在事务提交后才刷新/失效缓存。
- 并发冲突由数据库约束/条件更新捕获并转换为 `40901/40902`；不依赖 Redis 锁。

### 7.3 日志
- 后端使用 SLF4J + Logback，统一日志格式包含时间、级别、线程、`requestId`、用户 ID（可用时）、类名和消息；请求入口生成/透传 `requestId`，响应头返回。
- 记录登录成功/失败、关键业务状态变更、定时任务执行结果、外部服务（地图）配置缺失提示和异常摘要；**禁止**记录明文密码、完整 Token、真实高德 Key/安全密钥。
- 日志按日期/大小滚动并按环境配置级别；开发环境可读文本，生产环境保留结构化字段便于检索。业务留痕写入 `biz_operation_log`（工单状态、方案确认/驳回、告警处理等）；完整安全审计日志、保留期限待 **Q-14** 确认（当前不将其宣称为已实现的安全审计系统）。

### 7.4 配置
- 后端使用 Spring Profiles（dev/test/prod）隔离环境；数据库、Redis、JWT 密钥/有效期、文件根目录、上传限制、Spring Task 开关/间隔等通过 `application-*.yml` + 环境变量注入；仓库只提交 `.env.example`/配置模板，不提交真实密钥。
- 前端使用 `import.meta.env`/`.env.*`；高德配置预留空占位：
  - `VITE_AMAP_JS_KEY`（Web 端 JS API Key）
  - `VITE_AMAP_SECURITY_CODE`（安全密钥，按高德文档要求配合使用）
  - 校园中心点、初始缩放和校园边界（参数待用户补充；无值时使用占位提示态，不阻塞其他业务）
- 业务规则阈值建议在 `sys_config` 中维护而非硬编码：预约保留分钟数、围栏容差、车辆低电量/离线阈值、调度缺车/堆积阈值等；具体键名和默认值待 Q-03、Q-04、Q-06、Q-11 确认后填写。基础设施配置留在 `application-*.yml`，业务配置入 `sys_config`，变更记录 `updated_by/updated_at`。

### 7.5 缓存
- Redis 仅作 cache-aside 读缓存（ADR-006），不存唯一事实、不做分布式锁、不存刷新令牌/会话；Redis 连接异常时记录告警并回退数据库，不使业务请求失败。
- 初始缓存键与 TTL（可配置，T-050 调整）：
  - `ebike:live:{vehicleId}`：车辆实时快照，TTL 10 秒；状态更新后失效/覆盖。
  - `ebike:inventory:areas`：站点库存汇总，TTL 10 秒；车辆状态/区域变化后失效；调度方案生成等写路径直接读数据库，不依赖缓存。
  - `ebike:dashboard:overview:{startDate}:{endDate}:{areaId}`：看板聚合结果，TTL 60 秒，仅缓存读结果。
- 缓存键集中管理；对空值不长期缓存，避免穿透；调度/预约/还车等关键一致性操作不以缓存结果做判断。

### 7.6 事务与并发
- 预约、开始/结束用车、工单状态变更、换电、调度方案确认/驳回均在 MySQL 事务内完成；对车辆状态使用条件更新/行锁，`active_vehicle_id` 可空唯一键作为数据库兜底（ADR-005）。
- 重复提交通过“状态前置条件 + 受影响行数校验”识别，返回 `40902/40901`；不引入 Redis 分布式锁（ADR-006）。
- 文件上传先写本地临时/目标文件、再保存 `sys_file` 元数据；失败时清理临时文件，避免出现有记录无文件或可被用户控制路径；具体实现为 L1 细节，测试覆盖非法类型/超限/未授权访问。

## 8. 专项设计（按需）

### 8.1 地图与空间设计（本项目适用）
- **地图服务与加载**：前端使用高德 Web 端 JS API 2.0 加载锦江学院校内地图，用于地图展示、车辆点位、区域围栏和可选定位。Key/安全密钥先以空占位环境变量提供；两者均未配置时地图区域显示“地图未配置”提示态，车辆列表/预约等不依赖地图渲染的功能保持可用。真实值由用户补充，不入库、不入 Git。
- **坐标系与数据**：全系统统一使用 GCJ-02（高德坐标）。区域围栏以 GCJ-02 顶点数组存入 `biz_area.boundary_json`；如接入 WGS84 原始 GPS，先按高德官方能力转换为 GCJ-02 再存储/展示；一期模拟数据直接生成 GCJ-02 点。具体中心点、边界、缩放和容差待用户提供并写入配置。
- **围栏判定**：后端 `module/area` 提供点是否在多边形内/外的判定，并按 `sys_config` 的容差（建议 10–20 米，Q-08 待确认）处理边界漂移；还车和违规扫描以服务端判定为准；前端用高德 Polygon 展示，仅作可视化，不作为数据正确性的唯一依据。误判可由运维在告警处理中人工复核/撤销。
- **模拟与真实接入边界**：`Spring Task` 在配置的校园范围内生成模拟位置、电量和故障数据并标注 `data_source=SIMULATED`；保留 `POST /vehicles/{id}/status` 供后续真实设备/平台适配。一期不接 MQTT、硬件网关、BMS 或充电桩控制，不调用高德 Web 服务 API（无地址解析/路线规划需求）；如后续需要，再新增 ADR 评估服务 Key、配额与依赖。
- **用户定位与隐私**：如使用高德定位插件获取师生当前位置，仅在授权后使用、前端临时使用，不落库；拒绝授权时可手动选择站点/区域。个人位置数据的保存/脱敏规则待 Q-14 确认。
- **待确认参数**：校园中心点/初始缩放/校园边界、高德 Key 与安全密钥、API 配额/费用、刷新/超时、围栏容差（T-007、T-023/T-043 验证）。

### 8.2 RAG
不适用。本系统没有文档知识库、资料问答或检索需求，不需要文档解析、切片、Embedding、向量数据库、BM25/混合检索、Reranker 或检索评估；不引入相应组件。

### 8.3 Memory
不适用。本系统没有对话式短期/长期记忆、历史摘要、用户画像、记忆召回或过期管理；登录态仅由 JWT 与前端会话维护，业务数据是结构化数据库记录，不属于 Memory 层。

### 8.4 Agent
不适用。本系统没有 Agent Runtime、Tools、State、Lifecycle、Events、Permission、Skills，也不做自主规划、工具调用或自动执行；调度方案必须人工确认后执行，不引入 LLM 或 Agent 框架。

## 9. 已批准决策映射
| ADR | 落实到的模块 / 文件 |
|---|---|
| ADR-001 技术栈清理与最终技术基线 | 全项目技术栈；`backend/` 的 Spring Boot + MyBatis-Plus 结构、`frontend/` 的 Vue3 结构；`docs/architecture.md` 第 2～3 节；T-012 版本锁定 |
| ADR-002 车辆状态数据接入与模拟策略 | `module/vehicle`、`job` 的车辆模拟任务（`VehicleSimulationJob` 规划）、`biz_vehicle`、`POST /vehicles/{id}/status`、`docs/api.md` 车辆接口；T-021、T-055 |
| ADR-003 校内地图底图与围栏判定方案（高德） | `frontend/src/components/map`、`module/area` 围栏服务、`module/safety`、`biz_area`、前端 `.env` 高德空占位、`docs/architecture.md` 8.1；T-007、T-019、T-022、T-029、T-035、T-036 |
| ADR-004 实时刷新通信方式 | `module/vehicle` 的 `/vehicles/live` 轮询接口、前端轮询封装与页面隐藏暂停、Redis 快照缓存；T-021、T-035、T-050 |
| ADR-005 预约/租还并发控制 | `module/rental` 服务层事务与条件更新、`biz_reservation.active_vehicle_id`、`biz_rental.active_vehicle_id` 可空唯一索引、`40901/40902` 冲突语义；T-023、T-044 |
| ADR-006 Redis 使用边界与缓存策略 | `config` 的 Redis 配置、`common` 缓存访问封装、`ebike:*` 缓存键与 TTL、`module/vehicle`/`module/dashboard` 读路径、失败回退；T-021、T-031、T-050 |
| ADR-007 JWT 登录会话与令牌策略 | `security` 的 JWT 过滤器/Token 服务、`module/auth`、`sys_user`/`sys_role`/`sys_permission`、`/auth/*` 接口、前端 `Pinia + sessionStorage`；T-018、T-034 |
| ADR-008 自动调度建议生成策略 | `module/dispatch` 规则服务、`biz_dispatch_plan`、`biz_dispatch_plan_item`、`sys_config` 阈值、`/dispatch/plans/*` 接口；T-027、T-038 |
| ADR-009 后台定时任务与看板统计计算方案 | `job` 包（预约超时、模拟状态、违规扫描、调度触发等短任务）、`module/dashboard` 按需 SQL 聚合、Redis 短缓存；T-021、T-027、T-030、T-031、T-050 |
| ADR-010 文件存储方案 | `module/file`、`sys_file`、本地文件根目录配置、鉴权文件访问、备份纳入部署手册；T-020、T-047、T-048 |
| ADR-011 部署拓扑、备份与运行环境 | Linux + Nginx + MySQL + Redis 单机拓扑、环境变量模板与备份清单、`docs/architecture.md` 部署约束；部署执行归用户手动，AI 不执行；T-047～T-052（标记用户手动） |

---

**拆分文档**：

- 数据库详细设计：`docs/database.md`
- 接口详细契约：`docs/api.md`

**本阶段未决事项**：高德 Key/安全密钥、校园中心点/边界/缩放、API 配额（Q-03/T-007）；需求业务规则 Q-04、Q-06、Q-07、Q-08、Q-09、Q-10、Q-11、Q-12。相关设计已用“暂定/待确认”标注，不将其视为最终业务规则。未发现需要新增的 L2/L3 技术决策。
