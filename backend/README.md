# 校园共享电动车管理后端

Python 3.11+、FastAPI、SQLAlchemy、PyMySQL 和 Alembic。本机 MySQL 8.0+ 保存账户、会话和业务数据；API 前缀为 `/api`，默认绑定 `127.0.0.1:8080`。

## 配置、初始化与启动

从 `.env.example` 复制 `.env`，仅配置非敏感设置；数据库凭据使用已有本机环境变量 `DB_USERNAME`、`DB_PASSWORD`，实际凭据不写入配置文件。连接固定为 `localhost:3306/undergraduate`。不读取服务器账户变量，不打印凭据；SQLAlchemy 隐藏错误中的绑定参数。

在此目录使用已确认可运行的 Python 3.11+ 创建 `.venv`；若 Windows 的 `py` 启动器可用，命令如下，否则使用解释器完整路径：

```powershell
py -3 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.lock
.\.venv\Scripts\python.exe init_db.py
.\.venv\Scripts\python.exe bootstrap.py
.\start.bat
```

如果当前 `.venv` 由 uv 创建且没有 pip，使用 `uv pip install --python .venv\Scripts\python.exe -r requirements.lock` 安装锁定依赖。

`init_db.py` 显式创建不存在的数据库并升级 Alembic，不创建账户或样例。`bootstrap.py` 只创建首个管理员，交互输入至少 8 位密码；也可读取 `BOOTSTRAP_ADMIN_PASSWORD`，但不要将密码放入命令行、源码或提交文件。已有管理员时拒绝覆盖。普通账户在登录页注册，管理员也可以创建账户。

可选执行 `.\.venv\Scripts\python.exe seed_demo.py`，在空车辆、停车点库中插入 3 个停车点和 2 辆车辆，不建立默认密码账号。该命令有一次性标记，重复执行或删除样例后的重新执行不会自动补回数据；遇到已有资产时拒绝混入样例。

`start.bat` 只运行 `serve.py`。应用启动检查当前 revision、必需字段和业务写锁记录；缺少迁移时停止并提示，不建表、不运行迁移、不种样例。配置项：

| 变量 | 默认与用途 |
| --- | --- |
| `APP_HOST` | `127.0.0.1`，本机监听地址 |
| `APP_PORT` | `8080`，API 端口 |
| `SESSION_HOURS` | `8`，登录会话绝对有效期，允许 1–168 小时 |
| `DEEPSEEK_API_KEY` | 可空，仅后端保存的可选维保诊断密钥 |
| `DEEPSEEK_MODEL` | 诊断模型，使用账户实际可用的模型名称 |

密码使用 Argon2 哈希，数据库仅保存令牌 SHA-256 摘要。到期会话返回 401；注销、管理员改密和账号删除撤销相应会话。管理员角色修改与删除须保留至少一个管理员。

## 本机高德地图

双击根目录 `配置地图.cmd`，在本机隐藏输入 Web 端(JS API) Key 和对应安全密钥。配置工具只写专属 Windows 用户环境变量 `UNDERGRADUATE_AMAP_JSAPI_KEY`、`UNDERGRADUATE_AMAP_SECURITY_CODE`，不写凭据文件或输出实际值；后台也可从进程环境读取，兼容 `AMAP_JSAPI_KEY`、`AMAP_SECURITY_CODE`。后端在 Windows 上只读用户环境，重新启动服务即可读取新配置。

`GET /map/config` 只返回浏览器公开 Key、代理地址及配置状态，绝不返回安全密钥。配置了安全密钥时，`GET /_AMapService/{path}` 按官方规则代理到固定高德地址，并在服务端附加安全密钥；允许旧 Key 已验证可用的直连兼容模式。代理不会接受任意目标 URL、路径穿越、客户端安全密钥覆盖或不匹配的 Key。前端开发与预览由 Vite 同源转发，无需额外的代理服务。

使用 `setup_amap.py --import-project-key` 可以恢复原项目公开 Key 到本机环境；已有不同本机 Key 时拒绝自动覆盖。新申请的 Key 需要配套安全密钥，本机工具默认让已有内容保持不变。配置更换后重启后端并刷新浏览器。

## 现有数据库迁移

先保留可恢复的数据库备份，再显式运行 `init_db.py`。`0001_initial_schema` 固定原始 14 张表，不导入现行模型生成历史结构；`0002_integrity_security` 添加事件上报人、工单停车点 ID、会话到期时间、查询索引与长期文本类型，撤销迁移前的会话。

只有空的车辆 ID 且车辆编号精确、唯一匹配时才自动回填，包括工单、事件、维保和电池车辆关联。原有非空关联即使有冲突也不会被覆盖。旧事件上报人不能可靠推导时保持空，仅管理员可见；历史日期时间不批量平移。重复电池车辆绑定保留全部记录并暂不建立该唯一约束，待人工核查后另行处理；没有冲突的库建立唯一约束。

若旧数据库有表但没有 Alembic 版本，默认拒绝接管。仅在备份并核查后，可显式执行：

```powershell
.\.venv\Scripts\python.exe audit_data.py
.\.venv\Scripts\python.exe init_db.py --adopt-legacy
```

`--adopt-legacy` 只接管 14 张表及全部列名完全匹配原始版本的数据库，先登记 `0001` 再升级；不同结构拒绝自动处理。`audit_data.py` 全程只读，报告记录 ID 与冲突类型，不输出密码哈希、令牌或描述全文。它覆盖无法解析的车辆关联、重复电池归属、双重位置、失效引用、无上报人的旧事件、调度目的地及人员占用等问题。

`0002` 涉及会话撤销与长期文本，不提供自动降级，避免截断数据或丢失新字段；回退使用已验证的备份。后续变更新增独立 Alembic revision，不修改已发布 revision 的含义：

```powershell
.\.venv\Scripts\python.exe -m alembic revision --autogenerate -m "change description"
# 检查生成的迁移后显式执行
.\.venv\Scripts\python.exe -m alembic upgrade head
```

## 测试

默认测试使用独立 SQLite；临时文件统一放在 `D:\Data\.temp`。在此目录执行：

```powershell
$testOutput = Join-Path 'D:\Data\.temp' ('thesis-tests-' + [guid]::NewGuid().ToString('N'))
.\.venv\Scripts\python.exe -m pytest -p no:cacheprovider --basetemp $testOutput
```

真实迁移回归通过 Alembic 创建 `0001`、插入旧记录、升级 `0002`，检查保留、回填、会话撤销、长文本和冲突处理。它不以 `metadata.create_all` 替代迁移验证。

MySQL 回归通过以下入口执行，无需在命令行输入密码：

```powershell
.\.venv\Scripts\python.exe run_mysql_tests.py
```

该命令使用本机 `DB_USERNAME`、`DB_PASSWORD`，默认生成全新的 `undergraduate_test_<uuid>`，创建前确认不存在，设置匹配的 `ALLOW_DATABASE_RESET` 后才运行测试。可用 `--suite mysql` 只运行 MySQL 专用检查。若显式指定 `--database`，名称必须以 `undergraduate_test_` 开头且尚不存在；现有库一律拒绝重建。测试结束保留本次库并打印名称，不自动删除，不操作正式 `undergraduate`。手动使用 `TEST_DATABASE_URL` 时还须提供与该库名精确匹配的 `ALLOW_DATABASE_RESET`，不要把实际凭据粘贴进可记录的命令行。

API 测试覆盖匿名/管理员/普通用户权限、不同用户事件隔离、状态转换、资产关系、重复操作、校验与错误响应。MySQL 集成检查补充排序规则、并发写锁、事务回滚及持久化边界。未连接真实服务的自动化检查不能证明本机防火墙、真实地图 SDK、DeepSeek 权限和外网链路可用。

## 接口与业务约定

所有响应保留 `success`、`message`、`data`、`timestamp` 包装；校验、鉴权、缺失、冲突和服务异常分别使用适当的 HTTP 状态码。普通用户只读车辆、停车点、换电站，只创建和查看自己的事件；事件处理、资产和工单写入由管理员执行。

仅提交明确允许的字段；PATCH 风格的 PUT 修改只更新实际传入的字段。工作流状态和完成时间由专用操作维护，上报接口不接受处理结果、保险处理或他人上报人。工单调度使用 `sourceParkingLotId`、`targetParkingLotId`，保留原 `sourceArea`、`targetArea` 字段便于显示与历史兼容。

日期为 `YYYY-MM-DD`，带时区时间点先转换为北京时间；时间点响应带 `+08:00`。新文本字段支持正常长描述与围栏坐标；不完整或非法数值、范围、日期和围栏形状会被拒绝。

地图和 AI 均可不配置。AI 诊断需要管理员权限，仅分析提交的描述，不自动读取车辆档案；测试使用 HTTP 替身验证成功与失败路径，真实调用需另外验证。
