# 校园共享电动车管理系统

校园共享电动车运维调度管理系统的毕业设计项目。项目采用前后端分离结构，提供车辆与电池管理、停车点与换电站管理、运维工单、安全事件、维保和数据看板等功能。

> 当前仓库配置面向本地演示：后端使用 H2 内存数据库，前端登录使用浏览器 `localStorage` 中的模拟账号。它尚未配置生产环境身份认证或持久化数据库，请勿直接用于生产部署。

## 功能模块

- **数据看板**：查看运营统计、区域分析、时间分析和需求预测。
- **车辆与定位**：管理车辆信息、状态、电量、位置及状态变化记录。
- **停车与电子围栏**：管理停车点、停车位和地理围栏，并检查区域与停车违规。
- **电池与换电站**：管理电池健康、电池位置、充电周期和换电站状态。
- **运维调度**：管理运维人员、工单分配、接单、处理和完成流程。
- **安全与维保**：处理违规、事故、安全上报和车辆维保记录。
- **角色界面**：提供管理员管理页面和普通使用者页面；当前角色校验由前端演示逻辑实现。

## 技术栈

| 部分 | 技术 |
| --- | --- |
| 前端 | Vue 3、Vue Router、Element Plus、Axios、ECharts、Vite |
| 后端 | Java 21、Spring Boot 3.2、Spring Data JPA、MyBatis-Plus、H2 |

## 项目结构

```text
.
├── backend/              # Spring Boot REST API
│   ├── src/main/java/    # Controller、Service、Repository、Entity
│   └── src/main/resources/application.properties
└── frontend/             # Vue 3 + Vite 单页应用
    ├── src/api/          # 后端 API 封装
    ├── src/router/       # 页面路由及前端角色限制
    └── src/views/        # 业务页面
```

## 环境要求

- JDK 21
- Maven 3.6 或更高版本
- Node.js 18 或更高版本，以及 npm

## 本地运行

在项目根目录打开两个终端，分别启动后端和前端。

### 1. 启动后端

```bash
cd backend
mvn spring-boot:run
```

后端默认监听 `http://localhost:8080`，API 路径以 `/api` 开头。H2 控制台地址为 `http://localhost:8080/h2-console`。应用启动时会在空数据库中插入少量停车点和车辆演示数据。

### 2. 启动前端

```bash
cd frontend
npm ci
npm run dev
```

Vite 默认地址为 `http://localhost:5173`。开发服务器会将 `/api` 请求代理到 `http://localhost:8080`。

也可以在 `frontend` 目录执行 `npm run build` 构建前端静态文件，或执行 `npm run preview` 本地预览构建产物。

## 演示账号

首次在浏览器登录时，前端会在当前浏览器的 `localStorage` 中初始化以下账号：

| 角色 | 用户名 | 密码 |
| --- | --- | --- |
| 管理员 | `admin` | `123456` |
| 使用者 | `user1` | `123456` |

账号、密码和模拟令牌都保存在浏览器端。这仅用于毕业设计演示，不构成后端认证或安全的用户管理机制。清除浏览器站点数据会重置本地账号。

## 数据与配置说明

- 后端数据库默认配置为 `jdbc:h2:mem:evdb`，数据只存在于运行中的后端进程；重启后端后数据会重置，并重新初始化演示数据。
- 后端监听端口、数据库连接和 H2 控制台设置位于 `backend/src/main/resources/application.properties`。
- 前端 API 请求使用相对路径 `/api`，本地代理配置位于 `frontend/vite.config.js`。
- 地图页面依赖高德地图 JS API。部署或分享项目时，请在 `frontend/index.html` 中配置由你管理的地图密钥，并按高德地图平台要求设置密钥安全策略；不要提交私有密钥。

## API 概览

主要 REST 资源包括：

| 路径 | 资源 |
| --- | --- |
| `/api/dashboard` | 看板统计、区域与时间分析、需求预测 |
| `/api/vehicles` | 车辆、车辆状态和位置 |
| `/api/batteries` | 电池及电池状态 |
| `/api/stations` | 换电站 |
| `/api/parking-lots` | 停车点 |
| `/api/geofences` | 地理围栏与区域检查 |
| `/api/personnel` | 运维人员 |
| `/api/work-orders` | 运维工单 |
| `/api/violations`、`/api/accidents` | 违规和事故记录 |
| `/api/maintenance` | 维保记录 |

多数接口返回统一的 `ApiResponse` 响应。可从 `backend/src/main/java/com/campus/ev/controller/` 查看各资源的具体路由和参数。
