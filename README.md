# 校园共享电动车管理系统

毕业设计用的本机及受控答辩演示项目。前端使用 Vue 3，后端使用 Python/FastAPI，业务数据和账户持久化在本机 MySQL。服务默认只监听 `127.0.0.1:8080`；浏览器本地保存登录令牌和必要用户信息，不保存账号密码或模拟业务数据库。

## 功能与权限

- 管理员管理车辆、停车点、围栏、运维人员、电池、换电站、工单、维保以及事件处理。
- 普通使用者查询车辆、停车点和换电站，上报违规或事故，并查看自己的事件。资产修改、删除和工单动作由后端限制为管理员权限。
- 工单状态转换、人员占用、停车容量和电池归属在事务中校验；受控演示通过数据库写锁串行业务写入，优先保证一致性。
- 地图只显示具备有效坐标的资源；未上报位置不生成随机位置。围栏支持圆形和多边形，地图和规则校验使用相同坐标输入。
- 看板统计来自数据库；需求预测明确标注为当前车辆数量驱动的规则估算，未接入历史需求预测模型。

## 环境与结构

项目按业务职责模块化，后端的模型、输入契约、规则和路由归属各业务模块，前端按功能拆分 API、表单和路由元数据。共享层与业务层采用单向依赖，跨业务关系由应用层协调。目录、扩展方式和依赖检查见 [模块架构说明](ARCHITECTURE.md)。

需要可正常运行的 Python 3.11+、本机 MySQL 8.0+、Node.js 18+ 和 npm。数据库固定为 `localhost:3306/undergraduate`，使用 `utf8mb4` 和大小写敏感排序规则 `utf8mb4_0900_as_cs`。

```text
backend/       FastAPI 路由、认证、输入校验、业务事务、SQLAlchemy 模型
  migrations/  固定版本的 Alembic 数据库迁移
  tests/       API、权限、业务和真实迁移回归
frontend/      Vue 3、Element Plus、ECharts、Vite
  src/utils/   表单、日期、地图、请求和图表公共逻辑
  tests/       单元测试及隔离浏览器验证
```

## 首次启动（Windows）

完成下方依赖安装、数据库初始化和首次管理员创建后，双击根目录的 [启动项目.cmd](启动项目.cmd)，会分别打开后端与前端两个终端并启动服务。终端在服务停止或报错后保持打开，便于查看输出；在对应终端按 `Ctrl+C` 停止该服务。默认前端地址为 `http://localhost:5173`，后端为 `http://127.0.0.1:8080`。需要只检查启动条件时，执行 `启动项目.cmd --check`。

在 `backend` 目录准备虚拟环境。以下 `py` 命令需要该启动器已可用；否则改用已确认可运行的 Python 解释器完整路径，不使用 Microsoft Store 的执行别名。

```powershell
cd backend
py -3 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.lock
# 若现有 .venv 由 uv 创建且没有 pip，使用：
uv pip install --python .venv\Scripts\python.exe -r requirements.lock
```

从 `backend/.env.example` 复制 `.env`，只设置监听地址、端口等非敏感选项。数据库凭据使用本机环境变量 `DB_USERNAME`、`DB_PASSWORD`；实际凭据不写入配置、源码或提交文件，不使用服务器数据库凭据。

首次初始化需要显式执行：

```powershell
.\.venv\Scripts\python.exe init_db.py
.\.venv\Scripts\python.exe bootstrap.py
# 可选：仅在空车辆/停车点数据库中插入演示资产
.\.venv\Scripts\python.exe seed_demo.py
.\start.bat
```

`bootstrap.py` 交互输入首个管理员密码，要求至少 8 位；也可从本机 `BOOTSTRAP_ADMIN_PASSWORD` 环境变量读取。没有默认弱密码账号，普通账户通过注册创建。普通启动只检查数据库版本，不自动建表、升级、插入样例或重置账户。已有数据库升级与历史冲突处理见 [后端说明](backend/README.md)。

在第二个终端启动前端：

```powershell
cd frontend
npm ci
npm run dev
```

浏览器打开 `http://localhost:5173`。开发服务器把 `/api` 代理到本机后端。前端使用 `npm run build` 构建；`npm run preview` 用于本机预览构建结果，后端需另行运行。

## 可选地图与 AI

地图通过本机后端自动配置，前端无需填写 `.env.local`。根目录的 [配置地图.cmd](配置地图.cmd) 会打开本机隐藏输入的配置工具，把 `UNDERGRADUATE_AMAP_JSAPI_KEY`（Web 端 JS API Key）及 `UNDERGRADUATE_AMAP_SECURITY_CODE`（安全密钥）保存到 Windows 用户环境；不在源码、配置文件、命令行参数或日志里保存实际值。配置后重新启动后端即可生效，也可直接在进程环境设置这些变量。后端兼容 `AMAP_JSAPI_KEY`、`AMAP_SECURITY_CODE` 别名。

前端从 `/map/config` 读取公开 Key 及代理地址，安全密钥只由后端 `/_AMapService` 代理附加。配置了对应安全密钥时自动启用代理；已验证仍可直连的旧 Key 保留兼容模式。新申请 Key 应同时配置对应安全密钥，要求见 [高德官方说明](https://lbs.amap.com/api/javascript-api-v2/guide/abc/jscode)。本机已有的公开 Key 可以由 `backend/setup_amap.py --import-project-key` 从项目原版本恢复，但只有当前用户环境没有不同 Key 时才会执行恢复。

开发和构建预览都代理 `/map` 与 `/_AMapService` 到同一个本机后端；无需另装 Nginx 或租用代理服务器。高级部署仍可用进程环境 `VITE_AMAP_KEY`、`VITE_AMAP_SERVICE_HOST` 显式覆盖公开配置，不要把安全密钥放入任何 `VITE_` 变量。

地图未配置、脚本加载失败或超时时会显示明确提示，并可通过“重试加载地图”按钮重试；列表与核心业务仍可使用。车辆没有实际 GPS 时不生成位置标记。AI 维保诊断为可选管理员功能，密钥仅放在后端 `DEEPSEEK_API_KEY`，模型由 `DEEPSEEK_MODEL` 配置；不将后端密钥传给浏览器。

## 验证与数据维护

后端 SQLite 回归使用临时测试库，MySQL 回归必须使用独立库，测试会重建测试库业务表。不要指向正式 `undergraduate` 库。无需在命令行输入数据库密码的入口为：

```powershell
cd backend
.\.venv\Scripts\python.exe run_mysql_tests.py
```

此入口从本机环境读取数据库凭据，默认生成全新的 `undergraduate_test_<uuid>`，创建前确认不存在，并设置匹配的测试重建授权。测试结束保留该库并打印名称，便于核查与之后清理；不接触正式库。其他后端测试命令、迁移验证和只读数据核查见 [后端说明](backend/README.md)。前端执行 `npm test`、`npm run build`；隔离浏览器检查执行 `npm run test:browser`，需要可用的 Playwright 与 Chrome。

`npm run test:browser` 使用地图 SDK 替身，AI 测试使用 HTTP 返回替身；它们验证页面生命周期、输入与返回格式及失败处理。`npm run test:amap` 使用真实 Chrome、高德在线 SDK、底图网络及本机后端公开配置，业务 API 使用隔离记录，不写正式库；它检查四个地图页面与失败重试，结果和截图保存到 `verification/amap/`。该检查需要已配置的有效高德 Key、Playwright 与可用网络；真实 DeepSeek 调用仍需单独验证。

真实前端、API 与 MySQL 的一次性联调入口是 `backend/verify_live.py`。它创建全新独立测试库，启动仅监听本机的临时服务，通过实际登录和表单操作验证业务，再重启 API 检查数据持久化；运行后关闭自己启动的服务并保留测试库。需提供可用的 Playwright 模块和 Chrome（或通过 `BROWSER_EXECUTABLE` 指定浏览器）；`PLAYWRIGHT_MODULE` 可指定已安装模块的路径。此联调仍使用高德 SDK 替身，不调用真实地图或 AI 服务。结果写入 `verification/live-check.json`，临时日志位于 `D:\Data\.temp`。

逐项修复记录、验收结果与答辩演示步骤见 [修复与验证记录](verification/README.md)。

日期使用 `YYYY-MM-DD`，时间点统一解释为北京时间并在 API 响应中带 `+08:00`。旧时间记录不会被批量平移。旧事件缺少可证实上报人时保持未归属，仅管理员可见；其他旧数据冲突通过 `backend/audit_data.py` 只读报告，系统不会自行删除或猜测归属。
