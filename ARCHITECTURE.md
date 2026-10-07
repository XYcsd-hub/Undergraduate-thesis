# 项目模块边界与依赖约定

本次采用按业务职责组织的模块化单体，保持 Vue 3、FastAPI、SQLAlchemy 和 MySQL。模块化以业务归属、依赖方向和可验证的接口契约为准，不以文件数量为标准。HTTP 路径、响应结构、数据库结构和页面模板保持兼容。

## 后端

```text
backend/
  app.py                    Uvicorn 入口，只创建应用
  application/
    factory.py              组装路由、生命周期和错误边界
    catalog.py              统一注册各模块的资源策略
    contracts.py            汇总模块拥有的输入契约
    records.py              通用创建、更新、删除及读取流程
    relations.py            跨模块引用保护、改名联动和上报人解除
  modules/
    accounts/               账号、登录、会话、权限依赖
    fleet/                  车辆、停车点、车辆状态历史
    operations/             工单、运维人员、派单与状态迁移
    energy/                 电池、换电站、库存与电池移动
    incidents/              违规、事故、事件归属与处理
    maintenance/            维保记录、计划与到期提醒
    geofences/              围栏与空间规则
    dashboard/              跨业务的只读统计与规则估算
  core/
    orm.py                  模型声明基础，不建立数据库连接
    database.py             数据库会话与只读版本检查
    transactions.py         事务写锁和通用记录定位
    clock.py                北京时间与日期解析
    errors.py               独立于 FastAPI 的业务错误
    validation.py           通用字段类型和校验构造
    resources.py            资源策略的不可变接口
    serialization.py        安全序列化
  web/                      HTTP 注册、响应、生命周期与异常处理
  integrations/
    diagnosis/              外部维保诊断调用
    maps/                   高德配置、日志脱敏与固定上游代理
```

各业务模块拥有自己的 `models.py`、`schemas.py`、`policies.py` 和 `routes.py`；有复杂状态操作的模块提供 `service.py`，围栏的空间算法集中在 `geometry.py`。账号模块单独提供认证依赖，统计模块负责只读聚合。

通用记录流程通过 `ResourcePolicy` 调用模块提供的校验、初始状态、更新联动、可见范围和展示规则。例如，事件的上报人设置与归属过滤由事件模块拥有；电池库存与健康度由电池模块拥有。通用 CRUD 不再包含针对全部实体的长条件分支。

跨业务联动集中在应用层。例如，车辆编号修改后同步工单、事件、维保和电池的显示编号，以及删除资产前检查外部引用。车辆模块因此无需导入这些模块的路由或服务。运维和电池服务对车辆模型存在必要的显式依赖；车辆服务不反向依赖它们，避免循环调用。

依赖方向：

1. `core` 不引用业务模块、应用层、HTTP 层或外部集成。
2. 业务模型、输入契约和规则依赖共享基础；复杂服务接收调用方提供的数据库会话，不自行提交或建立连接。
3. 应用层协调资源策略及跨模块关系，HTTP 适配器负责权限、参数、提交和响应。
4. 应用工厂负责组装。外部服务接入放在 `integrations`，入口文件不包含网络调用或业务规则。

根目录的 `models.py`、`services.py`、`domain.py`、`auth.py`、`db.py` 等保留薄兼容入口，用于现有初始化脚本和导入路径；业务实现位于归属模块。新的生产代码应直接导入拥有该职责的模块，避免通过兼容入口形成新的隐式依赖。

## 前端

```text
frontend/src/
  app/navigation.js         聚合模块路由、菜单与默认首页
  features/
    accounts/               账号 API、会话、可注入的路由授权
    fleet/                  车辆/停车 API、表单与校园配置
    operations/             工单/人员 API、表单、路由
    energy/                 电池/换电站 API、表单、路由
    incidents/              事件 API、表单和共用工作区逻辑
    maintenance/            维保 API、表单、路由
    geofences/              围栏 API
    dashboard/              看板 API 与路由
  shared/
    http/                   Axios 客户端与错误处理
    forms/                  字段校验、完整重置、日期转换
    maps/                   SDK、坐标、标记、生命周期、状态组件
    charts.js               图表能力
  views/                    原页面模板及页面组合
  router/index.js           路由组装与授权回调接入
```

页面直接导入需要的业务 API 和表单契约，不再依赖包含全部资源的 API 对象。共享 HTTP 客户端不导入账号状态，通过 `configureSessionAdapter` 注入读取令牌和清理会话的回调；共享能力因此可以独立验证，也可更换账号状态实现。

路由、角色要求、菜单名称和顺序由同一份模块路由元数据声明。应用外壳和路由器消费这份数据，减少新增页面时修改多处菜单和权限清单的风险。

管理员与普通用户的事件页面保留各自模板，复用 `useIncidentWorkspace` 的状态、筛选、加载、重置与保存逻辑。普通用户模式不能执行管理命令；最终权限仍由后端判定。地图技术能力与校园业务坐标配置分开，SDK 不依赖车辆 API 或账号模块。

原 `api/index.js`、`utils/forms.js`、`utils/map.js` 等保留兼容导出；新增页面使用 `features` 与 `shared` 的明确接口。

## 如何扩展

- 修改某项业务的字段或校验，先修改该模块的模型、输入契约和策略；数据库变更另建迁移。
- 新增资源时实现本模块策略，并在应用的资源目录、契约目录及路由组装处注册，不修改通用 CRUD 的业务分支。
- 新增跨模块联动时放入应用层，保持底层业务服务的依赖单向。
- 新增前端页面时，在对应业务模块声明 API、表单和路由元数据；外壳自动使用该元数据生成菜单。
- 共享层只接收明确的参数或回调，不通过全局业务状态偷取依赖。

## 验证

`backend/tests/test_architecture.py` 检查依赖方向、循环导入、通配符导入、无数据库配置时的模型/输入契约加载，以及 14 张表的冻结结构契约。`frontend/tests/architecture.test.mjs` 检查共享层与页面依赖、导航权限矩阵，以及替换会话后旧请求的 401 不会清理新会话。

现有 API、MySQL 并发、迁移、日志、表单、浏览器和真实地图检查继续作为行为兼容的验收依据。模块化不要求迁移正式数据库；历史迁移和已有业务数据保持原样。本轮实际结果见 `verification/modularity.json`。
