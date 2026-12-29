# 测试与验证记录

> 阶段八：系统测试与优化（2026-12-25）
> 说明：本记录只包含实际执行过的命令与结果；未执行项均单独标注，不记为通过。

## 1. 测试环境 / 数据 / 命令

### 1.1 测试环境

- 后端：Java 21 编译目标 / 当前验证环境 JDK 27.0.1.1；Spring Boot 4.1.4；MyBatis-Plus 3.5.19；Maven 3.10.x
- 前端：Node.js v24.19.0；Vue 3.5；Vite 8；TypeScript 6；Vitest 5
- 数据库 / 缓存：本机 MySQL（3306）、Redis（6379，缓存封装已做降级测试；本阶段性能基线查询未使用业务 Redis 缓存）
- 运行环境：Windows 11（win32 10.0.26300），AMD Ryzen 7 7735H，16 逻辑处理器，31.25 GB 内存
- 浏览器 E2E：Playwright MCP 浏览器，访问 `http://127.0.0.1:5173`，后端 `http://localhost:8080`
- 测试后端配置：`dev` profile，`VEHICLE_SIMULATION_ENABLED=false`、`RESERVATION_EXPIRE_JOB_ENABLED=false`，自定义 `DB_NAME` 与 `BOOTSTRAP_ADMIN_*` 测试管理员；未使用真实生产数据，未执行部署/服务器操作（ADR-011）。

### 1.2 测试数据

- 功能、并发、安全、Postman、浏览器 E2E：隔离测试库 `campus_ebike_stage8_final`，通过集成脚本/API 写入测试数据；另额外写入校园内测试站点与车辆用于浏览器 E2E。
- 性能基线：独立测试库 `campus_ebike_stage8_perf`，由 `tests/performance/seed-dataset.mjs` 创建：6 个站点（5 个各有 20 辆车的调出站 + 1 个空站）、100 辆车、30 条已完成租还、12 条故障上报（自动工单）、8 条充电异常告警（3 条已处理）、2 个调度方案（1 确认、1 驳回）。

### 1.3 主要执行命令

```bash
# 后端完整校验（格式 + 测试 + Checkstyle）
cd backend && mvn verify

# 前端质量检查与测试
cd frontend && npm run type-check
npm run lint:check
npm run format:check
npm run test:unit:run
npm run build-only

# 主流程 API / 并发 / 安全集成回归
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> RUN_ID=s8func node tests/integration/http-workflow.mjs
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> RUN_ID=s8conc node tests/integration/concurrency-workflow.mjs
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> RUN_ID=s8sec2 node tests/integration/security-workflow.mjs

# Postman / Newman 回归
npx --yes newman run tests/postman/stage7.postman_collection.json \
  -e tests/postman/stage7.postman_environment.json \
  --env-var baseUrl=http://localhost:8080/api/v1 \
  --env-var adminUsername=<admin> --env-var adminPassword=<password> --env-var runId=s8pm

# 性能基线（先种子数据，再压测）
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> RUN_ID=perf01 node tests/performance/seed-dataset.mjs
BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=<admin> ADMIN_PASSWORD=<password> \
  TOTAL_REQUESTS=500 CONCURRENCY=20 node tests/performance/load-test.mjs

# 质量辅助检查
cd frontend && npm audit --omit=dev --json
cd frontend && npm audit --json
cd backend && mvn -q dependency:tree -DoutputFile=/tmp/ebike-deps.txt
npx --yes jscpd --silent --reporters console --min-tokens 80 \
  --ignore "**/target/**,**/node_modules/**,**/dist/**,**/build/**" backend/src frontend/src
cd backend && mvn org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent test \
  org.jacoco:jacoco-maven-plugin:0.8.13:report
```

## 2. 功能与集成

### 2.1 覆盖范围与结果

| 测试项 | 执行命令 / 资产 | 实际结果 | 说明 |
|---|---|---|---|
| 后端单元/集成/事务/API 测试 | `mvn verify` | **通过** | 37 个测试，0 失败 / 0 错误 / 0 跳过；Spring Java Format validate、Checkstyle 通过 |
| 主流程 API 集成 | `node tests/integration/http-workflow.mjs`（RUN_ID=s8func） | **通过** | 16/16 步：健康、CORS、登录、权限负向、区域/车辆/状态、预约租还、区外还车告警、故障→工单→验收、巡检、换电、调度、告警、看板、文件上传下载 |
| 并发与库存一致性 | `node tests/integration/concurrency-workflow.mjs`（RUN_ID=s8conc） | **通过** | 9/9 步：并发预约/租车/还车/工单/告警/调度确认驳回均仅 1 次成功；站点库存与车辆明细计数一致 |
| 安全基线扩展 | `node tests/integration/security-workflow.mjs`（RUN_ID=s8sec2） | **通过** | 10/10 步，详见第 3 节；首次运行 RUN_ID=s8sec 在第 4 步因测试断言预期 401 而实际 CORS 返回 403 失败，确认为测试断言问题并修正后通过 |
| Postman / Newman 回归 | `npx --yes newman run tests/postman/stage7.postman_collection.json ...`（RUN_ID=s8pm） | **通过** | 25 个请求、27 个断言，0 失败；总运行时长约 2.3 秒 |
| 前端类型与静态检查 | `npm run type-check`、`lint:check`、`format:check` | **通过** | vue-tsc、Oxlint、ESLint、Prettier 全部通过 |
| 前端单元测试 | `npm run test:unit:run` | **通过** | 2 个测试文件，4 个测试通过（`App.spec.ts`、`campusMap.spec.ts`） |
| 前端构建 | `npm run build-only` | **通过** | 构建成功；存在 chunk 超过 500 kB 的非阻断提示（Element Plus 全量引入） |
| 浏览器 E2E | Playwright MCP 手动驱动浏览器（见 2.2） | **通过** | 师生端核心交互与管理员登录/看板通过；控制台 0 error，1 条高德 Canvas2D 性能警告 |
| Agent 专项 | 不适用 | **未执行（不适用）** | 项目未引入 Agent、工具调用或状态机；无相关模块 |
| RAG 评估 | 不适用 | **未执行（不适用）** | 项目未引入向量检索/Reranker/Embedding；无测试问题集与指标 |
| Memory 评估 | 不适用 | **未执行（不适用）** | 项目未引入 Memory 存储/召回/摘要策略 |

**未通过项**：无（已执行范围内）。**未执行项**：JMeter 正式压测（本机未安装 JMeter，且未提供部署环境）、部署环境冒烟（T-049，用户手动）、备份恢复演练（T-048，用户手动）、生产安全加固/HTTPS（T-051，用户手动）、运维监控配置（T-052，用户手动）、覆盖率报告（见第 7 节）。

### 2.2 浏览器 E2E 执行记录

执行步骤（Playwright MCP，前端开发服务 `http://127.0.0.1:5173`，后端 `http://localhost:8080`）：

1. 师生端登录：打开 `/login`，输入测试学生账号登录 → 落地 `/student`，左菜单仅显示“师生端”。
2. 地图与车辆：校园地图画布加载，地图上显示 2 个校园内车辆 marker；车辆列表显示 `E2E-CAMPUS-1` / `E2E-CAMPUS-2`（可用、电量 85、所在区域 E2E校园站）。
3. 审批→租还：在“车辆与预约”点击 `E2E-CAMPUS-1` 的“预约” → 切到“我的预约”点击“开始用车” → 自动进入“我的租还”并点击“结束用车” → 弹窗默认坐标 `103.8706000, 30.2178000`（校园内允许区域）→ 点击“确认结束”，租还流程完成。
4. 故障上报：切到“故障上报”，选择 `E2E-CAMPUS-1`，填写故障类型“刹车”和描述“E2E 测试：刹车异响”，点击“提交故障上报” → 列表出现新记录，状态“已转工单”，出现“故障已上报”提示。
5. 管理端登录：清除登录态后以管理员登录 → 落地 `/admin/dashboard`，左侧菜单显示“师生端、运营看板、用户与权限、基础数据、运维管理、调度与监管”，看板包含车辆使用率/故障频次/工单等指标文本。
6. 控制台检查：师生端和管理端控制台均为 0 error（师生端有 1 条高德 Canvas2D `willReadFrequently` 警告，属第三方渲染提示）。

## 3. 安全

| 检查项 | 执行结果 | 说明 |
|---|---|---|
| JWT 未认证/非法/篡改/停用账号 | 通过 | 未携带 Token、非法 Token、篡改签名 Token、停用账号均被拒绝（401 / 错误码 40101 或登录 40301） |
| JWT 过期 | 通过 | 新增 `JwtServiceTest` 2 个测试：正常签发/解析声明往返；过期 Token 解析抛出 `UNAUTHORIZED`，`mvn verify` 通过 |
| 密码存储与泄露检查 | 通过 | BCrypt 存储；登录/用户列表响应检查不含 `password` 字段及测试密码明文；日志未记录密码/Token/高德密钥 |
| 越权 / 数据隔离 | 通过 | 学生访问 `/users`、创建区域、查看调度库存、登记告警返回 403；跨用户取消预约、结束租车、查看他人故障记录被拒绝或过滤；本人列表仅返回本人数据 |
| CORS 与跨站写请求 | 通过 | 允许配置来源预检通过；恶意 Origin 预检不返回允许头；带恶意 Origin 的写请求被 CORS 拒绝（403）；无 Cookie 会话的未认证写请求返回 401（无状态 JWT，无 CSRF Cookie 风险） |
| SQL 注入 | 通过 | 登录用户名 `' OR '1'='1` 被拒绝；用户列表 `keyword` 注入载荷返回 200 且匹配 0 条；业务 SQL 采用 MyBatis-Plus 参数化 |
| XSS | 通过 | 前端源码检查无 `v-html`、`innerHTML`、`eval`、`document.write`；创建含 `<script>` 名称的测试区域后，API 仍返回 `application/json` 的 JSON 字符串且由前端模板转义渲染；响应包含 `X-Content-Type-Options: nosniff`、`X-Frame-Options` |
| 文件上传 | 通过 | 未认证上传 401；非图片类型 400/40001；6MB 超大文件 400/40001；正常图片上传/鉴权下载成功；下载使用 `Content-Disposition: attachment`；文件路径使用随机名并校验目录边界 |
| 敏感信息与密钥 | 通过 | 仓库扫描无引导管理员密码；真实高德 Key/安全密钥仅位于被忽略的 `frontend/.env.local`；`.env.example` 仅空占位/校园默认坐标；生产 profile 缺少 JWT 密钥时启动失败 |
| 依赖安全 | 通过（本地审计） | 前端 `npm audit --omit=dev`：0 漏洞（生产依赖）；`npm audit`：5 个 moderate（均为开发依赖，0 high/critical）。后端 `mvn dependency:tree` 生成依赖树（136 行）人工核对，无额外非预期依赖；后端漏洞库扫描工具未执行（需外部漏洞库/API） |
| 工具权限 / Prompt Injection | 不适用 | 无 Agent 工具调用或 LLM 输入 |
| 合规/隐私 | 部分 | 已最小化数据字段、密码哈希、日志脱敏；Q-14 合规要求仍待确认；登录未做频率限制、文件未做魔数校验 |

**高危安全问题**：无。**低风险/待加固建议**：
- 登录接口无频率限制/锁定（建议部署层 Nginx 限流或应用层限流，T-051）。
- 上传仅校验声明 `Content-Type` 与大小，未校验图片魔数；下载强制 attachment 且 nosniff，不执行内容，当前风险评估为低；如需强校验可后续增加魔数检查。
- JWT 存储在 `sessionStorage`（按 ADR-007 已批准）；公网部署建议 HTTPS（T-051）。

## 4. 性能

### 4.1 测试条件

- 环境：本机 Windows 11，AMD Ryzen 7 7735H（16 逻辑处理器），31.25 GB 内存；Node.js v24.19.0；JDK 27；MySQL/Redis 本机；后端 `dev` profile（关闭车辆模拟与预约过期定时任务，减少后台干扰）。
- 数据：`campus_ebike_stage8_perf` 库，100 辆车、6 站点、30 已完成租还、12 故障工单、8 告警、2 调度方案。
- 读场景：每端点先顺序预热 5 次，再执行 500 个请求、并发 20；写场景按顺序执行（调度方案生成 5 次、车辆状态更新 20 次）。
- 阈值来源：需求建议基线（看板 ≤3 秒、状态更新/调度生成 ≤5 秒）与本地接口回归阈值（查询 p95 ≤1～2 秒）。以下为同库第二次完整执行结果（第一次作为环境预热/数据填充，未作为最终数据）。

### 4.2 读接口结果（500 请求 / 并发 20）

| 场景 | 错误数 | 平均 ms | P50 ms | P95 ms | P99 ms | 吞吐 req/s | 阈值 | 结论 |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| `GET /vehicles/live`（轮询热路径） | 0 | 18.56 | - | 29.30 | 40.74 | 1058.41 | p95 ≤1000ms | 通过 |
| `GET /areas/map` | 0 | 10.22 | - | 13.81 | 16.34 | 1931.68 | p95 ≤1000ms | 通过 |
| `GET /vehicles?page=1&size=20` | 0 | 11.87 | - | 17.27 | 19.78 | 1661.92 | p95 ≤2000ms | 通过 |
| `GET /dispatch/inventory` | 0 | 11.60 | - | 17.36 | 19.50 | 1696.62 | p95 ≤2000ms | 通过 |
| `GET /dashboard/overview`（当日） | 0 | 26.08 | - | 38.41 | 42.65 | 757.49 | p95 ≤3000ms | 通过 |
| `GET /alerts?page=1&size=20` | 0 | 14.56 | - | 21.82 | 25.36 | 1364.12 | p95 ≤2000ms | 通过 |
| `GET /work-orders?page=1&size=20` | 0 | 9.33 | - | 13.86 | 20.69 | 2114.29 | p95 ≤2000ms | 通过 |
| `GET /reservations?page=1&size=20` | 0 | 7.94 | - | 12.21 | 16.71 | 2487.99 | p95 ≤2000ms | 通过 |
| `GET /rentals?page=1&size=20` | 0 | 9.34 | - | 18.31 | 20.58 | 2113.61 | p95 ≤2000ms | 通过 |

### 4.3 写接口顺序延迟

| 场景 | 执行次数 | 平均 ms | P95 ms | 最大 ms | 阈值 | 结论 |
|---|---:|---:|---:|---:|---:|---|
| `POST /dispatch/plans/generate` | 5 | 17.05 | 20.03 | 20.03 | ≤5000ms | 通过 |
| `POST /vehicles/{id}/status` | 20 | 14.12 | 22.99 | 23.11 | ≤5000ms | 通过 |

### 4.4 优化前后对比与结论

- **本次未实施性能代码优化**：所有实测接口均远低于本地阈值与需求建议目标（最慢读接口看板 p95=38.41ms，低于 3000ms 建议目标；状态更新 p95=22.99ms，低于 5000ms 建议目标），无证据表明存在需立即优化的瓶颈，因此没有编造或伪造“优化前后”数据。
- 可复现优化基线脚本：`tests/performance/seed-dataset.mjs`、`tests/performance/load-test.mjs`；后续如接入更多数据或用户可访问环境，可用同一脚本取得优化前后对比。
- 优化建议（当前未实施）：若未来并发用户量显著增大，可评估基于 ADR-006 对高频只读查询（如车辆实时状态、看板统计）使用 Redis cache-aside 短缓存，并关注 JWT 过滤器每次请求加载用户/权限的数据库开销；当前阶段无证据需要改变认证或缓存策略，不提交未确认的架构/策略变更。
- JMeter 正式压测（T-050）未执行：本机未安装 JMeter，且阶段八未连接用户部署环境（ADR-011）。

## 5. Agent / RAG / Memory 评估

不适用。项目范围与技术决策（CLAUDE.md、ADR-001）明确不引入 LLM、RAG、Knowledge Base、Memory、Agent、工具调用或向量数据库；无测试问题集、无 Recall@K/MRR/nDCG、无 Token 成本、无 Agent 执行轨迹/状态恢复指标可评估。本阶段未新增相关依赖、配置或接口。

## 6. 质量检查

| 检查项 | 命令 / 工具 | 结果 | 说明 |
|---|---|---|---|
| 后端格式/静态检查/测试 | `mvn verify` | 通过 | Spring Java Format validate、Checkstyle 0 违规、JUnit 37 个测试全部通过 |
| 前端类型检查 | `npm run type-check` | 通过 | vue-tsc 无错误 |
| 前端 lint | `npm run lint:check` | 通过 | Oxlint + ESLint 无错误 |
| 前端格式 | `npm run format:check` | 通过 | Prettier 全部匹配 |
| 前端单元测试 | `npm run test:unit:run` | 通过 | 2 个文件、4 个测试通过 |
| 前端构建 | `npm run build-only` | 通过 | Vite 构建成功；仅 chunk >500 kB 提示 |
| 重复代码 | `npx --yes jscpd ...` | 已执行（基线） | 检测到 65 个 exact clones，重复行 1068 行，占 159 个文件总行数 6.41%；主要为 DTO/测试脚本结构重复，未造成阻断，本阶段未做批量重构 |
| 依赖安全（前端） | `npm audit --omit=dev --json` / `npm audit --json` | 生产依赖 0 漏洞；全量 5 moderate（dev） | 无 high/critical；开发依赖告警暂不做破坏性升级 |
| 依赖树（后端） | `mvn -q dependency:tree -DoutputFile=/tmp/ebike-deps.txt` | 已生成（136 行） | 人工核对依赖均来自已确认技术栈；未执行依赖漏洞库扫描 |
| 测试覆盖率 | `mvn org.jacoco:jacoco-maven-plugin:0.8.13:prepare-agent test org.jacoco:jacoco-maven-plugin:0.8.13:report` | **失败（未生成覆盖率报告）** | JaCoCo 0.8.13 在 JDK 27 下报 `Unsupported class file major version 71`，跳过报告；37 个测试本身执行通过；前端未配置覆盖率 provider；覆盖率指标未执行，不报告虚构百分比 |

## 7. 缺陷与问题记录

| 编号 | 现象 | 根因 | 影响 | 优先级 | 修复 | 回归验证 |
|---|---|---|---|---|---|---|
| S8-D01 | 扩展安全脚本第 4 步期望跨站写请求返回 401，实际返回 403 | 请求带有未授权 `Origin`，Spring Security CORS 过滤器在认证前拒绝并返回 403；这是正确的安全行为 | 仅测试断言不符合实际安全链路；无产品缺陷 | 信息级 | 调整断言接受 401/403，同时新增“无 Origin、仅伪造 Cookie”的请求断言 401 | RUN_ID=s8sec2 安全脚本 10/10 通过，403 与 401 场景均验证 |
| S8-D02 | JaCoCo 无法生成覆盖率报告 | JDK 27 class file major version 71 不被 JaCoCo 0.8.13 支持 | 无法提供覆盖率数字，不影响功能/安全/性能结论 | 低（工具限制） | 未修改构建依赖；在验证记录中明确标记未执行与原因 | 记录命令与失败输出；现有 37 个测试回归通过 |

**本阶段新发现产品严重缺陷**：无。阶段七已修复的并发重复执行、CORS、学生路由权限、地图范围、上传超大异常等问题均在本阶段回归中保持通过。

## 8. 是否达到质量门槛

| 质量门槛 | 状态 | 证据 |
|---|---|---|
| 核心功能、业务流程、API、集成、E2E 测试通过 | 通过 | `mvn verify` 37 测试；http-workflow 16/16；concurrency 9/9；security 10/10；Newman 25 请求/27 断言；Playwright E2E 通过 |
| 无未修复的严重 Bug | 通过 | 本阶段无新增严重 Bug；S8-D01 为测试断言问题；已知非阻断遗留见 `docs/tasks.md` R-14～R-19 |
| 无高危安全问题 | 通过 | 扩展安全基线全部通过；无 high/critical 依赖漏洞；低风险加固建议已记录 |
| 关键验收标准全部通过 | 通过 | `docs/tasks.md` 第 6 节 F-01～F-12 验收对照；阶段八回归保持通过 |
| 回归测试通过 | 通过 | 后端/前端/集成/并发/安全/Postman/浏览器回归均通过 |
| 所有结果可追溯到实际执行的命令 | 通过 | 本文件第 1.3 节命令 + 第 2～4 节结果；`docs/tasks.md` 验证记录 |

**结论**：本地质量门槛已满足，可以进入用户手动部署/验收阶段；部署环境相关项（T-047～T-052，尤其 T-050 JMeter 正式压测、T-051 生产安全加固）按 ADR-011 由用户手动执行，执行后再补充对应记录。

## 9. 提交前自检

- [x] 测试真实执行并记录，区分通过 / 失败 / 跳过 / 未执行
- [x] 严重 Bug 已修复并有回归验证；已知问题已记录（`docs/tasks.md` R-14～R-19）
- [x] Agent / RAG / Memory 评估完成（已明确不适用，无相关实现）
- [x] 达到本地质量门槛；未删除有效测试
- [x] 新增/修改测试资产已保留在仓库：`backend/src/test/.../JwtServiceTest.java`、`tests/integration/security-workflow.mjs`、`tests/performance/seed-dataset.mjs`、`tests/performance/load-test.mjs`
- [x] 不擅自修改已确认架构、数据库结构、公共接口和技术栈；本阶段无新增 L2/L3 决策，ADR 待确认列表为空

## 10. 阶段九补充验证记录（2026-12-28，Q-01～Q-18 定稿后）

### 10.1 执行命令与结果（实际执行）

| 范围 | 命令/环境 | 结果 |
|---|---|---|
| 后端完整校验 | `mvn verify`（backend） | 通过：56 tests / 0 failures / 0 errors / 0 skipped；Spring Java Format validate 与 Checkstyle 均通过。新增测试：`PolygonUtilsTest`(2)、`LoginAttemptServiceTest`(2)、`Stage9RulesIntegrationTest`(8)、`Stage9DispatchTaskIntegrationTest`(3)、`Stage9ImportAuditIntegrationTest`(3)、`FileIntegrationTest` 新增 1 个魔数校验测试 |
| 前端质量 | `npm run type-check、lint:check、format:check、test:unit:run、build-only`（frontend） | 通过：类型检查、lint、格式、4 个 Vitest（2 个文件）、生产构建成功；仍存在 chunk >500 kB 警告（既有基线） |
| API 主流程集成 | 隔离库 `campus_ebike_stage9_it`（端口 18080，dev profile，`demo reset` 后执行）`RUN_ID=s9http03 node tests/integration/http-workflow.mjs` | 通过：16/16 步 |
| 并发测试 | 同隔离库（执行前重置）`RUN_ID=s9conc01 node tests/integration/concurrency-workflow.mjs` | 通过：9/9 步 |
| 安全基线 | 同隔离库（执行前重置）`RUN_ID=s9sec01 node tests/integration/security-workflow.mjs` | 通过：10/10 步 |
| Postman 回归 | 同隔离库（执行前重置）`npx --yes newman run tests/postman/stage7.postman_collection.json ... --env-var runId=pm9a` | 通过：26 请求 / 28 断言 / 0 失败（新增“13b 注册验收账号”以避开维修人自验收限制） |
| 演示重置脚本 | `DEMO_USER_PASSWORD=... node tests/demo/reset-demo-data.mjs`（隔离库） | 通过：输出 Business data cleared / Demo data ready: 5 areas, 12 batteries, 8 vehicles |
| 浏览器 E2E | 未执行 | 未执行（本轮未启动前端 Playwright 回归） |
| JMeter / 部署环境测试 | 未执行 | 未执行；按 ADR-011 由用户在部署环境完成 T-047～T-052 |

### 10.2 本轮适配说明

- 围栏严格互不重叠（ADR-012）后，集成脚本在执行前使用管理员 `POST /api/v1/admin/demo-data/reset` 清空业务表，避免跨脚本坐标重叠；JUnit 测试辅助方法使用非重叠坐标。
- 工单验收由 `OPERATOR/ADMIN` 执行且维修人不得验收本人处理的工单：Postman 与集成脚本改为指派给独立用户后由管理员验收。
- 图片上传新增魔数校验：集成脚本与测试改用带真实 PNG 文件头的数据；`fixture.png` 本身为合法 PNG。
- 登录限流（ADR-015）默认 5 次/15 分钟；测试 profile 将该阈值调高至 1000 以免干扰其他集成测试，限流逻辑由 `LoginAttemptServiceTest` 与独立方法覆盖。
- 未执行项：浏览器 E2E、JMeter 正式压测、部署/备份/冒烟/生产加固、目标规模（500 车/50 站点/100 并发）性能基线。

### 10.3 2026-12-28 后续调整验证（地图范围与错误信息）

| 范围 | 执行命令 | 结果 |
|---|---|---|
| 后端完整校验 | `mvn verify`（backend） | 通过：57 tests / 0 failures / 0 errors / 0 skipped；新增 `errorResponsesReturnCompleteActionableMessages` 与 F02 参数校验完整提示断言；Checkstyle 与格式校验通过 |
| 前端质量 | `npm run type-check、lint:check、format:check、test:unit:run、build-only` | 通过：3 个 Vitest 文件 / 8 个测试（新增 `http.spec.ts` 3 个错误信息测试与 `campusMap.spec.ts` 遮罩路径/范围外排除测试）；构建通过（仍有 chunk 警告） |
| 浏览器实测 | 未执行 | 未启动前端浏览器验证地图遮罩视觉效果，仅完成类型检查、单元测试与构建 |

主要改动：校园默认范围收紧至经度 103.866～103.8755、纬度 30.2125～30.2225，最小缩放 16；地图用带孔多边形遮罩隐藏校外区域并绘制校园边界虚线；演示脚本布局同步缩进到新范围内。接口错误按 ADR-019 返回完整字段/原因/请求 ID，前端 `getErrorMessage` 合并 details 并区分超时/无法连接/HTTP 网关错误。
