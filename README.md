# 校园共享电动车运维调度管理系统

面向四川大学锦江学院校内共享电动车场景的运维调度管理系统。系统采用前后端分离架构：后端提供 REST API，前端提供师生端与管理后台，支持车辆状态监控、预约租还、故障上报、巡检维修、换电、站点库存调度和运营数据看板等能力。

当前已完成**已确认的核心模块开发**：F-12 用户与权限、F-02 站点/车辆/电池基础数据、F-01 车辆状态监控与模拟、F-03/F-04 预约与租还、F-05～F-08 故障/巡检/维修工单/换电、F-09 站点库存与自动调度建议及 F-13 调度任务执行闭环、F-10 停车规范与充电安全告警、F-11 运营数据看板，以及对应的 Vue 师生端/管理后台页面。Q-01～Q-18 已按 `docs/decisions.md` ADR-012～ADR-017 定稿：新增位置失联标识、围栏重叠校验、师生自行注册、登录限流、上传魔数校验与照片上传控件、审计日志页面、工单验收三态、充电登记、看板新指标、电池台账字段、角色权限种子矩阵、EasyExcel 批量导入与演示数据重置脚本。F-14、F-15、F-16 不纳入一期。阶段八与阶段九补充已完成本地验证（后端 56 个测试、前端 4 个测试、集成 16/16、并发 9/9、安全 10/10、Postman 26 请求/28 断言，完整记录见 `docs/verification.md`）；JMeter 正式压测、部署环境安全加固及部署/备份按计划由用户手动执行（见 `docs/tasks.md`）。项目约束和技术决策见 [CLAUDE.md](CLAUDE.md) 与 `docs/`。

## 技术栈

- **后端**：Java 21（编译目标；当前验证环境 JDK 27）、Spring Boot 4.1.4、MyBatis-Plus 3.5.19、Spring Security + JWT（Spring Security OAuth2 JOSE / Nimbus）、BCrypt、Spring Task、Maven 3.10.x
- **前端**：Vue 3 + Vite 8 + TypeScript 6、Vue Router、Pinia、Element Plus、Axios、ECharts、高德地图 Web 端 JS API 2.0
- **数据库 / 缓存**：MySQL、Redis（仅作可降级的读缓存，ADR-006）
- **测试与质量**：JUnit 5、Postman、JMeter、Vitest、ESLint、Oxlint、Prettier、vue-tsc、Checkstyle、Spring Java Format

## 目录结构

```text
.
├─ backend/                 Spring Boot 模块化单体后端
│  ├─ config/checkstyle/    Checkstyle 配置
│  ├─ src/main/java/com/jinjiang/ebike/
│  │  ├─ common/            统一响应/错误码/分页、异常处理、请求 ID、健康检查、缓存封装
│  │  ├─ config/            安全、CORS、JWT 等配置
│  │  ├─ security/          JWT 过滤器、登录用户、权限检查、认证错误响应
│  │  ├─ module/auth/       用户/角色/权限、登录与 /auth 接口、管理员引导
│  │  ├─ job/               车辆状态模拟、预约超时释放
│  │  ├─ module/area、vehicle、rental、maintenance、dispatch、safety、dashboard、file/  核心业务模块
│  │  └─ module/file/       本地图片上传与鉴权下载
│  ├─ src/main/resources/   application.yml、dev/prod 配置、logback-spring.xml、db/migration/V1～V3
│  └─ src/test/             后端集成测试、MockMvc/MySQL/Redis 测试与 test profile
├─ frontend/                Vue 3 SPA（师生端 + 管理后台）
│  ├─ src/api/              Axios 实例、JWT 拦截器与 API 封装
│  ├─ src/components/map/   高德地图组件（GCJ-02 围栏与车辆点位）
│  ├─ src/layouts/          管理后台/师生端布局与菜单
│  ├─ src/router/           路由与权限守卫
│  ├─ src/stores/           Pinia 登录态与权限
│  ├─ src/views/            登录、师生端、用户权限、基础数据、运维、调度监管、看板
│  └─ src/__tests__/        Vitest 测试
├─ docs/                    需求、架构、数据库、接口、决策、任务
├─ tests/                   跨端测试资产（tests/integration/ 集成/并发/安全脚本、tests/postman/ 回归集合、tests/performance/ 性能基线）
├─ CLAUDE.md                项目开发规则
├─ .env.example             环境变量模板（不含真实密钥）
└─ README.md
```

## 环境要求

- JDK 21 及以上（当前验证环境为 JDK 27；`pom.xml` 编译目标为 21）
- Maven 3.10.x（也可使用 `backend/mvnw`）
- Node.js 22.18+ 或 24.12+（当前验证环境 Node 24 / npm 11）
- MySQL（后端 dev/test 运行与测试需要；当前 `dev`/`test` 配置使用 `createDatabaseIfNotExist=true` 自动建库，要求数据库账号有相应权限）
- Redis（缓存集成测试与后续缓存功能需要；Redis 不可用时缓存封装会记录告警并回退数据库）

## 快速开始

### 0. 在 IntelliJ IDEA 中打开（可选）

使用 IntelliJ IDEA 2026.3+ 打开**仓库根目录**（不要只打开 `backend/` 或 `frontend/`）：

- 项目 SDK：JDK 27（`backend/pom.xml` 编译目标为 Java 21）；Maven 使用 Maven Wrapper（`backend/mvnw`）或本机 Maven 3.10.x；Node.js 使用本机 Node 24，包管理器 npm。
- 仓库根目录 `.run/` 提供共享运行配置：`后端 Backend`（Spring Boot，`dev` profile，工作目录 `backend/`）、`前端 Frontend`（`npm run dev`，`frontend/package.json`）和复合配置 `启动前后端`（一键同时启动前后端）。首次打开如未自动导入 Maven 模块，在 Maven 工具窗口点击刷新。
- 后端数据库、Redis 等配置从系统环境变量（如 `DB_USERNAME`、`DB_PASSWORD`）继承，或在 IDEA 运行配置中补充；不要将真实密码、密钥写入提交到仓库的文件。

### 1. 配置环境变量

根目录 `.env.example` 包含后端与前端变量模板。**不要提交真实 `.env` 文件、密钥或密码。**

- 后端：复制或导出 `.env.example` 中的变量供 Spring Boot 使用（Spring Boot 不会自动读取根目录 `.env`，请在终端设置环境变量或通过 IDE 运行配置注入）。
  - 数据库：`DB_HOST`、`DB_PORT`、`DB_NAME`、`DB_USERNAME`、`DB_PASSWORD`；`dev` 默认数据库名 `campus_ebike`，`test` 默认 `campus_ebike_test`。
  - Redis：`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`。
  - JWT：`JWT_SECRET` 留空时 dev/test 会生成临时密钥并打印告警（重启后旧 Token 失效）；生产必须配置至少 32 字节的密钥。
  - 管理员引导：`BOOTSTRAP_ADMIN_USERNAME`、`BOOTSTRAP_ADMIN_PASSWORD`（可选，均留空则跳过，不硬编码默认密码）；提供后首次启动会在 `sys_user` 创建管理员并赋予 `ADMIN` 角色。
- 前端：复制 `frontend/.env.example` 为 `frontend/.env.local`，按需填写。
- 高德地图 Key 与安全密钥：本地开发已配置在 `frontend/.env.local`（该文件被 Git 忽略，不提交）；`frontend/.env.example` 仍为空占位。按高德文档，2021-12-02 之后申请的 Web 端 Key 需要配合安全密钥使用。
- 校园地图范围：默认固定为四川大学锦江学院校园中心与范围（`VITE_AMAP_CENTER_*`、`VITE_AMAP_BOUNDS_*`、`VITE_AMAP_*_ZOOM`，见 `frontend/.env.example`），地图限制在校园范围内并过滤范围外的区域/车辆点位；若取得学校官方精确边界，可直接覆盖这些变量。

### 2. 启动后端

先确保 MySQL 和 Redis 已运行并配置好环境变量。默认 `dev` profile 会自动执行 `V1__auth_rbac.sql`（认证/RBAC 表）、`V3__business_tables.sql`（站点、车辆、电池、预约租还、故障、工单、调度、告警等业务表）与 `V2__seed_permissions.sql`（权限目录），脚本均幂等。

```bash
cd backend
mvn spring-boot:run
```

默认监听 `http://localhost:8080`。可用接口：

- `GET /api/v1/health`：匿名健康检查
- `POST /api/v1/auth/login`：登录并返回 JWT、用户、角色、权限
- `GET /api/v1/auth/me`：当前登录用户（需要 `Authorization: Bearer <token>`）
- `POST /api/v1/auth/logout`：无状态注销（前端丢弃 Token）
- F-12 管理接口（需管理员或相应权限码）：`GET/POST /api/v1/users`、`PUT /api/v1/users/{id}/roles`、`PUT /api/v1/users/{id}/status`、`GET/POST /api/v1/roles`、`PUT /api/v1/roles/{id}/permissions`、`GET /api/v1/permissions`
- 核心业务接口：`/api/v1/areas`、`/api/v1/vehicles`、`/api/v1/vehicles/live`、`/api/v1/batteries`、`/api/v1/reservations`、`/api/v1/rentals`、`/api/v1/fault-reports`、`/api/v1/inspections`、`/api/v1/work-orders`、`/api/v1/battery-swaps`、`/api/v1/files`、`/api/v1/dispatch/*`、`/api/v1/alerts`、`/api/v1/dashboard/overview`（详见 `docs/api.md`）

当前 `dev` 配置会自动建库并初始化认证/业务表；如果数据库账号无建库权限，请先手动创建数据库 `campus_ebike` 并赋予权限。首次演示前可设置 `BOOTSTRAP_ADMIN_USERNAME` / `BOOTSTRAP_ADMIN_PASSWORD` 启动后端创建管理员账号。

构建与质量检查（需要 MySQL 测试库和 Redis，见 `application-test.yml`）：

```bash
cd backend
mvn test
mvn checkstyle:check
mvn spring-javaformat:validate
# 一次执行完整校验（格式校验 + 测试 + Checkstyle）
mvn verify
```

### 3. 启动前端

```bash
cd frontend
npm install
npm run dev
```

默认访问 `http://localhost:5173`。Vite 已将 `/api` 代理到 `http://localhost:8080`。

前端质量检查与测试：

```bash
cd frontend
npm run lint:check      # Oxlint + ESLint（只检查）
npm run type-check      # vue-tsc 类型检查
npm run format:check    # Prettier 格式检查
npm run test:unit:run   # Vitest 单元测试
npm run build           # 类型检查 + 生产构建
```

修复格式/静态问题可使用 `npm run format` 与 `npm run lint`。

### 4. 集成、并发、安全与 Postman 回归

先启动后端（建议使用独立测试数据库，并设置 `BOOTSTRAP_ADMIN_*` 引导测试管理员）。以下脚本使用 Node.js 内置 `fetch` 或 Newman，均会创建测试数据，**请勿对生产数据库执行**。

```bash
# 主流程 API 回归（16 步）
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> \
  node tests/integration/http-workflow.mjs

# 并发与库存一致性回归（9 步）
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> \
  node tests/integration/concurrency-workflow.mjs

# 安全基线回归（10 步）
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> \
  node tests/integration/security-workflow.mjs

# 性能基线（先在独立测试库播种数据，再执行压测）
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> \
  RUN_ID=perf01 node tests/performance/seed-dataset.mjs
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> \
  TOTAL_REQUESTS=500 CONCURRENCY=20 node tests/performance/load-test.mjs

# Postman 集合回归（需要 Node.js；使用 npx 临时运行 Newman）
npx --yes newman run tests/postman/stage7.postman_collection.json \
  -e tests/postman/stage7.postman_environment.json \
  --env-var baseUrl=http://localhost:8080/api/v1 \
  --env-var adminUsername=<admin> --env-var adminPassword=<password> --env-var runId=pm01
```

可选环境变量：`RUN_ID`（批次标识，默认时间戳）、`TEST_USER_PASSWORD`、`FRONTEND_ORIGIN`（默认 `http://localhost:5173`）。各集成脚本按 `RUN_ID` 生成围栏坐标，请在隔离/干净测试库中执行（同一库连续运行多个脚本前可先调用管理员 `POST /api/v1/admin/demo-data/reset` 清空业务表，避免启用区域重叠）；Postman 集合依赖测试图片 `tests/postman/fixture.png`，请从仓库根目录执行。

## 当前阶段遗留问题

- 已确认核心模块（F-01～F-12）已开发；F-13、F-14、F-15、F-16 仍是待确认扩展，未实现。业务规则 Q-04、Q-06、Q-07、Q-08、Q-09、Q-10、Q-11、Q-12 等仍待最终确认，当前实现采用了需求文档中的建议默认值并做成了可配置项（预约保留 15 分钟、围栏容差 20 米、调度阈值 2/3/30、故障上报自动建工单等）。
- 高德 Web 端 Key/安全密钥已配置到本地 `frontend/.env.local`（不提交）；地图默认固定为四川大学锦江学院校园中心与范围并过滤范围外点位，校园中心点/边界/缩放参数可通过 `VITE_AMAP_*` 覆盖，待用户提供学校官方精确边界后可进一步校准。
- 数据库迁移使用 Spring Boot 内置 SQL 初始化脚本（幂等 `V1__auth_rbac.sql` + `V2__seed_permissions.sql` + `V3__business_tables.sql` + `V4__stage9_dispatch_task_and_fields.sql`），未引入 Flyway/Liquibase；`prod` 配置为 `spring.sql.init.mode=never`，部署前需手动执行脚本；备份脚本按 ADR-011 由用户手动配置。
- F-12 权限/菜单目录由 V2 种子维护，只提供只读列表；已按 ADR-012 预置默认角色 `USER/MAINTENANCE/OPERATOR/ADMIN` 与角色-权限矩阵；不提供权限项新增/编辑接口，前端用户/角色管理页面已实现基础操作。
- 系统已预置默认角色与权限矩阵，但管理员仍需通过 `BOOTSTRAP_ADMIN_USERNAME`/`BOOTSTRAP_ADMIN_PASSWORD` 启动后端创建；师生可自行注册（默认 `USER`），运维/运营/管理员由管理员创建。已完成 Node 集成脚本（16 步）、并发脚本（9 步）、安全基线脚本（10 步）、Postman/Newman 回归（26 请求/28 断言）与演示数据重置脚本 `tests/demo/reset-demo-data.mjs`；JMeter 正式压测、部署环境安全加固、部署/备份/监控由用户手动执行（T-047～T-052，见 `docs/verification.md` 与 `docs/tasks.md`）。
- 管理端菜单与路由按角色-权限矩阵对应的权限码显示与拦截：基础数据页需要管理类权限（`area:manage`/`vehicle:manage`/`vehicle:status:update`/`battery:read`/`battery:manage`），运维管理页需要 `fault:read` 或巡检/工单/换电列表权限，审计日志页需要 `audit:read`。
- 区域启用时校验彼此互不重叠（含边界相交与包含，ADR-012），重叠时拒绝保存/启用；集成与测试脚本均使用互不重叠坐标。
- 停车违规在还车时记录告警（定稿不实现周期扫描）；充电异常通过人工登记/处理，车辆充电通过开始/完成登记维护 `AVAILABLE ↔ CHARGING`。
- 故障/巡检上报后端支持照片字段，前端表单已提供 JPEG/PNG/WEBP（≤5MB）图片上传控件；上传接口校验文件头魔数。
- `tests/` 目前包含 `tests/integration/` 三个 Node 脚本、`tests/postman/` 集合/环境/图片夹具、`tests/performance/` 种子/基线脚本与 `tests/demo/reset-demo-data.mjs` 演示重置脚本；后端测试位于 `backend/src/test`（JUnit/MockMvc/MySQL/Redis，含并发、JWT 过期、模拟任务与阶段九规则测试），共 56 个测试。
- 覆盖率报告未生成（JaCoCo 0.8.13 与当前 JDK 27 不兼容，提示 `Unsupported class file major version 71`）；前端未配置覆盖率 provider。前端构建仍有 chunk 超过 500 kB 提示；`jscpd` 重复行基线为 6.41%（65 个 exact clones），均为非阻断项，详见 `docs/verification.md`。
- Redis 使用 Spring Boot 默认的 Lettuce 连接管理，没有额外引入连接池依赖；缓存封装已处理连接异常并回退数据库。
- JWT 在 dev/test 未配置 `JWT_SECRET` 时使用临时密钥；生产环境启动会在缺少密钥时失败，需设置至少 32 字节密钥。
- 前端构建提示 chunk 超过 500 kB（Element Plus 全量引入）；`npm install` 有 5 个 moderate 开发依赖告警（`@vue/test-utils` 间接依赖），`npm audit --omit=dev` 为 0，暂不执行破坏性修复。

## 文档

- 需求说明：`docs/requirements.md`
- 系统架构：`docs/architecture.md`
- 数据库设计：`docs/database.md`
- 接口设计：`docs/api.md`
- 技术决策：`docs/decisions.md`
- 任务与进度：`docs/tasks.md`
- 测试与验证记录：`docs/verification.md`
