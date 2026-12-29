# 接口设计
> 最后更新：2026-12-25｜对应决策：ADR-003、ADR-004、ADR-005、ADR-007、ADR-009、ADR-010

本文件是 `docs/architecture.md` 第 5 节的拆分文档。接口采用 REST/JSON；**字段细节以本文件为设计基线，最终以 OpenAPI/代码为准**。业务规则未确认处（Q-04、Q-06、Q-07、Q-08、Q-09、Q-10、Q-11 等）以“待确认/暂定”标注。

## 1. 通用约定

- **Base URL**：`/api/v1`；Nginx 将 `/api` 反向代理到 Spring Boot。
- **编码**：`application/json;charset=UTF-8`；文件上传使用 `multipart/form-data`。
- **认证**：除 `POST /auth/login` 与 `GET /health` 外，全部接口需要 `Authorization: Bearer <JWT>`。Token 建议有效期 2 小时（待确认），无刷新令牌；注销为前端丢弃 Token（ADR-007）。
- **统一成功响应**：

```json
{
  "code": 0,
  "message": "ok",
  "data": {},
  "requestId": "trace-id"
}
```

- **统一错误响应**（HTTP 状态码 + 业务码）：

```json
{
  "code": 40901,
  "message": "车辆已被预约或占用",
  "requestId": "trace-id",
  "details": null
}
```

- **分页**：请求 `page`（1 起始，默认 1）、`size`（默认 20，最大 100）；响应 `data` 为 `{ "list": [], "total": 0, "page": 1, "size": 20 }`。
- **时间**：ISO-8601 带时区，如 `2026-12-25T19:00:00+08:00`；日期筛选使用 `yyyy-MM-dd`。
- **坐标**：GCJ-02，JSON 字段为数字 `longitude`、`latitude`；多边形 `boundary` 为 `[{lng,lat}, ...]` 顶点数组。
- **响应对象**：下文的 `XxxVO` 为公共数据结构，见第 3 节；未列出的字段不得默认依赖。
- **并发与重复提交**：不引入幂等键；预约、开始/结束用车、工单状态、换电、方案确认/驳回由事务 + 状态前置条件 + 数据库唯一键保证；重复或冲突返回 `40901` 或 `40902`。Redis 不作为计数/锁依据。
- **通用错误**：除登录与健康检查外，下表未逐条列出的接口均可能返回 `40101`（未认证/Token 无效或过期）、`40301`（无权限）、`50000`（服务内部错误）；`40001` 用于参数格式/校验错误。下表“错误码”列主要列业务特有错误。
- **错误信息完整性（ADR-019）**：`message` 返回完整可读原因：参数校验列出全部字段错误（`字段：原因`，`details` 同时给出字段映射）；请求体不可读/字段类型不匹配/缺少参数/类型转换失败会指出具体字段或原因；5xx 返回请求 ID；前端统一展示 `message`（必要时补充 `details`）并区分超时/无法连接/HTTP 网关错误。错误信息不包含密码、Token、高德密钥或堆栈。

### 1.1 错误码

| 业务码 | HTTP 状态 | 含义 | 典型场景 |
|---|---|---|---|
| 0 | 200 | 成功 | 正常返回 |
| 40001 | 400 | 参数校验失败 | 缺字段、格式错误、日期范围非法、文件类型/大小不符 |
| 40101 | 401 | 未认证或 Token 无效/过期 | 无 Token、签名错误、过期、账号不存在 |
| 40301 | 403 | 无权限 | 角色权限不足、非本人数据、账号被停用 |
| 40401 | 404 | 资源不存在 | 车辆/预约/工单/告警 ID 不存在 |
| 40901 | 409 | 资源被占用或并发冲突 | 车辆已被预约/租用、电池已绑定、编号重复 |
| 40902 | 409 | 状态流转不允许 | 非 ACTIVE 预约取消、已结束租车再次结束、工单非法流转 |
| 42201 | 422 | 业务规则不满足 | 还车位置/围栏规则（按 Q-08 确认）、调度无可生成方案、文件数量超限 |
| 50000 | 500 | 服务内部错误 | 未捕获异常、数据库连接失败；不向前端暴露堆栈 |

## 2. 权限码与数据范围（暂定）

- 接口使用 RBAC 权限码控制；**角色清单和角色-权限矩阵待 Q-09 确认**，不在本文固定。建议初始化至少一个管理员角色用于引导配置，其余角色确认后配置。
- 常用权限码：`sys:user:list`、`sys:user:create`、`sys:user:update`、`sys:user:status`、`sys:role:list`、`sys:role:create`、`sys:role:permission`、`sys:permission:list`；`area:read`、`area:manage`；`vehicle:read`、`vehicle:manage`、`vehicle:status:update`；`battery:read`、`battery:manage`；`reservation:self`、`reservation:read`；`rental:self`、`rental:read`；`fault:create`、`fault:read`；`inspection:create`、`inspection:list`；`workorder:create`、`workorder:list`、`workorder:assign`、`workorder:handle`；`batteryswap:create`、`batteryswap:list`；`dispatch:view`、`dispatch:generate`、`dispatch:edit`、`dispatch:confirm`；`alert:list`、`alert:create`、`alert:handle`；`dashboard:view`；`file:upload`、`file:read`。最终权限码在阶段四编码前与 Q-09 一并冻结。
- 当前实现：`V2__seed_permissions.sql` 幂等初始化上述权限目录（`permission_type=API`）；角色由管理员创建，`ADMIN` 引导角色通过全部权限检查；`GET /permissions` 返回平铺列表，可按 `type` 过滤，暂未提供权限项新增/编辑接口。
- 访问范围：师生接口只允许访问本人预约、租车、故障上报等数据（Service 层按 `user_id` 校验）；运维/调度/管理员可访问授权范围内的数据。按区域/站点的数据范围规则待 Q-09 确认；确认前不宣称已实现区域数据隔离。
- 接口返回 `40301` 时不泄露目标资源的具体内容；资源不存在与无权限的区分按实现安全策略处理。

## 3. 公共数据结构

> 所有对象中的时间字段为 ISO-8601 字符串；ID 为 BIGINT 对应的 JSON 数字（如前端需避免大整数精度问题，可按工程约定统一序列化为字符串，L1 实现细节）。

- **`FileVO`**：`id`、`originalName`、`contentType`、`sizeBytes`、`createdAt`。
- **`AreaVO`**：`id`、`name`、`areaType`、`boundary`（`[{lng,lat}]`）、`centerLng`、`centerLat`、`capacity`、`status`、`sortOrder`。
- **`VehicleVO`**：`id`、`vehicleNo`、`status`、`batteryLevel`、`currentBatteryId`、`currentAreaId`、`longitude`、`latitude`、`locationUpdatedAt`、`dataSource`、`faultFlag`、`faultCode`。
- **`VehicleLiveVO`**：`id`、`vehicleNo`、`status`、`batteryLevel`、`longitude`、`latitude`、`locationUpdatedAt`、`dataSource`、`faultFlag`、`currentAreaId`。轮询专用，不含个人数据。
- **`BatteryVO`**：`id`、`batteryNo`、`status`、`remark`。
- **`UserVO`**：`id`、`username`、`displayName`、`status`、`roles`（`[{id, code, name}]`）、`lastLoginAt`。
- **`TokenVO`**：`token`、`expiresAt`、`user`（`UserVO`）、`roles`（`string[]`）、`permissions`（`string[]`）。
- **`ReservationVO`**：`id`、`userId`、`vehicleId`、`areaId`、`status`、`reservedAt`、`expiresAt`、`cancelledAt`、`convertedAt`。
- **`RentalVO`**：`id`、`userId`、`vehicleId`、`reservationId`、`status`、`startAreaId`、`startLng`、`startLat`、`startTime`、`endAreaId`、`endLng`、`endLat`、`endTime`。
- **`RentalFinishVO`**：`rental`（`RentalVO`）、`areaId`、`withinAllowedArea`、`alertId`（可空）、`message`。
- **`FaultReportVO`**：`id`、`reporterId`、`vehicleId`、`faultType`、`description`、`longitude`、`latitude`、`photoFileId`、`reportedAt`、`status`。
- **`InspectionVO`**：`id`、`inspectorId`、`vehicleId`、`areaId`、`inspectionTime`、`inspectionResult`、`issueDescription`、`photoFileId`。
- **`WorkOrderVO`**：`id`、`workOrderNo`、`vehicleId`、`sourceType`、`sourceId`、`description`、`status`、`assigneeId`、`creatorId`、`acceptedAt`、`startedAt`、`completedAt`、`repairResult`、`verifiedBy`、`verifiedAt`。
- **`WorkOrderDetailVO`**：`workOrder`（`WorkOrderVO`）、`logs`（`[{action, fromStatus, toStatus, operatorId, remark, createdAt}]`）。
- **`BatterySwapVO`**：`id`、`vehicleId`、`oldBatteryId`、`newBatteryId`、`oldBatteryLevel`、`newBatteryLevel`、`operatorId`、`areaId`、`longitude`、`latitude`、`swapTime`、`remark`。
- **`DispatchPlanVO`**：`id`、`planNo`、`status`、`triggerReason`、`generatedAt`、`confirmedBy`、`confirmedAt`、`rejectedBy`、`rejectReason`、`items`（`[{id, fromAreaId, toAreaId, vehicleId, reason}]`）。
- **`AlertVO`**：`id`、`alertType`、`vehicleId`、`areaId`、`rentalId`、`longitude`、`latitude`、`detectedAt`、`description`、`status`、`handledBy`、`handledAt`、`handleResult`。
- **`DashboardOverviewVO`**：`period`（`{startDate,endDate}`）、`vehicleUsageRate`、`faultFrequency`、`stationSupplyDemand`（`[{areaId, areaName, capacity, total, available, reserved, inUse, fault, lowBattery}]`）、`workOrderStats`（`{total, pending, repairing, completed}`）、`dispatchStats`（`{planCount, confirmedCount, rejectedCount}`）、`generatedAt`。**指标字段为暂定结构，口径与字段名待 Q-10 确认**。

## 4. 接口清单

### 4.1 认证与用户权限（F-12）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| POST | `/api/v1/auth/login` | JSON：`{username, password}` | `TokenVO` | 40001、40101、40301 | 匿名；账号停用返回 40301 |
| POST | `/api/v1/auth/logout` | 无 | `null` | 40101 | 登录用户；仅返回成功，Token 由前端丢弃（ADR-007） |
| GET | `/api/v1/auth/me` | 无 | `{user, roles, permissions}` | 40101 | 登录用户；刷新当前用户与权限 |
| GET | `/api/v1/users` | Query：`page, size, keyword?, roleCode?, status?` | `Page<UserVO>` | 40001、40301 | `sys:user:list` |
| POST | `/api/v1/users` | JSON：`{username, password, displayName, roleIds}` | `UserVO` | 40001、40901 | `sys:user:create`；账号创建/审核方式待 Q-09，当前由管理员创建 |
| PUT | `/api/v1/users/{id}/roles` | JSON：`{roleIds}` | `UserVO` | 40001、40401 | `sys:user:update`；角色变更后重新登录生效 |
| PUT | `/api/v1/users/{id}/status` | JSON：`{status: 0或1}` | `UserVO` | 40001、40401 | `sys:user:status`；停用后请求校验拒绝 |
| GET | `/api/v1/roles` | Query：`page, size, keyword?` | `Page<RoleVO>` | 40001 | `sys:role:list` |
| POST | `/api/v1/roles` | JSON：`{code, name, description?}` | `RoleVO` | 40001、40901 | `sys:role:create` |
| PUT | `/api/v1/roles/{id}/permissions` | JSON：`{permissionIds}` | `RoleVO` | 40001、40401 | `sys:role:permission` |
| GET | `/api/v1/permissions` | Query：`type?` | `PermissionVO[]`（当前实现为平铺列表，按 sortOrder/id 排序） | 40001 | `sys:permission:list` |

`RoleVO`：`{id, code, name, description, status, permissionIds?}`；`PermissionVO`：`{id, code, name, permissionType, parentId, routePath, sortOrder, status}`。

### 4.2 文件（ADR-010）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| POST | `/api/v1/files` | `multipart/form-data`：`file` | `FileVO` | 40001、40301、42201 | `file:upload`；类型/大小白名单，大小上限待 Q-15；单文件 |
| GET | `/api/v1/files/{id}` | Path：`id` | 二进制文件流（`Content-Type`、`Content-Disposition`） | 40101、40301、40401 | `file:read`；后端鉴权后返回或经 Nginx 内部转发，不公开上传目录 |

### 4.3 区域/站点/围栏（F-02）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| GET | `/api/v1/areas` | Query：`page, size, areaType?, status?, keyword?` | `Page<AreaVO>` | 40001 | `area:read`；登录用户可读启用区域，管理端可读全部 |
| GET | `/api/v1/areas/map` | Query：`areaType?` | `{areas: AreaVO[]}` | 40001 | `area:read`；仅启用的围栏与站点，GCJ-02 |
| POST | `/api/v1/areas` | JSON：`{name, areaType, boundary, capacity?, status?, sortOrder?}` | `AreaVO` | 40001、40901 | `area:manage`；`boundary` 至少 3 个 GCJ-02 顶点，类型暂定 STATION/PARKING/NO_PARKING/CHARGING |
| PUT | `/api/v1/areas/{id}` | 同 POST（`id` 路径） | `AreaVO` | 40001、40401 | `area:manage` |
| PUT | `/api/v1/areas/{id}/status` | JSON：`{status: 0或1}` | `AreaVO` | 40001、40401 | `area:manage`；停用后不再用于新预约/还车/调度 |

### 4.4 车辆、电池与实时状态（F-01、F-08 车辆侧）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| GET | `/api/v1/vehicles/live` | Query：`areaId?, status?, batteryMin?, batteryMax?, updatedAfter?` | `VehicleLiveVO[]` | 40001 | `vehicle:read` 或轮询专用权限；建议前端每 5 秒轮询，页面隐藏暂停（ADR-004） |
| GET | `/api/v1/vehicles` | Query：`page, size, keyword?, areaId?, status?, faultFlag?` | `Page<VehicleVO>` | 40001 | `vehicle:read`；管理端列表 |
| POST | `/api/v1/vehicles` | JSON：`{vehicleNo, currentBatteryId?, currentAreaId?}` | `VehicleVO` | 40001、40901 | `vehicle:manage` |
| PUT | `/api/v1/vehicles/{id}` | JSON：`{currentBatteryId?, currentAreaId?}`（基础信息变更；状态流转走业务接口） | `VehicleVO` | 40001、40401、40901 | `vehicle:manage`；电池唯一绑定冲突返回 40901 |
| POST | `/api/v1/vehicles/{id}/status` | JSON：`{longitude, latitude, batteryLevel, faultFlag, faultCode?, reportedAt, dataSource?}` | `VehicleLiveVO` | 40001、40401 | `vehicle:status:update`；供运维手工录入/后续设备适配，模拟任务走内部服务；`dataSource` 默认 MANUAL，模拟必须 SIMULATED |
| GET | `/api/v1/batteries` | Query：`page, size, keyword?, status?` | `Page<BatteryVO>` | 40001 | `battery:read` |
| POST | `/api/v1/batteries` | JSON：`{batteryNo, status?, remark?}` | `BatteryVO` | 40001、40901 | `battery:manage`；电池编号唯一 |

说明：`/vehicles/{id}/status` 不允许教师/学生调用；模拟任务不经过公网 HTTP 接口，直接调用同一应用服务，避免把模拟写权限暴露到前端。

### 4.5 预约与租车还车（F-03、F-04）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| POST | `/api/v1/reservations` | JSON：`{vehicleId, areaId?}` | `ReservationVO` | 40001、40401、40901、40902 | `reservation:self`；事务锁定车辆，`ACTIVE`，有效键唯一；车辆不可用返回 40901 |
| GET | `/api/v1/reservations` | Query：`page, size, status?, vehicleId?`；师生只返回本人，运维/管理员按权限返回范围 | `Page<ReservationVO>` | 40001 | `reservation:self` 或 `reservation:read`；本人数据校验 |
| POST | `/api/v1/reservations/{id}/cancel` | 无 | `ReservationVO` | 40401、40902 | 本人或管理员；仅 ACTIVE 可取消 |
| POST | `/api/v1/rentals` | JSON：`{vehicleId, reservationId?}` | `RentalVO` | 40001、40401、40901、40902、42201 | `rental:self`；开始用车事务，预约归属/车辆状态校验；车辆占用 40901，状态非法 40902 |
| POST | `/api/v1/rentals/{id}/finish` | JSON：`{longitude, latitude}` | `RentalFinishVO` | 40001、40401、40902 | 本人；仅 IN_PROGRESS 可结束；围栏结果与告警按 Q-08；不在允许区不必然报错，结果字段说明 |
| GET | `/api/v1/rentals` | Query：`page, size, status?, vehicleId?` | `Page<RentalVO>` | 40001 | `rental:self` 或 `rental:read`；师生仅本人 |

说明：预约超时由服务端任务处理，不提供“手动过期”接口；`expires_at` 来自 `sys_config` 的保留时长（Q-04 待确认）。

### 4.6 故障上报、巡检、维修工单、换电（F-05～F-08）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| POST | `/api/v1/fault-reports` | JSON：`{vehicleId, faultType, description, longitude?, latitude?, photoFileId?}` | `FaultReportVO` | 40001、40401 | `fault:create`；照片先通过 `/files` 上传；必填校验 |
| GET | `/api/v1/fault-reports` | Query：`page, size, status?, vehicleId?, startTime?, endTime?`；师生只能查本人 | `Page<FaultReportVO>` | 40001 | `fault:read`；本人校验 |
| POST | `/api/v1/inspections` | JSON：`{vehicleId, areaId?, inspectionTime?, inspectionResult, issueDescription?, photoFileId?}` | `InspectionVO` | 40001、40401、42201 | `inspection:create`；`inspectionResult` 为 NORMAL/ABNORMAL；异常描述是否必填待 Q-11 |
| GET | `/api/v1/inspections` | Query：`page, size, vehicleId?, inspectorId?, result?, startTime?, endTime?` | `Page<InspectionVO>` | 40001 | `inspection:list` |
| POST | `/api/v1/work-orders` | JSON：`{vehicleId, sourceType, sourceId?, description}` | `WorkOrderVO` | 40001、40401、40901 | `workorder:create`；来源 FAULT_REPORT/INSPECTION/MANUAL |
| GET | `/api/v1/work-orders` | Query：`page, size, status?, vehicleId?, assigneeId?, sourceType?, startTime?, endTime?` | `Page<WorkOrderVO>` | 40001 | `workorder:list` |
| GET | `/api/v1/work-orders/{id}` | Path：`id` | `WorkOrderDetailVO`（含状态留痕） | 40401 | `workorder:list`；状态变化从 `biz_operation_log` 返回 |
| POST | `/api/v1/work-orders/{id}/assign` | JSON：`{assigneeId}` | `WorkOrderVO` | 40001、40401、40902 | `workorder:assign`；仅待受理/可指派状态 |
| POST | `/api/v1/work-orders/{id}/transitions` | JSON：`{action, repairResult?, remark?}`，`action` 暂定 ACCEPT、START、COMPLETE、VERIFY、CLOSE | `WorkOrderVO` | 40001、40401、40902、42201 | `workorder:handle`；状态机按 Q-11；每次成功变更写 `biz_operation_log`；完成时维修结果是否必填待 Q-11（建议必填） |
| POST | `/api/v1/battery-swaps` | JSON：`{vehicleId, oldBatteryId, newBatteryId, oldBatteryLevel?, newBatteryLevel?, areaId?, longitude?, latitude?, remark?}` | `BatterySwapVO` | 40001、40401、40901 | `batteryswap:create`；事务更新 `biz_vehicle.current_battery_id`；旧/新电池相同或绑定冲突 40901/42201 |
| GET | `/api/v1/battery-swaps` | Query：`page, size, vehicleId?, batteryNo?, startTime?, endTime?` | `Page<BatterySwapVO>` | 40001 | `batteryswap:list`；`batteryNo` 匹配更换前或后电池 |

说明：本组接口不包含“故障自动转工单”的独立接口；是否自动转单及巡检异常是否转单属于 Q-11 业务规则，在服务层按确认规则执行。F-13 调度任务未批准，不在此组设计接口。

### 4.7 站点库存与自动调度方案（F-09）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| GET | `/api/v1/dispatch/inventory` | Query：`areaType?`（默认 STATION） | `[{areaId, areaName, capacity, total, available, reserved, inUse, fault, lowBattery}]` | 40001 | `dispatch:view`；站点库存按 `biz_vehicle.current_area_id/status` 汇总；口径待 Q-10/Q-11 |
| POST | `/api/v1/dispatch/plans/generate` | JSON：`{areaIds?, ruleOverrides?}` | `{plan: DispatchPlanVO 或 null, message}` | 40001、42201 | `dispatch:generate`；规则见 ADR-008，阈值来自 `sys_config`；只生成 DRAFT，不自动执行；无可行方案时 plan 为 null 并给出原因 |
| GET | `/api/v1/dispatch/plans` | Query：`page, size, status?, startTime?, endTime?` | `Page<DispatchPlanVO>` | 40001 | `dispatch:view` |
| GET | `/api/v1/dispatch/plans/{id}` | Path：`id` | `DispatchPlanVO` | 40401 | `dispatch:view` |
| PUT | `/api/v1/dispatch/plans/{id}` | JSON：`{items: [{fromAreaId, toAreaId, vehicleId, reason}]}` | `DispatchPlanVO` | 40001、40401、40902 | `dispatch:edit`；仅 DRAFT 可调整；调整记录操作留痕 |
| POST | `/api/v1/dispatch/plans/{id}/confirm` | JSON：`{remark?}` | `DispatchPlanVO` | 40401、40902 | `dispatch:confirm`；仅 DRAFT 可确认；写 `biz_operation_log`；不自动改车辆位置/库存 |
| POST | `/api/v1/dispatch/plans/{id}/reject` | JSON：`{reason}` | `DispatchPlanVO` | 40001、40401、40902 | `dispatch:confirm`；仅 DRAFT 可驳回；记录原因与操作人 |

说明：F-13“调度任务执行与反馈”仍为待确认功能；若后续批准，再在 `/dispatch/tasks` 下新增契约，不在本期冻结。`ruleOverrides` 仅允许在服务端校验范围内覆盖 `sys_config` 阈值；字段定义待 Q-06 确认。

### 4.8 停车与充电安全告警（F-10）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| GET | `/api/v1/alerts` | Query：`page, size, alertType?, status?, vehicleId?, areaId?, startTime?, endTime?` | `Page<AlertVO>` | 40001 | `alert:list` |
| GET | `/api/v1/alerts/{id}` | Path：`id` | `AlertVO` | 40401 | `alert:list` |
| POST | `/api/v1/alerts` | JSON：`{alertType, vehicleId, areaId?, longitude?, latitude?, description}` | `AlertVO` | 40001、40401 | `alert:create`；用于运维手工登记充电异常等（当前暂定仅允许 `CHARGING_ANOMALY`，由服务校验）；违停通常由系统自动生成 |
| POST | `/api/v1/alerts/{id}/handle` | JSON：`{status, handleResult?}`；`status` 暂定 CONFIRMED、HANDLED、DISMISSED | `AlertVO` | 40001、40401、40902 | `alert:handle`；复核/撤销/处理留痕，写 `biz_operation_log` |

说明：违停由还车校验或 Spring Task 周期扫描生成；周期、规则和容差待 Q-03、Q-07、Q-08 确认。当前不覆盖私人车辆和宿舍“飞线充电”。

### 4.9 运营看板（F-11）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| GET | `/api/v1/dashboard/overview` | Query：`startDate, endDate, areaId?` | `DashboardOverviewVO` | 40001 | `dashboard:view`；按确认口径以 SQL 聚合并可短缓存；空数据返回 0/空数组；指标定义待 Q-10 |

### 4.10 健康检查（匿名）

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| GET | `/api/v1/health` | 无 | `{status, application, timestamp}` | 50000 | 匿名；仅检查应用进程存活，不检查 MySQL/Redis 连通性 |

## 5. 条件接口（未批准功能，不纳入本期契约）

以下端点仅在对应需求确认并修订 ADR/任务后再实现，当前不冻结字段：

- **F-13 调度任务**：`POST /api/v1/dispatch/tasks`、`GET /api/v1/dispatch/tasks`、`POST /api/v1/dispatch/tasks/{id}/status`（待 Q-06 批准）。
- **F-14 预警规则**：预警阈值配置与待办列表相关接口（待 Q-06、Q-07、Q-11 等确认；`/alerts` 已覆盖告警记录查询与处理）。
- **F-15 消息通知**：站内消息/外部通知接口（待 Q-15）。
- **F-16 多校区/多运营区域**：单校区已确认，本期不设计多校区接口。
- **注册/统一认证**：账号创建目前由管理员通过 `/users` 完成；是否开放注册或接校园统一认证待 Q-09。

## 6. 接口与模块/权限对照（摘要）

| 接口组 | 后端模块 | 主要权限码 | 依赖数据/服务 |
|---|---|---|---|
| `/auth/*`、`/users`、`/roles`、`/permissions` | `module/auth` + `security` | `sys:*` | `sys_user`、RBAC 表 |
| `/files` | `module/file` | `file:*` | 本地文件目录、`sys_file` |
| `/areas`、`/areas/map` | `module/area` | `area:*` | `biz_area`、围栏服务 |
| `/vehicles`、`/vehicles/live`、`/batteries` | `module/vehicle` + `job` | `vehicle:*`、`battery:*` | `biz_vehicle`、`biz_battery`、Redis 快照 |
| `/reservations`、`/rentals` | `module/rental` | `reservation:*`、`rental:*` | `biz_reservation`、`biz_rental`、车辆状态事务 |
| `/fault-reports`、`/inspections`、`/work-orders`、`/battery-swaps` | `module/maintenance` | `fault:*`、`inspection:*`、`workorder:*`、`batteryswap:*` | `biz_fault_report`、`biz_inspection`、`biz_work_order`、`biz_battery_swap`、`biz_operation_log` |
| `/dispatch/*` | `module/dispatch` | `dispatch:*` | 站点库存、`biz_dispatch_plan*`、`sys_config` |
| `/alerts/*` | `module/safety` | `alert:*` | `biz_alert`、围栏、租车记录 |
| `/dashboard/overview` | `module/dashboard` | `dashboard:view` | 各业务表只读聚合、可选 Redis |

## 7. 未决事项

- 角色、权限码与区域数据范围（Q-09）：当前权限码和“本人数据”校验为设计草案，需确认后冻结。
- 请求/响应字段、车辆/工单/告警状态枚举和动作（Q-11）；指标字段名称与口径（Q-10）。
- 文件允许类型、大小、单条业务可上传数量（Q-15）。
- 高德 Key/安全密钥和校园中心/边界参数（Q-03）不影响接口字段，但影响地图与围栏校验的验收参数。
- 前端页面、接口文档生成工具（OpenAPI）与接口字段命名细化属于 L1 实现细节，在阶段四编码前统一确认。

## 8. 阶段九接口补充（2026-12-28，ADR-012～ADR-017）

> 本节覆盖第 5 节中“F-13 调度任务”“注册”的待确认状态；F-14/F-15/F-16 仍不纳入本期契约。

### 8.1 认证与注册

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| POST | `/api/v1/auth/register` | `{username, displayName?, password, confirmPassword}` | `UserVO`（默认角色 `USER`） | 40001、40901 | 匿名；用户名唯一，密码 6-64 位，两次密码一致 |
| POST | `/api/v1/auth/login` | 同上（`username`、`password`） | `LoginResponse` | 40001、40101、40301、42901 | 匿名；同一用户名+IP 在窗口内失败达到阈值返回 42901 并锁定 |

### 8.2 车辆与电池补充

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| GET | `/api/v1/vehicles/live` | 原参数；响应字段新增 `stale`（boolean） | `VehicleLiveVO[]` | 40001 | `vehicle:read`；位置超过 `VEHICLE_STALE_AFTER_SECONDS`（默认 15 秒）未更新时 `stale=true` |
| POST | `/api/v1/vehicles/{id}/charging/start` | 无 | `VehicleLiveVO` | 40401、40902 | `vehicle:status:update`；仅 `AVAILABLE → CHARGING` |
| POST | `/api/v1/vehicles/{id}/charging/end` | `{batteryLevel?}` | `VehicleLiveVO` | 40001、40401、40902 | `vehicle:status:update`；`CHARGING → AVAILABLE`，可更新电量 |
| POST/PUT | `/api/v1/batteries`、`/api/v1/batteries/{id}` | `{batteryNo, status?, batteryLevel?, remark?}` | `BatteryVO`（含 `batteryLevel`） | 40001、40901 | `battery:manage`；状态 `IDLE/IN_USE/CHARGING/FAULT/RETIRED` |

### 8.3 区域、工单、调度任务、审计与导入

| 方法 | 路径 | 请求参数 | 响应数据 | 错误码 | 权限 / 说明 |
|---|---|---|---|---|---|
| POST/PUT | `/api/v1/areas`、`/api/v1/areas/{id}`、`/api/v1/areas/{id}/status` | 同前 | `AreaVO` | 40001、40901 | `area:manage`；启用区域与已有启用区域重叠时返回 40901 |
| POST | `/api/v1/work-orders/{id}/transitions` | 原字段 + `verifyResult`（`PASS/FAIL/SCRAP`，默认 PASS） | `WorkOrderVO`（含 `verifyResult`） | 40001、40301、40902 | `VERIFY` 动作需 `workorder:verify`；维修人不得验收本人处理的工单 |
| POST | `/api/v1/dispatch/plans/{id}/tasks` | 无 | `DispatchTaskVO[]` | 40401、40901、40902 | `dispatch:task`；仅 `CONFIRMED` 方案可生成，且不可重复生成 |
| GET | `/api/v1/dispatch/tasks`、`/api/v1/dispatch/tasks/{id}` | `page,size,status?,planId?,vehicleId?,assigneeId?,startTime?,endTime?` | `PageResult<DispatchTaskVO>` / `DispatchTaskVO` | 40001、40401 | `dispatch:view` |
| POST | `/api/v1/dispatch/tasks/{id}/assign` | `{assigneeId}` | `DispatchTaskVO` | 40001、40401、40902 | `dispatch:task`；仅 `PENDING` 可指派 |
| POST | `/api/v1/dispatch/tasks/{id}/start` | 无 | `DispatchTaskVO` | 40401、40902 | `dispatch:execute` 或 `dispatch:task` |
| POST | `/api/v1/dispatch/tasks/{id}/complete` | `{resultRemark?}` | `DispatchTaskVO` | 40401、40902 | `dispatch:execute` 或 `dispatch:task`；车辆须在调出站点且可用，事务内回填车辆站点，并发仅一次成功 |
| POST | `/api/v1/dispatch/tasks/{id}/fail` | `{resultRemark}` | `DispatchTaskVO` | 40001、40401、40902 | `dispatch:execute` 或 `dispatch:task`；库存不变 |
| GET | `/api/v1/audit-logs` | `page,size,bizType?,bizId?,operatorId?,action?,startTime?,endTime?` | `PageResult<AuditLogVO>` | 40001 | `audit:read`（默认 ADMIN） |
| GET | `/api/v1/import/templates/{type}` | `type=vehicle\|battery\|user` | xlsx 二进制 | 40001、40301 | 按类型校验 `vehicle:manage`/`battery:manage`/`sys:user:create` |
| POST | `/api/v1/import/{type}` | multipart `file`（`.xlsx`） | `ImportResultVO{total,success,failed,errors[{row,message}]}` | 40001、40301 | 按行校验与导入，单行失败不影响有效行 |
| POST | `/api/v1/admin/demo-data/reset` | 无 | 空 | 40301 | `demo:reset`（默认仅 ADMIN）；清空业务表并保留系统用户/角色/权限 |

### 8.4 看板响应字段补充（`GET /api/v1/dashboard/overview`）

新增：`totalVehicles`、`availableVehicles`、`inUseVehicles`、`faultVehicles`、`workOrderCompletionRate`、`dispatchCompletionRate`、`dispatchStats.taskCount`、`dispatchStats.taskCompletedCount`、`dailyTrend[{date, rentalCount, workOrderCount}]`。快照类字段只受 `areaId` 影响；周期类字段与 `dailyTrend` 受 `startDate/endDate/areaId` 影响。

### 8.5 错误码补充

新增 `42901`（HTTP 429，请求过于频繁/登录失败次数过多）。
