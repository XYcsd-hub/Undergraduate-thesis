# 任务与进度

> 规则：任务开始 / 结束时更新；每次会话结束前更新「当前状态」；阶段验收后由用户确认再推进。
> 最后更新：2026-12-28｜当前阶段：阶段八补充（Q-01～Q-18 定稿与阶段九实现完成，本地测试通过，待用户验收）

## 1. 当前状态
- 当前阶段：阶段八收尾 + 阶段九补充：Q-01～Q-18 于 2026-12-28 定稿（ADR-012～ADR-017），完成 F-13 调度任务、位置失联、围栏重叠校验、自行注册、登录限流、上传魔数、照片上传控件、审计日志、看板新指标、电池台账字段、Excel 批量导入、演示重置脚本与测试；部署/备份/部署环境压测仍由用户手动执行
- 已完成：阶段八全量回归与检查：`mvn verify` 37 个测试通过；API 主流程 16/16、并发 9/9、扩展安全基线 10/10、Postman/Newman 25 请求/27 断言通过；前端类型检查/lint/格式/4 个 Vitest/构建通过；Playwright 浏览器 E2E 验证师生端“预约→开始用车→区域内还车→故障上报”与管理员登录/看板、角色菜单；性能基线（100 辆车、6 站点、30 租还、12 工单、8 告警，500 请求/场景、并发 20）全部满足阈值且错误数为 0；新增 `docs/verification.md` 完整验证记录；未发现新的产品严重缺陷，未发现高危安全问题；未实施无依据的性能优化
- 待确认/后续：阶段八部署相关 T-047 部署、T-048 备份、T-049 部署冒烟、T-051 部署环境安全加固、T-052 运维监控由用户手动执行（ADR-011）；T-050 JMeter 正式压测待在用户部署环境执行（当前仅有本机 Node 基线）；覆盖率因 JaCoCo 0.8.13 与 JDK 27 不兼容未生成（见 R-18）；Q-03 边界按 ADR-017 采用暂定范围（配额仍按账号实际使用控制）；Q-04/Q-06～Q-15 已按 ADR-012 定稿；F-13 已按 ADR-013 实现；F-14～F-16 仍不纳入一期
- 下一步：等待用户验收阶段九补充实现与本地测试结果；按需执行用户手动部署/备份/部署环境冒烟与 JMeter 压测；补充前端浏览器/移动端实测与目标规模性能基线
- 阻塞 / 待确认：无阻塞性缺陷；R-14/R-15 已关闭，R-17/R-19 已部分关闭，非阻断遗留见 R-17～R-19；ADR-012～ADR-017 已批准并落地

## 2. 任务清单
| ID | 阶段 | 模块 | 任务 | 依赖 | 状态 | 验收标准 |
|---|---|---|---|---|---|---|
| T-001 | 1 | 需求分析 | [P0] 完成需求分析并形成 docs/requirements.md，补充校园地图范围确认 | — | 完成 | requirements.md 通过自检；地图范围为四川大学锦江学院校内地图已记录；功能、流程、待确认项完整 |
| T-002 | 2 | 项目管理 | [P0] 完成项目规划：技术栈说明、ADR-001～ADR-011、任务拆分与风险清单 | T-001 | 完成 | docs/decisions.md、docs/tasks.md 生成并通过结构/编号/引用自检；用户已确认技术决策 |
| T-003 | 2 | 项目管理 | [P0] 逐项确认 ADR-001～ADR-011 并冻结阶段 2 技术基线 | T-001、T-002 | 完成 | ADR-001～ADR-011 已全部批准；ADR-003 按用户选择改为高德地图，ADR-011 部署由用户手动执行；无待确认技术决策阻塞阶段 3；剩余业务 Q 项在阶段 3 收敛 |
| T-004 | 3 | 架构 | [P0] 系统总体架构设计：模块划分、分层、部署、数据流、依赖关系 | T-003 | 完成 | 架构文档与图覆盖全部核心模块；符合已批准 ADR 与需求；用户确认按推荐进入阶段四；见 docs/architecture.md |
| T-005 | 3 | 数据 | [P0] 数据库概念/逻辑模型、表结构、索引、约束、状态字典设计 | T-004 | 完成 | ER 图与表清单覆盖用户角色、车辆、电池、站点区域、预约、租还、故障、巡检、工单、换电、调度、告警、文件等；与需求一致；见 docs/database.md |
| T-006 | 3 | 接口 | [P0] REST API 契约、统一响应/错误码、分页、鉴权与权限标注，形成 Postman/OpenAPI 草案 | T-004、T-005 | 完成 | F-01～F-12 均有接口定义；请求/响应/错误/权限/鉴权说明完整；见 docs/api.md；Postman/OpenAPI 工程化在后续任务补充 |
| T-007 | 3 | 地图与空间 | [P0] 依据 ADR-003 完成高德地图接入设计：锦江学院校园中心点/缩放范围、GCJ-02 坐标、围栏存储与判定、Key/安全密钥空占位 | T-003、T-004 | 进行中 | 设计部分已写入 docs/architecture.md 8.1 与 docs/database.md；高德 Key 与安全密钥已由用户提供并写入本地忽略环境文件（未提交）；校园中心点/边界/缩放、配额/费用仍待补充后完成验收 |
| T-008 | 3 | 业务流程 | [P0] 车辆、预约、租还、工单、调度、告警状态机及异常流程、数据权限设计 | T-003、T-005 | 进行中 | 核心流程与并发边界已写入 docs/architecture.md；车辆/工单完整状态与流转、数据范围仍待 Q-09/Q-11 等确认后定稿 |
| T-009 | 3 | 安全 | [P0] 认证授权、Token、密码、CORS、上传、日志/审计、备份安全设计 | T-006 | 完成 | 安全设计、认证权限、异常/日志/配置/缓存已写入 docs/architecture.md 第 7 节；覆盖 ADR-007、ADR-010、ADR-011；Q-14 具体隐私要求待后续确认并调整 |
| T-010 | 3 | 前端与原型 | [P1] 页面清单、交互原型、字段校验、加载/空/错误状态与响应式说明 | T-004、T-006 | 待办 | 师生端和管理后台所有 P0 功能有原型或线框；角色可见性与页面状态说明完整 |
| T-011 | 3 | 测试 | [P1] 测试计划、验收用例矩阵、测试数据与压测场景设计 | T-008、T-010 | 待办 | 每条 P0 验收标准对应测试用例；测试数据、工具（Postman/JMeter）与通过标准明确 |
| T-012 | 4 | 工程 | [P0] 锁定 JDK/Node/MySQL/Redis/依赖版本，建立目录结构、环境变量模板（含高德 Key/安全密钥空占位）、README、Git 忽略规则 | T-003 | 完成 | 新环境可按 README 准备开发条件；版本在文档中锁定（Java 21 目标/JDK 27 验证、Spring Boot 4.1.4、MyBatis-Plus 3.5.19、Node 24）；仓库无密钥等敏感配置；高德配置以空占位提供 |
| T-013 | 4 | 后端基础 | [P0] 后端基础设施与公共能力：多环境配置、日志/请求 ID、统一响应/异常、参数校验、分页、健康检查 | T-004、T-012 | 完成 | 工程可启动；配置/日志/统一响应/异常/参数校验/分页/健康检查均可用；Spring Java Format 与 Checkstyle 通过；见 common/config/security |
| T-014 | 4 | 前端基础 | [P0] 搭建 Vue3 + Vite 工程骨架：路由、Pinia、Axios 拦截器、Element Plus、布局、环境变量 | T-004、T-012 | 完成 | 前端可构建启动；路由与权限守卫、Pinia 登录态、Axios JWT 拦截器、Element Plus 布局与环境变量可用 |
| T-015 | 4 | 数据库 | [P0] 数据库连接池、事务与 MyBatis-Plus 映射；认证/RBAC 与业务表初始化迁移（V1～V3） | T-005、T-012 | 进行中 | MySQL 连接池、事务提交/回滚、MyBatis-Plus 映射与 V1/V2/V3 在测试库验证通过；备份脚本待阶段 8 |
| T-016 | 4 | 测试基础 | [P0] JUnit 5、MockMvc、MySQL 测试库、Redis 测试与测试夹具 | T-006、T-013 | 进行中 | 认证/RBAC、F-12、数据库/事务、Redis 缓存与公共响应测试通过；Postman 集合与 JMeter 脚本待阶段 7 补充 |
| T-017 | 4 | 质量门禁 | [P1] 提供后端编译与单元测试、前端构建与 lint 的检查方式 | T-013、T-014、T-016 | 待验收 | mvn verify、npm run lint:check/type-check/format:check/test:unit:run/build 均通过；README 已列命令；尚未合并为跨端单条命令 |
| T-018 | 5 | 权限 | [P0] F-12 用户与权限管理：用户/角色/权限查询与配置接口、角色分配、账号启停、权限目录初始化（认证/RBAC 基础已在阶段五完成） | T-013、T-015、T-016 | 完成 | 登录、错误密码/停用账号、Token 失效、未认证/无权限/ADMIN 放行测试通过；用户列表/创建/重复校验/无效角色/角色分配/启停、角色创建/重复/权限配置、权限变更后访问控制与重新登录均测试通过；权限/菜单目录当前只读，数据范围按 Q-09 待确认 |
| T-019 | 5 | 基础数据 | [P0] 站点/停车/禁停/充电区域、车辆、电池档案与 CRUD、区域围栏（F-02） | T-018 | 完成 | CRUD、必填校验和停用逻辑正确；围栏可保存并提供地图数据；车辆-电池绑定有效；角色权限正确 |
| T-020 | 5 | 文件 | [P1] 本地文件上传与访问：图片类型/大小白名单、存储路径、访问控制、Nginx/静态访问方案（ADR-010） | T-013、T-018 | 完成 | 允许类型和大小范围内上传成功；非法类型、超限、未授权被拒绝；路径不泄露；查询/删除策略明确 |
| T-021 | 5 | 车辆状态 | [P0] 车辆状态接收接口、模拟数据生成、最新状态查询/筛选、超时/异常标识（F-01；ADR-002/ADR-004） | T-019、T-020 | 完成 | 模拟数据可更新位置/电量/故障；筛选正确；无效数据被拒绝；刷新/超时符合确认指标；模拟数据有来源标识 |
| T-022 | 5 | 库存与空间 | [P0] 站点库存汇总、区域内车辆查询、基于高德 GCJ-02 坐标的点/围栏判定服务（F-02/F-09） | T-019、T-021 | 完成 | 站点库存与车辆明细一致；围栏内/外/边界容差单元测试通过；可被还车、调度和监管复用；坐标统一为 GCJ-02 |
| T-023 | 5 | 预约租还 | [P0] 预约、取消、超时释放、开始/结束用车、还车区域校验、并发控制（F-03/F-04；ADR-005） | T-019、T-021、T-022 | 完成 | 同一车辆并发预约/租车仅一个成功；超时释放正确；区外还车按确认规则处理；状态流转与操作记录完整 |
| T-024 | 5 | 故障 | [P0] 故障上报创建/查询/详情、照片上传、运营端可见、自动标记/转工单规则（F-05） | T-018、T-019、T-020 | 完成 | 必填和车辆存在校验；列表筛选正确；照片可上传/查看；自动标记或转单按确认规则执行 |
| T-025 | 5 | 工单 | [P0] 维修工单创建、指派、状态流转、维修结果、验收/关闭与车辆历史（F-07） | T-024 | 完成 | 工单状态机可用；非法流转被拒绝；操作人/时间留痕；状态流转和车辆联动符合 Q-11 确认结果 |
| T-026 | 5 | 巡检换电 | [P0] 巡检记录、异常转工单、换电记录、车辆-电池绑定与历史（F-06/F-08） | T-019、T-020、T-025 | 完成 | 字段校验和查询正确；异常可转工单；换电后电池历史正确且绑定唯一；权限正确 |
| T-027 | 5 | 调度方案 | [P0] 站点供需统计、规则化调度建议生成、保存/调整/确认/驳回（F-09；ADR-008） | T-022、T-023 | 完成 | 阈值场景生成正确方案并含依据；不满足不生成；调整/确认/驳回留痕；生成耗时达到确认目标；规则可解释 |
| T-028 | 5 | 调度执行 | [P1] 调度任务生成、指派、状态更新、失败处理与库存回填（F-13，条件功能） | T-027 | 待办 | 方案确认后可生成/指派/更新任务；失败回填不改变库存；库存回填可追溯；未批准前不启用 |
| T-029 | 5 | 安全监管 | [P0] 违停/充电异常识别、告警记录、人工复核与处理闭环（F-10；ADR-003） | T-022、T-023 | 待验收 | 区外还车或禁停区停放生成违规记录；人工充电异常可登记/处理；容差、复核和筛选符合确认规则；误判可撤销 |
| T-030 | 5 | 预警待办 | [P1] 阈值配置、定时评估、预警/待办列表与处理状态（F-14，条件功能） | T-021、T-025、T-027、T-029 | 待办 | 达到阈值触发对应预警；未达阈值不触发；可标记处理/关闭并留痕；口径符合确认规则 |
| T-031 | 5 | 统计接口 | [P0] 使用率、故障频次、站点供需、工单/调度等统计接口与筛选（F-11；ADR-009） | T-023～T-030（仅已批准项） | 完成 | 指标值与明细统计一致（按约定舍入）；时间/区域筛选正确；空数据返回 0 或空；性能达到确认目标 |
| T-032 | 5 | 数据导入 | [P2] 车辆/站点/用户 Excel 模板与批量导入（Q-18，条件功能） | T-019 | 待办 | 模板下载、校验、错误行报告、成功入库；重复数据规则明确；未确认前不启用 |
| T-033 | 5 | 站内消息 | [P2] 站内消息/待办通知与未读数（F-15，条件功能） | T-018、T-024、T-025 | 待办 | 事件触发消息、未读数、已读状态正确；仅站内渠道；外部通知另行确认 |
| T-034 | 6 | 前端公共 | [P0] 登录、布局、路由守卫、菜单/权限、请求拦截、错误页与字典 | T-014、T-018 | 完成 | 登录/登出/令牌过期/401/403 处理正确；不同角色菜单和路由权限正确；无权限页面不可达 |
| T-035 | 6 | 师生端 | [P0] 车辆查询与高德校园地图、预约、租还、故障上报、我的记录（F-01/F-03/F-04/F-05） | T-021、T-023、T-024、T-034 | 完成 | 主流程端到端可操作；高德地图点位与列表一致；Key 为空时有明确降级或提示；加载/空/错误状态完整；按确认规则提示；响应式可用 |
| T-036 | 6 | 后台基础 | [P0] 用户/角色、站点/区域、车辆/电池、高德地图与围栏管理页面（F-02/F-12） | T-019、T-034 | 完成 | 列表/筛选/新增编辑/停用与权限控制正确；可在高德地图上查看或维护围栏；表单校验提示清晰；Key 为空时有明确提示 |
| T-037 | 6 | 后台运维 | [P0] 故障上报、巡检、维修工单、换电页面（F-05～F-08） | T-024、T-025、T-026、T-034 | 完成 | 列表/详情/状态操作/指派/照片/历史完整；流转与后端一致；异常提示完整 |
| T-038 | 6 | 后台调度监管 | [P0] 站点库存、调度方案/任务、违停/充电告警页面（F-09/F-10/F-13/F-14，条件项按批准范围） | T-027、T-028、T-029、T-030、T-034 | 完成 | 可查看库存并生成/确认方案；可处理告警/任务；未批准的条件功能不展示入口 |
| T-039 | 6 | 看板 | [P0] 运营数据看板：ECharts 指标卡/图表、筛选、空态与加载/错误状态（F-11） | T-031、T-034 | 完成 | 指标卡与图表数据来自接口；筛选联动；空/加载/错误状态正确；无控制台错误；与明细核对 |
| T-040 | 6 | 消息 | [P2] 站内消息页面与未读提示（F-15，条件功能） | T-033、T-034 | 待办 | 消息列表/未读/已读正确；与事件触发一致；未批准不启用 |
| T-041 | 6 | UI与适配 | [P1] 全站 UI 一致性、响应式、加载/空/错误态与基础可访问性检查 | T-034～T-039 | 待验收 | 检查清单通过；手机宽度下核心师生流程可用（如确认需要）；无明显阻断性缺陷 |
| T-042 | 7 | 集成 | [P0] 前后端接口联调与 Postman 回归集合 | T-035～T-041（仅已批准项） | 完成 | 全部已批准 P0 页面调用正确；Postman 回归通过；联调问题清单闭环 |
| T-043 | 7 | 功能测试 | [P0] 端到端功能与权限测试，逐条核对 F-01～F-12 验收标准 | T-042 | 完成 | 用例执行记录完整；P0 验收项通过；失败项有缺陷单和处理结论 |
| T-044 | 7 | 并发测试 | [P0] 预约/租还并发、重复确认调度、库存一致性测试（JMeter 或并发脚本） | T-023、T-027、T-042 | 完成 | 无重复有效预约/租车；库存与明细一致；并发结果记录；缺陷修复后回归 |
| T-045 | 7 | 安全测试 | [P1] 认证绕过、越权、上传、XSS/SQL 注入基础、令牌失效、敏感信息检查 | T-018、T-020、T-042 | 完成 | 安全检查表执行；无高危问题；发现问题修复并复测；结果记录 |
| T-046 | 7 | 缺陷修复 | [P0] 缺陷分级、修复、回归与遗留问题确认 | T-043、T-044、T-045 | 完成 | P0/P1 缺陷关闭；回归通过；遗留问题有影响说明和用户确认 |
| T-047 | 8 | 部署 | [用户手动][P0] 用户手动按 Linux + Nginx + JDK + MySQL + Redis 部署后端与前端静态资源；AI 不执行服务器操作 | T-013、T-014、T-042 | 待办 | 用户确认部署成功、Nginx 反向代理正常、健康检查通过、密钥/配置不入库；AI 仅按需提供文档和评审意见 |
| T-048 | 8 | 备份 | [用户手动][P0] 用户手动配置数据库与文件备份、恢复演练和运维检查清单；AI 不执行备份命令 | T-047 | 待办 | 用户确认备份成功、恢复演练得到可用数据、备份位置/频率/保留期有记录 |
| T-049 | 8 | 冒烟测试 | [用户手动][P0] 用户在部署环境执行冒烟测试：登录、核心流程、上传、高德地图、看板 | T-047、T-043 | 待办 | 用户确认冒烟清单全部通过；无 P0 问题；发现的问题已记录 |
| T-050 | 8 | 性能 | [P0] 在用户提供的可访问环境执行 JMeter 压测（查询、看板、预约并发等），对照性能目标给出调优建议 | T-047、T-044 | 进行中 | 压测报告包含脚本、环境、并发/响应/错误率；达到确认目标或明确差距与原因；部署环境操作由用户执行；本机性能基线与脚本已完成（见 `docs/verification.md`），JMeter 正式压测待部署环境 |
| T-051 | 8 | 安全加固 | [用户手动][P1] 用户按 Q-13/Q-14 完成 HTTPS/TLS（如公网）、安全响应头、CORS、错误页与最小权限复核；AI 提供检查清单 | T-047、T-045 | 待办 | 如部署公网则 HTTPS 可用；安全头/CORS/账号权限检查通过；无明文密钥；本机安全基线（JWT/越权/CORS/上传/注入/XSS）已完成，部署环境加固待用户手动执行 |
| T-052 | 8 | 运维 | [用户手动][P1] 用户手动配置日志轮转、健康检查、磁盘与数据库基本监控/巡检 | T-047 | 待办 | 日志可定位、可轮转；健康检查可执行；磁盘/数据库空间有巡检记录方式 |
| T-053 | 9 | 验收 | [P0] 需求验收对照表：核对 F-01～F-12 与已确认规则，收集测试证据 | T-043、T-049、T-050 | 待办 | 每条验收标准有通过/不通过证据；不通过项已处理或经用户确认；验收表完整 |
| T-054 | 9 | 文档 | [P0] 汇总需求、设计、ADR、测试、部署与用户手册/论文材料 | T-004～T-052 | 待办 | 文档齐全且与实现一致；版本/日期明确；关键决策可追溯 |
| T-055 | 9 | 演示 | [P0] 重置演示数据与模拟状态，按演示脚本演练核心流程和故障回退 | T-047、T-053 | 待办 | 演示脚本覆盖核心流程；目标环境演练通过；模拟数据可重置；异常回退方案可用 |
| T-056 | 9 | 交付 | [P0] 整理代码、数据库脚本、种子数据、Postman/JMeter、高德配置占位与围栏数据、README，形成交付包 | T-054、T-055 | 待办 | 从干净环境可按 README 复现；脚本/配置/数据齐全且版本一致；不含真实密钥和高德 Key |
| T-057 | 9 | 验收确认 | [P0] 用户逐项验收并确认项目通过情况或遗留问题 | T-053、T-056 | 待办 | 用户确认验收结果；遗留问题形成清单 |
| T-058 | 9 | 复盘 | [P1] 项目复盘、已知限制与后续迭代建议 | T-057 | 待办 | 复盘记录与后续路线完成；明确未纳入项及其原因 |

状态：待办 / 进行中 / 待验收 / 完成 / 阻塞
优先级：P0（必须完成）/ P1（重要）/ P2（可延后或条件功能）

## 3. 已知问题与风险
| 编号 | 问题 | 影响 | 状态 | 处理计划 |
|---|---|---|---|---|
| R-01 | 业务需求 Q 项已按 ADR-012～ADR-017 定稿（Q-01～Q-18） | 业务规则和验收口径已冻结 | 已关闭（2026-12-28） | 后续变更先更新需求/ADR 再改代码 |
| R-02 | 车辆状态采用模拟数据 + 人工/导入（ADR-002 已批准），无真实硬件数据源 | F-01、F-10、自动调度和演示为模拟场景，真实数据能力受限 | 已确认方案（Q-02 业务数据范围待确认） | 模拟数据明确标识；保留上报接口；T-021 实现并在 T-055 演练；如需真实硬件另立项 |
| R-03 | 高德 Web 端 Key 与安全密钥已收到并配置到本地忽略文件；地图默认已固定为四川大学锦江学院校园中心与范围并过滤校外点位，但学校官方精确校园边界/围栏坐标与配额尚未提供（Q-03） | 地图展示已限定锦江学院范围；精确边界、还车判定和违停识别最终联调仍需官方坐标 | 部分确认（ADR-003） | 默认校园中心/范围可通过 `VITE_AMAP_*` 覆盖；待用户补充官方校园中心点/边界/缩放与配额；真实密钥不得提交 |
| R-04 | 定位漂移和围栏误判可能导致误报或错判 | 用户体验、告警可信度 | 开放（Q-03、Q-08） | 设定容差、人工复核、可撤销违规记录，并在 T-043 验证异常场景 |
| R-05 | 性能与数据规模目标已按 Q-12 确认（500 车/50 站点/5000 用户/100 并发，P95≤1s 等） | 压测目标和容量规划已明确，部署环境正式压测待 T-050 | 已确认（ADR-012） | 以部署环境 JMeter 压测结果验收 |
| R-06 | 高德地图 API 配额/费用、真实设备或第三方服务可能产生成本 | 配额耗尽或费用超预期 | 待确认（Q-03、Q-12） | 确认高德配额与用途；一期不接真实设备；如需付费服务另行确认 |
| R-07 | 范围控制：F-13 已按 ADR-013 纳入并实现（T-067）；F-14、F-15、F-16 及支付、多校区仍不纳入一期 | 防止范围蔓延 | 已确认（ADR-012、ADR-013） | 条件任务 T-030/T-033/T-040 不启用；新增范围须先提交 ADR |
| R-08 | 预约/租还并发可能产生重复记录或库存不一致 | 数据正确性和用户信任 | 开放（ADR-005） | 采用数据库事务/原子更新并执行 T-044 并发测试 |
| R-09 | 技术栈模板残留与 Redis/Spring Task 用途曾未明确 | 架构和论文偏离 | 已关闭（ADR-001、ADR-006、ADR-009 已批准） | 按已批准 ADR 执行；不再实现图书或推荐功能；Redis 仅做读缓存、Spring Task 做短任务 |
| R-10 | 安全与个人信息要求已按 Q-14/ADR-012/ADR-016 定稿并实现关键措施（审计、限流、魔数校验） | 公网部署仍需 HTTPS 等加固 | 已确认（ADR-012） | T-051 部署环境加固由用户手动执行；不保存个人实时 GPS 轨迹 |
| R-11 | 部署由用户手动执行；服务器环境、内网/公网、备份位置仍需用户确认（Q-13、ADR-011） | 部署与演示环境不确定，AI 不执行部署 | 用户手动/待确认 | AI 提供文档、配置模板和检查清单；不连接服务器；用户完成 T-047～T-052 中的手动部署与备份 |
| R-12 | 答辩演示依赖模拟数据和本机/网络环境 | 演示中断或数据不可信 | 开放 | 模拟数据明确标识、准备离线备份与重置脚本，T-055 进行故障回退演练 |
| R-13 | 统计口径已按 Q-10 定稿（快照类/周期类指标与完成率公式） | 看板口径可验收 | 已确认（ADR-012） | 阶段九已实现新指标卡与按日趋势并补充 JUnit 测试 |
| R-14 | 学生角色与管理端页面共享只读权限码；Q-09 角色-权限矩阵未确认 | 前端误入管理端风险 | 已关闭（ADR-012 定稿；V2 预置四角色与权限矩阵，管理端路由/菜单按管理权限判定） | 如后续调整角色矩阵，同步更新种子与前端菜单判定 |
| R-15 | 区域围栏重叠导致归属/库存/还车判定偏差 | 已通过严格互不重叠校验与单元/集成测试缓解 | 已关闭（ADR-012 定稿；阶段九实现创建/修改/启用重叠校验） | 如后续需要区域嵌套，须另行定义优先级并新增 ADR |
| R-16 | 阶段八部署相关项待用户手动执行：T-047 部署、T-048 备份、T-049 部署冒烟、T-051 部署环境安全加固/HTTPS、T-052 运维监控；T-050 JMeter 正式压测未执行（本机无 JMeter，且未连接用户环境） | 生产环境部署/备份/压测/加固尚未验收；当前性能与安全结论仅基于本机隔离环境 | 用户手动/进行中 | 阶段八本地测试与基线已完成（见 `docs/verification.md`）；按 ADR-011 由用户手动部署后执行 T-047～T-052，AI 不执行服务器操作 |
| R-17 | 非阻断遗留：违停周期扫描未实现（定稿为还车校验 + 人工告警）；阈值按 Q-06 定稿保持应用配置不接 `sys_config`；Redis 业务读缓存未接入（已有 CacheService 封装与降级测试）；故障/巡检前端照片上传控件已实现 | 轻量规模下影响可控；Redis 缓存未接入可能使高并发读压力上升 | 部分关闭（ADR-012 定稿；阶段九实现照片上传控件） | 如需违停周期扫描或 Redis 读缓存接入，由用户确认后新增任务；T-050 压测评估读压力 |
| R-18 | 覆盖率未度量：JaCoCo 0.8.13 在 JDK 27 下报 `Unsupported class file major version 71`，未生成覆盖率报告；前端未配置覆盖率 provider | 无法给出覆盖率百分比 | 开放（工具兼容性） | 如需覆盖率数字，在 JDK 21/25 或支持 JDK 27 的覆盖率工具环境执行；不影响现有 37 个后端测试、4 个前端测试与集成/安全/E2E 结论 |
| R-19 | 低风险质量项：前端构建 chunk >500 kB；jscpd 重复行 6.41%；覆盖率受 JaCoCo/JDK 27 限制未生成 | 生产性能与维护性需后续优化 | 部分遗留 | 登录限流（ADR-015）与上传魔数校验已实现；chunk/分包、jscpd、覆盖率工具兼容按需在后续评估，部署仍按 T-051 加固 |

## 4. 验证记录（按时间倒序）
| 日期 | 范围 | 执行的测试 / 命令 | 结果（通过 / 失败 / 跳过 / 未执行） | 备注 |
|---|---|---|---|---|
| 2026-12-28 | 本地 MySQL 测试遗留库清理 | 查询 `information_schema.tables` 与主库各表行数；`DROP DATABASE IF EXISTS` 删除 6 个测试遗留库；`SHOW DATABASES` 复核 | 通过 | 仅保留项目主库 `campus_ebike`（20 张表，仅 `sys_permission` 39 条种子数据）；已删除 `campus_ebike_test`、`campus_ebike_it`、`campus_ebike_it_ui`、`campus_ebike_stage7_final`、`campus_ebike_stage8_final`、`campus_ebike_stage8_perf`；其他非本项目库（sakila、world 等）未改动；未执行业务回归测试 |
| 2026-12-28 | 本地 IntelliJ IDEA 开发环境配置 | 以 `dev` profile 启动 `backend/target/campus-ebike-backend-0.0.1-SNAPSHOT.jar` 并请求 `GET /api/v1/health`；`npm run dev` 访问 `http://localhost:5173/` 与代理 `http://localhost:5173/api/v1/health`；PowerShell XML 解析校验 `.idea/misc.xml`、`.idea/workspace.xml`、`.run/*.run.xml` | 通过 | 后端健康检查 HTTP 200；前端首页与 `/api` 代理 HTTP 200；XML 均为合法格式；未在 IDEA GUI 中实际点击运行共享配置（配置按 IDEA RunConfiguration 格式编写，打开仓库根目录后加载）；未修改业务代码与已批准决策 |
| 2026-12-25 | 阶段八 后端完整回归 | `mvn verify`（Spring Java Format validate、JUnit 37 个测试、Checkstyle） | 通过（exit 0，BUILD SUCCESS） | 37 tests / 0 failures / 0 errors / 0 skipped；新增 `JwtServiceTest` 2 个测试（正常签发/解析往返、过期 Token 拒绝） |
| 2026-12-25 | 阶段八 前端质量回归 | `npm run type-check、lint:check、format:check、test:unit:run、build-only` | 通过 | 类型检查、lint、格式、4 个 Vitest（2 个文件）、生产构建通过；仅有 chunk >500 kB 提示 |
| 2026-12-25 | 阶段八 功能/并发/安全/Postman 回归 | `http-workflow.mjs`（s8func）、`concurrency-workflow.mjs`（s8conc）、`security-workflow.mjs`（s8sec2）、Newman（s8pm） | 通过 | 主流程 16/16、并发 9/9、安全 10/10、Postman 25 请求/27 断言通过；安全脚本扩展覆盖安全响应头、无状态 CSRF 姿态、恶意 Origin 被 CORS 拒绝、XSS 载荷 JSON 返回；首次 s8sec 因测试断言期望 401 而实际 CORS 返回 403 失败，确认为测试断言问题并修正后通过；无产品严重缺陷 |
| 2026-12-25 | 阶段八 浏览器 E2E | Playwright MCP 访问 `http://127.0.0.1:5173`（独立测试库 `campus_ebike_stage8_final`，校园内 E2E 站点/车辆/师生账号） | 通过 | 师生端登录 `/student`、仅显示“师生端”、地图 2 个校内 marker；点击“预约”→“开始用车”→“结束用车”（区域内坐标）→“故障上报”→列表显示“已转工单”；管理员登录 `/admin/dashboard`，6 个菜单与看板指标显示；控制台 0 error（1 条高德 Canvas2D 警告） |
| 2026-12-25 | 阶段八 性能基线 | `seed-dataset.mjs`（RUN_ID=perf01）+ `load-test.mjs`（TOTAL_REQUESTS=500，CONCURRENCY=20，本机 `dev` profile，独立库 `campus_ebike_stage8_perf`） | 通过 | 100 辆车/6 站点/30 租还/12 故障工单/8 告警/2 调度方案；9 个读场景全部 0 错误且 p95 达标（看板 p95=38.41ms、live p95=29.30ms、inventory p95=17.36ms 等）；写场景调度生成 p95=20.03ms、状态更新 p95=22.99ms；未实施性能优化（基线已达标，无前后对比数据）；JMeter 正式压测未执行 |
| 2026-12-25 | 阶段八 质量与安全辅助检查 | `npm audit --omit=dev --json`、`npm audit --json`、`mvn dependency:tree`、`npx jscpd`、JaCoCo 0.8.13 命令 | 部分通过 / 覆盖率失败 | 前端生产依赖 0 漏洞、全量 5 moderate（dev，0 high/critical）；后端依赖树已生成人工核对；jscpd 65 exact clones / 1068 重复行 / 6.41%；JaCoCo 因 JDK 27 `Unsupported class file major version 71` 未生成报告（见 R-18）；源码检查无 `v-html`/`innerHTML`/`eval`，日志无密码/Token；无高危安全问题；低风险建议见 R-19 与 `docs/verification.md` |
| 2026-12-25 | 阶段七 后端完整校验（最终） | `mvn verify`（Spring Java Format validate、JUnit 35 个测试、Checkstyle） | 通过（exit 0，BUILD SUCCESS） | 35 tests / 0 failures / 0 errors / 0 skipped；新增 `VehicleSimulationJobTest` 2 个测试、F09 并发确认测试、F05 并发工单流转与告警处理测试；并发重复执行修复后通过 |
| 2026-12-25 | 阶段七 并发与库存一致性 | `node tests/integration/concurrency-workflow.mjs`（独立库 `campus_ebike_stage7_final`，RUN_ID=conc01） | 通过（9/9 步） | 并发预约仅 1 个有效预约、并发直接租车/同一预约开始租车仅 1 个进行中、并发还车仅 1 次完成、并发工单 START 仅 1 次成功且 1 条日志、并发告警处理仅 1 次成功、并发调度确认/驳回仅 1 次成功、站点库存与车辆明细计数一致；修复 DispatchService/WorkOrderService/AlertService 为行锁 + 条件更新 |
| 2026-12-25 | 阶段七 安全基线 | `node tests/integration/security-workflow.mjs`（独立库 `campus_ebike_stage7_final`，RUN_ID=sec01） | 通过（9/9 步） | 未认证/非法/篡改 JWT 401、错误密码与 SQL 注入登录 401、CORS 白名单、学生访问管理接口 403、跨用户预约/租车/故障隔离 403 与本人列表过滤、停用账号禁止登录、响应无密码泄露、参数校验、图片上传鉴权/类型/大小校验；补充 `MaxUploadSizeExceededException` 统一返回 40001 并复测通过，未出现未处理异常 |
| 2026-12-25 | 阶段七 Postman 回归 | `npx --yes newman run tests/postman/stage7.postman_collection.json -e tests/postman/stage7.postman_environment.json --env-var ...`（独立库 `campus_ebike_stage7_final`，RUN_ID=pm01） | 通过 | 25 个请求、27 个断言全部通过、0 失败；覆盖健康、登录/鉴权、未登录 401、区域/车辆/状态、预约租还、故障→工单完整流转、告警、库存、看板、图片上传下载、注销 |
| 2026-12-25 | 阶段七 主流程 API 回归 | `node tests/integration/http-workflow.mjs`（独立库 `campus_ebike_stage7_final`，RUN_ID=final01，FRONTEND_ORIGIN=http://127.0.0.1:5173） | 通过（16/16 步） | 主流程回归通过；另额外执行异常巡检→人工创建工单（`sourceType=INSPECTION`）接口验证，返回 PENDING 且 sourceType/sourceId 正确 |
| 2026-12-25 | 阶段七 前端最终质量回归 | `npm run type-check、lint:check、format:check、test:unit:run、build-only` | 通过 | 类型检查、lint、格式、4 个 Vitest（2 个文件）、生产构建通过；构建仍有 chunk >500 kB 提示 |
| 2026-12-25 | 阶段七 地图范围修正 | npm run type-check、lint:check、format:check、test:unit:run（4 个测试）、build-only；Playwright 浏览器验证 | 通过 | 前端类型检查、lint、格式、4 个 Vitest 测试（新增 `campusMap.spec.ts` 3 个测试）与生产构建通过；浏览器确认锦江学院校园地图画布加载、校外测试点位 marker=0；创建校园内测试站点/车辆后 marker=1，控制台 0 error |
| 2026-12-25 | 阶段七 后端完整校验 | mvn verify（Spring Java Format validate、JUnit 31 个测试、Checkstyle） | 通过（exit 0，BUILD SUCCESS） | 首次执行时联调后端运行占用 target jar，repackage 无法重命名失败（31 个测试本身通过）；停止服务器后重跑通过，31 tests / 0 failures / 0 errors / 0 skipped |
| 2026-12-25 | 阶段七 API 集成联调 | node tests/integration/http-workflow.mjs（BASE_URL=http://localhost:8080/api/v1，独立库 campus_ebike_it_ui，RUN_ID=ui03，FRONTEND_ORIGIN=http://127.0.0.1:5173） | 通过（16/16 步） | 覆盖健康/CORS/错误密码/管理员登录/学生角色与 403 越权、区域围栏、车辆状态、预约租还、区外还车告警、故障→工单→验收、巡检、换电、调度生成/调整/确认/驳回、告警查询/处理/手工登记、看板、文件上传下载；重跑发现脚本复用重叠围栏导致区域归属失败，改为每轮独立坐标和互不重叠站点后通过 |
| 2026-12-25 | 阶段七 前端质量与浏览器联调 | npm run type-check、lint:check、format:check、test:unit:run、build-only；Playwright 访问 http://127.0.0.1:5173 | 通过 | 类型检查、lint、格式、1 个 Vitest、生产构建通过（仅有 chunk >500 kB 提示）；管理员看板/用户权限/基础数据/运维/调度页面与师生端页面完成浏览器验证；新学生角色登录落地 `/student`，仅显示“师生端”，地图加载 9 个 marker、车辆表格 13 行，控制台 0 error（1 条高德 Canvas2D 警告）；期间修复 127 来源 CORS、学生误入管理端与 `/areas/map` 403 |
| 2026-12-25 | 阶段六 全部核心模块与前端页面 | mvn verify（Spring Java Format validate、JUnit 31 个测试、Checkstyle）；npm run format:check、lint:check、type-check、test:unit:run、build；java -jar dev profile + GET /api/v1/health | 通过 | 后端覆盖 F-02/F-01/F-03/F-04/F-05～F-11/F-12/文件上传等 31 个测试；前端类型检查、lint、格式、1 个 Vitest 测试和生产构建通过；dev 启动健康检查 HTTP 200；构建仍有 chunk 体积提示 |
| 2026-12-25 | 阶段六 F-12 用户与权限管理 | mvn verify（Spring Java Format validate、JUnit 18 个测试、Checkstyle） | 通过 | F12UserRoleIntegrationTest 3 个测试覆盖用户列表/创建/重复/无效角色/角色分配/启停、角色创建/重复/权限配置、权限变更后访问控制与重新登录、参数/404 错误；Checkstyle 0 违规 |
| 2026-12-25 | 阶段六 启动验证 | java -jar 以 dev profile 启动；请求 GET /api/v1/health | 通过 | Tomcat 8080 启动成功，健康检查 HTTP 200；dev 启动加载 V1 表结构与 V2 权限种子无错误 |
| 2026-12-25 | 阶段五 后端完整校验 | mvn verify（Spring Java Format validate、JUnit 15 个测试、Checkstyle） | 通过 | 测试包括 AuthIntegrationTest 6、AdminBootstrapRunnerTest 2、DatabaseInfrastructureTest 2、CacheServiceIntegrationTest 1、CacheServiceFallbackTest 1、CommonResponseTest 2、上下文 1；Checkstyle 0 违规 |
| 2026-12-25 | 阶段五 启动与健康检查 | java -jar 以 dev profile 启动；请求 GET /api/v1/health | 通过 | Tomcat 8080 启动成功；健康检查返回 HTTP 200，响应带 X-Request-Id；dev 启动时 MySQL 自动建库并执行 V1 认证/RBAC 表初始化 |
| 2026-12-25 | 阶段五 数据库/缓存集成验证 | 测试库 campus_ebike_test 初始化、事务提交/回滚、MyBatis-Plus 映射；Redis 实际写入/读取/失效与故障降级 | 通过 | 5 张认证/RBAC 表存在；事务回滚与提交均验证；Redis 可用时读写通过，模拟连接失败时缓存封装降级不抛异常 |
| 2026-12-25 | 高德本地配置 | git check-ignore 检查 frontend/.env.local；Vite loadEnv 检查 VITE_AMAP_JS_KEY 与 VITE_AMAP_SECURITY_CODE 是否加载（仅输出布尔值） | 通过 | .env.local 被忽略；Key 与安全密钥已加载；未写入仓库跟踪文件或示例文件，未提交 |
| 2026-12-25 | 阶段四 后端 | mvn verify（Spring Java Format validate、JUnit contextLoads、Checkstyle）；java -jar 以 dev profile 启动；请求 GET / 返回 401 | 通过 | JDK 27 运行、编译目标 21；Spring Boot 4.1.4、MyBatis-Plus 3.5.19；骨架阶段无业务接口；Spring Security 默认拦截根路径 |
| 2026-12-25 | 阶段四 前端 | npm run format:check、lint:check、type-check、test:unit:run、build；Vite dev 启动并访问 127.0.0.1:5173 | 通过 | Vitest 1 个测试通过；构建有 chunk 体积提示（Element Plus 全量引入）；dev HTTP 200 |
| 2026-12-25 | 阶段四 Git 与配置 | git init；git check-ignore 检查 node_modules、dist、target、.env | 通过 | 仅初始化仓库，未提交、未推送；.env.example 未被忽略 |
| 2026-12-25 | 阶段三架构设计 | 文档结构、模板章节、表/接口/ADR 引用与拆分规则检查 | 通过 | 产出 architecture.md、database.md、api.md；未写业务代码，未执行业务测试 |
| 2026-12-25 | 阶段二决策确认 | 按用户确认更新 ADR-001～ADR-011 状态；检查决策字段、任务状态和引用一致性 | 通过 | 用户决定：高德地图、Key 空占位、ADR-011 由用户手动部署；其余按推荐；未写业务代码 |
| 2026-12-25 | 阶段一、二文档 | 文档结构、编号连续性、ADR/任务引用、地图范围一致性检查 | 通过 | 仅文档自检；未写业务代码、未安装依赖 |
| 2026-12-25 | 业务功能、接口与性能 | 无 | 未执行 | 阶段二不涉及编码与部署；待阶段 5 后按计划执行 |

## 5. 变更记录（按时间倒序）
| 日期 | 变更内容 | 相关文件 | 对应任务 |
|---|---|---|---|
| 2026-12-28 | 地图范围收紧到校园内并增加校外不透明遮罩与边界虚线（ADR-018）；接口参数/请求体/类型错误与前端网络错误改为完整可读提示（ADR-019）；演示脚本布局同步；后端 57 测试、前端 8 测试与构建通过 | `frontend/src/components/map/CampusMap.vue`、`frontend/src/utils/campusMap.ts`、`frontend/src/api/http.ts`、`backend/src/main/java/com/jinjiang/ebike/common/exception/GlobalExceptionHandler.java`、相关 DTO/测试、`tests/demo/reset-demo-data.mjs`、`.env.example`、`frontend/.env.example`、docs/decisions.md、docs/requirements.md、docs/api.md、docs/verification.md | T-049 准备 / Q-03、Q-14 |
| 2026-12-28 | Q-01～Q-18 定稿（ADR-012～ADR-017）并完成阶段九补充实现：F-13 调度任务（V4 迁移 `biz_dispatch_task`、任务创建/指派/开始/完成/失败、库存回填并发控制、前端任务页）、位置失联 `stale`、围栏重叠校验、自行注册、登录限流、上传魔数校验与照片上传控件、审计日志查询页、工单验收三态与重复上报复用、CHARGING 登记、看板新指标与按日趋势、电池台账字段与状态联动、角色权限种子矩阵、EasyExcel 批量导入、演示数据重置脚本；同步更新需求/数据库/接口/决策/验证文档与集成脚本/Postman；`mvn verify` 56 测试通过，前端检查通过，http-workflow 16/16、concurrency 9/9、security 10/10、Newman 26 请求/28 断言通过 | 见 `docs/decisions.md`、`docs/requirements.md`、`docs/database.md`、`docs/api.md`、`docs/verification.md`；`backend/src/main/resources/db/migration/V4__stage9_dispatch_task_and_fields.sql`、V2；`backend/src/main/java/com/jinjiang/ebike/**`；`frontend/src/**`；`tests/**` | T-059～T-072 |
| 2026-12-28 | 清理本地 MySQL 中阶段五～八测试脚本遗留的 6 个测试库，仅保留项目主库 `campus_ebike`；说明：运行 `mvn test` 时 `application-test.yml` 仍会按默认 `campus_ebike_test` 自动建测试库 | 无代码/文档配置变更（本地数据库操作）、docs/tasks.md | 本地开发环境 |
| 2026-12-28 | 本地 IntelliJ IDEA 2026.3.2 开发环境与启动配置：根目录 `.idea`（本地忽略，含项目 SDK 27 / Java 21 语言级别、Maven 项目关联 `backend/pom.xml`、Maven Wrapper、Node 24 与 npm，默认选中运行配置「启动前后端」）；新增 `.run/` 共享运行配置（`后端 Backend` Spring Boot dev、`前端 Frontend` npm dev、复合 `启动前后端`）；`backend/.idea/runConfigurations/`（本地忽略）补充仅打开 `backend` 项目时使用的同名运行配置（前端包路径指向 `../frontend/package.json`）；README 补充 IDEA 打开与一键启动说明 | `.idea/misc.xml`、`.idea/workspace.xml`、`backend/.idea/runConfigurations/`（均本地忽略，不提交）、`.run/Backend.run.xml`、`.run/Frontend.run.xml`、`.run/StartAll.run.xml`、README.md、docs/tasks.md | 本地开发环境（T-012 后续） |
| 2026-12-25 | 按用户要求将当前遗留问题汇总写入 `docs/requirements.md` 第 9 节（待确认业务口径、未实现/未集成功能、非阻断技术/安全/质量遗留、需用户手动执行的部署验证事项与当前结论），并同步任务变更记录 | docs/requirements.md、docs/tasks.md | 阶段八文档整理 |
| 2026-12-25 | 阶段八 系统测试与优化：新增 `JwtServiceTest`（正常签发/解析与过期拒绝）、扩展安全脚本（安全头/CORS/CSRF/XSS）、新增性能种子与基线脚本；完成后端/前端/集成/并发/安全/Postman/浏览器 E2E 全量回归与本机性能基线；新增 `docs/verification.md`，更新 README/任务/已知问题；未发现新的产品严重缺陷与高危安全问题，未实施无依据性能优化 | backend/src/test/java/com/jinjiang/ebike/security/JwtServiceTest.java、tests/integration/security-workflow.mjs、tests/performance/seed-dataset.mjs、tests/performance/load-test.mjs、docs/verification.md、README.md、docs/tasks.md | 阶段八测试范围（T-050 本地基线） |
| 2026-12-25 | 阶段七 完整集成闭环：修复调度方案确认/驳回、工单指派/流转、告警处理并发重复执行（行锁 + 条件更新），补充 `VehicleSimulationJob` 与并发 JUnit 测试；补充超大上传统一异常处理；新增并发/安全集成脚本、Postman 集合/环境/图片夹具与 Newman 回归；完成 F-01～F-12 验收对照 | backend/src/main/java/com/jinjiang/ebike/module/dispatch/service/DispatchService.java、backend/src/main/java/com/jinjiang/ebike/module/maintenance/service/WorkOrderService.java、backend/src/main/java/com/jinjiang/ebike/module/safety/service/AlertService.java、backend/src/main/java/com/jinjiang/ebike/common/exception/GlobalExceptionHandler.java、backend/src/test/java/com/jinjiang/ebike/、tests/integration/concurrency-workflow.mjs、tests/integration/security-workflow.mjs、tests/postman/、README.md、docs/tasks.md | T-042、T-043、T-044、T-045、T-046 |
| 2026-12-25 | 阶段七 地图范围修正：地图固定为四川大学锦江学院校园中心与 GCJ-02 范围并限制拖动/缩放；过滤校园范围外的区域围栏与车辆点位；新增校园地图配置工具与单元测试；补充 `VITE_AMAP_*` 校园范围配置示例与 README 说明 | frontend/src/components/map/CampusMap.vue、frontend/src/utils/campusMap.ts、frontend/src/__tests__/campusMap.spec.ts、frontend/.env.example、.env.example、README.md、docs/tasks.md | T-007、T-035、T-036 |
| 2026-12-25 | 阶段七 系统集成与联合调试：新增 Node API 集成流程脚本；修复 127.0.0.1:5173 CORS 默认来源；修正师生端默认路由与管理端菜单/路由权限判定，避免共享只读权限误入后台；学生角色补充 `area:read` 以满足 `/areas/map`；集成脚本改为每轮独立且互不重叠的围栏坐标；完成 API 联调、Playwright 浏览器回归与 `mvn verify` | tests/integration/http-workflow.mjs、backend/src/main/resources/application.yml、.env.example、frontend/src/router/index.ts、frontend/src/layouts/AppLayout.vue、frontend/src/views/HomeView.vue、README.md、docs/tasks.md | T-042、T-043、T-046 |
| 2026-12-25 | 阶段六 按优先级完成全部已确认核心模块与前端页面：区域/车辆/电池、车辆状态与模拟、预约租还、故障/巡检/工单/换电、调度、安全告警、看板；补 V3 业务表、文件上传、页面与测试 | backend/src/main/resources/db/migration/V3__business_tables.sql、backend/src/main/java/com/jinjiang/ebike/module/、backend/src/main/java/com/jinjiang/ebike/job/、backend/src/test/java/、frontend/src/、README.md、docs/api.md、docs/database.md、docs/tasks.md、.env.example | T-014、T-015、T-018～T-027、T-029、T-031、T-034～T-039 |
| 2026-12-25 | 阶段六 F-12 用户与权限管理：用户查询/创建/角色分配/启停、角色创建/权限配置、权限目录只读接口、V2 权限种子、集成测试与文档 | backend/src/main/java/com/jinjiang/ebike/module/auth/、backend/src/main/resources/db/migration/V2__seed_permissions.sql、backend/src/test/java/com/jinjiang/ebike/auth/F12UserRoleIntegrationTest.java、README.md、docs/api.md、docs/database.md、docs/tasks.md | T-015、T-016、T-018 |
| 2026-12-25 | 阶段五基础设施与公共能力：MySQL/测试库与 V1 认证表、事务/MyBatis-Plus、Redis 缓存封装、统一响应/异常、请求 ID 日志、分页/校验、JWT/RBAC/登录接口、健康检查与测试 | backend/pom.xml、application*.yml、logback-spring.xml、db/migration/V1__auth_rbac.sql、common/、config/、security/、module/auth/、src/test/、README.md、docs/api.md、docs/tasks.md、.env.example、CLAUDE.md | T-013、T-015、T-016、T-018 |
| 2026-12-25 | 接收用户提供的高德 Web 端 Key 与安全密钥，写入本地 frontend/.env.local（已被 Git 忽略，不提交）；同步更新 README 与任务状态 | frontend/.env.local（本地未跟踪）、README.md、docs/tasks.md | T-007 |
| 2026-12-25 | 阶段四项目初始化：创建前后端骨架、配置、环境变量模板、质量工具、CLAUDE.md、README，初始化 Git | CLAUDE.md、README.md、backend/、frontend/、.env.example、frontend/.env.example、.gitignore、.editorconfig、docs/tasks.md | T-012～T-014、T-016、T-017 |
| 2026-12-25 | 新增阶段三系统设计：总体架构、数据库设计、接口设计；更新设计任务状态 | docs/architecture.md、docs/database.md、docs/api.md、docs/tasks.md | T-004～T-009 |
| 2026-12-25 | 用户确认 ADR-001～ADR-011：ADR-003 改为高德地图（Key 空占位），ADR-011 部署由用户手动执行，其余按推荐；更新任务状态与部署类任务归属 | docs/decisions.md、docs/tasks.md、docs/requirements.md | T-003 |
| 2026-12-25 | 新增阶段二项目规划：ADR-001～ADR-011（待确认）与任务计划 T-001～T-058 | docs/decisions.md、docs/tasks.md | T-002 |
| 2026-12-25 | 按用户补充，确认地图范围为四川大学锦江学院校内地图，并同步更新需求文档相关条目 | docs/requirements.md | T-001 |
| 2026-12-25 | 新增阶段一需求说明 | docs/requirements.md | T-001 |

## 6. 阶段七验收对照（F-01～F-12）

- 验收证据：`backend/src/test`（35 个 JUnit 测试，`mvn verify` 通过）、`tests/integration/http-workflow.mjs`（16 步）、`tests/integration/concurrency-workflow.mjs`（9 步）、`tests/integration/security-workflow.mjs`（9 步）、`tests/postman/stage7.postman_collection.json`（Newman 25 请求/27 断言）、Playwright 浏览器联调（管理员与师生端页面、锦江学院校园地图）。
- **Agent / RAG / Memory / State 适用性**：不适用。根据 `CLAUDE.md` 与 ADR-001，本项目未引入 LLM、RAG、Memory、Agent、工具调用或向量数据库，无相关模块可联调；本阶段未新增相关依赖、接口或配置。
- **架构变更**：本阶段未修改数据库表结构、公共 API 契约、后端模块边界或技术栈；仅完成 L1 缺陷修复与配置默认值调整（CORS 默认来源、校园地图范围配置、并发更新条件与超大上传异常处理）。ADR-001～ADR-011 均已批准，`docs/decisions.md`「待确认」为空，无未确认架构变更。

| 功能 | 验收要点核对 | 验收证据 | 结论 |
|---|---|---|---|
| F-01 车辆实时状态监控 | 合法状态保存/最新位置电量故障时间；按区域/状态/电量区间筛选；无数据不显示虚构状态 | `F02BaseDataIntegrationTest#vehicleStatusUpdateComputesGeofenceAndLiveQueryFilters`；`http-workflow` 车辆状态与 `/vehicles/live` 筛选；`VehicleSimulationJobTest`（模拟数据来源 SIMULATED）；Postman 07/08；浏览器地图/车辆列表 | 通过（超时与刷新口径按 Q-03/Q-12 待最终确认） |
| F-02 站点与区域管理 | 新增/编辑/停用区域、边界校验、地图围栏、非法引用拒绝、电池唯一绑定 | `F02BaseDataIntegrationTest` 4 个测试；`http-workflow` 站点围栏；Postman 05；浏览器基础数据页与地图范围验证 | 通过（围栏重叠系统校验未实现，见 R-15） |
| F-03 车辆查询与预约 | 按站点/区域查询；预约生成记录并锁定车辆；取消/超时释放；重复预约拒绝 | `F03RentalIntegrationTest` 2 个测试；`concurrency-workflow` 并发预约仅 1 个 ACTIVE；`http-workflow` 预约；Postman 09 | 通过（15 分钟保留时长为暂定默认值，Q-04 待确认） |
| F-04 租车与还车 | 开始租车生成记录并置为使用中；还车更新车辆与库存；同一车辆仅 1 条进行中租车；区外还车按暂定规则生成违规 | `F03RentalIntegrationTest`；`concurrency-workflow` 并发直接租车、同一预约开始、并发还车；`http-workflow` 区域内/区外还车；Postman 10/11 | 通过 |
| F-05 车辆故障上报 | 必填与车辆存在校验；生成可查询记录并展示运营端；故障标记/自动转工单按暂定规则执行 | `F05MaintenanceIntegrationTest`；`http-workflow` 故障→工单全流程；`security-workflow` 跨用户故障隔离；Postman 12/13 | 通过（按 Q-11 暂定自动建单；照片为可选字段，前端未提供上传控件，见 R-17） |
| F-06 车辆巡检记录 | 提交巡检人/车辆/时间/结果；异常记录可查询；异常可按规则转维修工单 | `F05MaintenanceIntegrationTest` 异常巡检查询及非法结果 40001；`http-workflow` 巡检；额外执行异常巡检→`POST /work-orders`（`sourceType=INSPECTION`）返回 PENDING 且来源匹配 | 通过（按 Q-11 暂定由运营人工发起转单） |
| F-07 维修工单管理 | 创建工单、指派、状态流转留痕、维修结果、车辆恢复、非法流转拒绝 | `F05MaintenanceIntegrationTest` 完整维修链；`http-workflow` 故障工单闭环；`concurrency-workflow` 并发 START 仅 1 次成功且 1 条日志；Postman 14～17 | 通过 |
| F-08 电池更换 | 换电记录关联车辆/前后电池/操作人/时间；更新车辆当前电池；按车辆/电池查询；非法/重复绑定拒绝 | `F05MaintenanceIntegrationTest` 换电测试；`F02BaseDataIntegrationTest` 重复电池绑定拒绝；`http-workflow` 换电与车辆更新；Postman 无重复绑定场景由 JUnit 覆盖 | 通过（Q-16 电池独立编号规则待最终确认） |
| F-09 站点库存与调度方案 | 库存汇总与车辆明细一致；达阈值生成含依据方案；不满足不生成；调整/确认/驳回留痕；确认/驳回并发唯一 | `F09SafetyDashboardIntegrationTest`（含并发确认仅 1 次成功）；`http-workflow` 库存/生成/调整/确认/驳回；`concurrency-workflow` 并发确认/驳回及库存一致性；Postman 21 | 通过（阈值当前来自应用配置/请求覆盖，Q-06/Q-12 待确认；F-13 未实现） |
| F-10 停车规范与充电安全 | 允许区外还车生成违规告警（含车辆/位置/时间/依据）；人工充电异常可登记/处理；按类型/状态/车辆筛选 | `F03RentalIntegrationTest` 区外还车；`F09SafetyDashboardIntegrationTest` 充电异常；`http-workflow` 告警查询/处理/手工登记；Postman 19/20 | 通过（违停周期扫描未实现，按 Q-08 暂定由还车校验触发；充电异常为人工登记） |
| F-11 运营数据看板 | 车辆使用率、故障频次、站点供需、工单与调度统计；时间范围筛选；空数据正常返回 | `F09SafetyDashboardIntegrationTest#dashboardOverviewUsesPeriodMetricsAndStationInventory`；`http-workflow` 看板；Postman 22；浏览器看板页 | 通过（指标口径与字段名按 Q-10 待最终确认） |
| F-12 用户与角色权限 | BCrypt 密码哈希且不泄露明文；未认证/无效凭证拒绝；无权限 403；角色权限变更重新登录生效；账号停用拒绝 | `AuthIntegrationTest` 6 个测试；`F12UserRoleIntegrationTest` 3 个测试；`security-workflow` 9 步（含 JWT 篡改、SQL 注入、停用、密码泄露检查）；浏览器登录/菜单 | 通过（Q-09 完整角色矩阵与区域数据范围待最终确认；本人数据隔离已由安全脚本验证） |

### 阶段七已修复缺陷与当前阻断项判断

- 已修复：CORS 默认来源缺少 `http://127.0.0.1:5173`；学生共享只读权限误入管理端页面；学生访问 `/areas/map` 因缺少 `area:read` 返回 403；地图未限制在锦江学院且会缩放到校外点位；调度方案确认/驳回、工单指派/流转、告警处理并发下可能重复成功；超过 5MB 上传异常返回非约定错误码。
- 当前无未解决的 P0/P1 阻断性缺陷；R-14、R-15、R-17 为已记录的非阻断遗留，R-16 为阶段八/用户手动事项。

## 7. 阶段九补充任务（Q-01～Q-18 定稿后，2026-12-28）

| ID | 对应 | 任务 | 依赖 | 状态 | 验收标准/证据 |
|---|---|---|---|---|---|
| T-059 | N-01 | 位置失联标识：`stale` 计算（>15s）、前端标识、测试 | T-021 | 完成 | `Stage9RulesIntegrationTest#liveVehicleStaleFlagFollowsLocationFreshness`；`VehicleLiveVO.stale` |
| T-060 | N-02 | 围栏重叠校验：多边形相交/包含、创建/修改/启用校验 | T-019 | 完成 | `PolygonUtilsTest`、`Stage9RulesIntegrationTest#geofenceOverlapIsRejectedOnCreateUpdateAndEnable` |
| T-061 | N-03 | 师生自行注册：`POST /auth/register`、默认 USER、前端注册页 | T-018 | 完成 | `registerCreatesDefaultUserRoleAndValidatesInput`、`http-workflow`、注册测试；前端 `LoginView` |
| T-062 | N-04 | 登录频率限制：内存滑动窗口、42901、测试（ADR-015） | T-018 | 完成 | `LoginAttemptServiceTest`；`AuthService` |
| T-063 | N-05 | 上传魔数校验 + 前端故障/巡检照片上传控件 | T-020 | 完成 | `FileIntegrationTest` 3 测试；`StudentView`/`MaintenanceView` 上传控件 |
| T-064 | N-06 | 审计日志扩展与查询接口/页面（ADR-016） | T-018 | 完成 | `Stage9ImportAuditIntegrationTest#auditLogsListKeyOperationsAndRequirePermission`；`AuditLogView` |
| T-065 | N-07 | 工单规则补强：重复上报复用未完成工单、验收三态、验收权限、CHARGING 流转 | T-024/T-025 | 完成 | `Stage9RulesIntegrationTest#faultReportReusesOpenOrderAndVerifyOutcomesAreEnforced`、`chargingStartAndEndUpdateVehicleStatusAndLevel` |
| T-066 | N-08 | 看板口径与指标扩展：快照指标、工单/调度完成率、按日趋势、前端图表 | T-031 | 完成 | `dashboardExposesSnapshotRatesAndDailyTrend`、`F09…`、`DashboardView` |
| T-067 | N-09 | F-13 调度任务闭环：`biz_dispatch_task`（V4）、创建/指派/开始/完成/失败、库存回填、前端与看板 | T-027 | 完成 | `Stage9DispatchTaskIntegrationTest` 3 测试（含并发与容量）；`DispatchView` 任务页 |
| T-068 | N-10 | 电池台账字段与状态维护、换电前后电量与状态联动 | T-019/T-026 | 完成 | `batteryLedgerAndSwapMaintainStatusAndLevels` |
| T-069 | N-11 | 角色-权限矩阵落实：V2 预置四角色与权限码、管理端权限收紧 | T-018 | 完成 | V2 种子 + 前端路由/菜单；角色矩阵见需求 §10.1 |
| T-070 | N-12 | Excel 批量导入：EasyExcel 4.0.3（ADR-014）、模板与车辆/电池/用户导入 | T-019/T-018 | 完成 | `excelTemplatesAndBatchImportReportRowErrors`；`BasicDataView`/`UserAdminView` 导入入口 |
| T-071 | N-13 | 演示数据重置：`POST /admin/demo-data/reset` + `tests/demo/reset-demo-data.mjs` | T-047/T-055 | 完成 | 脚本对隔离库执行输出 5 区域/12 电池/8 车辆，已验证 |
| T-072 | N-14 | 回归与验证证据更新 | T-059～T-071 | 完成 | 见下方验证记录与 `docs/verification.md` 第 10 节；未执行浏览器 E2E/部署环境压测（实际未执行项已注明） |

### 2026-12-28 阶段九验证记录（追加）

| 日期 | 范围 | 执行的测试 / 命令 | 结果 | 备注 |
|---|---|---|---|---|
| 2026-12-28 | 后端全量（阶段九后） | `mvn verify`（Spring Java Format validate、JUnit、Checkstyle） | 通过 | 56 tests / 0 failures / 0 errors / 0 skipped；新增 19 个测试（PolygonUtils 2、LoginAttemptService 2、Stage9Rules 8、Stage9DispatchTask 3、Stage9ImportAudit 3、File 新增 1）；Checkstyle 0 违规 |
| 2026-12-28 | 前端质量 | `npm run type-check、lint:check、format:check、test:unit:run、build-only` | 通过 | 类型检查、lint、格式、4 个 Vitest（2 文件）、生产构建通过；仍有 chunk >500 kB 警告（既有基线） |
| 2026-12-28 | 集成/并发/安全/Postman（隔离库 `campus_ebike_stage9_it`，端口 18080，dev profile） | `http-workflow.mjs`（s9http03，16/16）、`concurrency-workflow.mjs`（s9conc01，9/9）、`security-workflow.mjs`（s9sec01，10/10）、Newman（pm9a，26 请求/28 断言） | 通过 | 各脚本执行前通过 `/admin/demo-data/reset` 清空业务表以满足围栏互不重叠；脚本已同步适配：工单验收人不再为维修人本人、上传使用含 PNG 魔数的图片、安全脚本 XSS 区域与测试站不重叠 |
| 2026-12-28 | 演示数据重置脚本 | `tests/demo/reset-demo-data.mjs`（隔离库） | 通过 | 输出“Business data cleared. Demo data ready: 5 areas, 12 batteries, 8 vehicles.” |
| 2026-12-28 | 浏览器 E2E / JMeter / 部署环境测试 | 未执行 | 未执行 | 本轮未启动前端浏览器 E2E；JMeter 与部署/备份/冒烟仍按 ADR-011 由用户手动执行（T-047～T-052） |
