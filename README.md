# 游迹空间（atom-traveler）

出行轨迹分析与旅游智能服务平台，采用**前后端分离**架构：

- `frontend/`：Vue 3 + Vite + Vue Router + Axios + Papa Parse + 高德 JS API
- `backend/`：Java 17 + Spring Boot 3.2 + MyBatis + MySQL 8 + Redis + Spring Security + SLF4J/Logback

原 Node.js/Express 后端（`src/server.js`、`src/trajectory-model.js`）已迁移到 Spring Boot 后端，前端开发服务器把 `/api` 代理到后端。

## 目录结构

```text
.
├─ frontend/                     # 前端工程（独立 package.json）
│  ├─ src/                       # Vue 页面、组件、路由、样式
│  ├─ index.html
│  ├─ vite.config.js             # /api 代理到后端，envDir 指向仓库根目录
│  └─ package.json
├─ backend/                      # 后端工程（Maven / Spring Boot）
│  ├─ pom.xml
│  ├─ mvnw / mvnw.cmd            # Maven Wrapper
│  ├─ sql/init.sql               # MySQL 建库、建表、RBAC 初始数据
│  └─ src/main/
│     ├─ java/com/atomtraveler/  # 控制器、服务、MyBatis Mapper、安全配置、轨迹模型
│     └─ resources/              # application.yml、Mapper XML、日志配置、模型权重
├─ docs/                         # 需求文档、图源、测试数据
├─ scripts/                      # 模型权重导出脚本
├─ .run/                         # IntelliJ IDEA 共享运行配置
├─ .env                          # 本地密钥与数据库配置（不提交）
└─ .env.example
```

## 技术栈与课程要求对应

| 要求 | 实现 |
|---|---|
| 前后端分离 | Vue 前端与 Spring Boot 后端为两个独立工程，前端通过 Vite 代理 `/api` |
| 前端框架 | Vue 3、Vue Router、Vite |
| 后端框架 | Spring Boot 3.2.5、Spring MVC、MyBatis 3.0.4（XML Mapper） |
| 数据库 | MySQL 8.0，DDL/初始数据见 `backend/sql/init.sql`；另提供无 MySQL 时的 H2 演示 Profile |
| 缓存 | Redis（`spring-boot-starter-data-redis`）：系统开放状态缓存、高德路线规划结果缓存 |
| 日志框架 | SLF4J + Logback，控制台与滚动文件日志（`backend/logs/atom-traveler.log`） |
| 权限认证框架 | Spring Security：基于 Session 的登录认证、BCrypt 密码加密、方法级 `@PreAuthorize` 鉴权 |
| 基本 RBAC | `sys_user` / `sys_role` / `sys_permission` / `sys_user_role` / `sys_role_permission`，权限与角色、用户绑定 |

## 快速开始

### 1. 环境

- Node.js 22+（当前验证环境为 24）
- JDK 17+（当前验证环境为 21）
- Maven 3.9+（可直接使用 `backend/mvnw.cmd`，无需全局安装）
- MySQL 8.0（数据库名 `atom_traveler`）
- Redis（默认 `127.0.0.1:6379`）

### 2. 配置 `.env`

在仓库根目录保留或复制 `.env.example` 为 `.env`，按需填写：

```properties
# 前端（Vite 通过 envDir 读取根目录 .env）
VITE_AMAP_KEY=
BACKEND_URL=http://127.0.0.1:8080

# 后端
AMAP_WEB_KEY=
SILICONFLOW_API_KEY=
MYSQL_HOST=127.0.0.1
MYSQL_PORT=3306
MYSQL_DATABASE=atom_traveler
MYSQL_USERNAME=root
MYSQL_PASSWORD=你的MySQL密码
REDIS_HOST=127.0.0.1
REDIS_PORT=6379
BACKEND_PORT=8080
SYSTEM_START_OPEN=true
```

> `.env` 已被 `.gitignore` 忽略，密钥不会进入 Git。迁移后的后端通过 `spring.config.import` 读取仓库根目录 `.env`。

### 3. 初始化数据库

```bash
mysql --default-character-set=utf8mb4 -uroot -p < backend/sql/init.sql
```

脚本会创建数据库 `atom_traveler`、RBAC 五张表、`sys_config` 表，并写入演示账号与权限数据。

### 4. 启动 Redis

使用本机 Redis 服务，或手动启动 Redis：

```bash
redis-server
```

（本机已下载便携版 Redis 时可执行 `D:\redis\redis-server.exe D:\redis\redis.windows.conf`。）

### 5. 启动后端

```bash
cd backend
mvnw.cmd spring-boot:run
```

或在 IntelliJ IDEA 中把 `backend/pom.xml` 作为 Maven 项目导入，运行 `com.atomtraveler.AtomTravelerApplication`，默认端口 `8080`。

无 MySQL 时可用 H2 文件数据库快速演示（数据库文件位于 `backend/data/`）：

```bash
cd backend
mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=h2"
```

### 6. 启动前端

```bash
cd frontend
npm install
npm run dev
```

打开 `http://localhost:5173`。前端通过 Vite 代理把 `/api` 转发到 `http://127.0.0.1:8080`。

### 7. 演示账号

初始账号保存在数据库中，密码使用 BCrypt 加密（见 `backend/sql/init.sql`）：

| 账号 | 密码 | 角色 |
|---|---|---|
| `Step_miao` | `@Sst232617` | ADMIN（管理员） |
| `user1` | `123456` | USER（普通用户） |

登录成功后返回 `{ user: { username, role, permissions }, systemEnabled }`，其中 `role` 为 `admin` / `user`，与前端现有逻辑兼容。

## 后端接口

所有接口前缀为 `/api`。除登录、当前用户、退出和系统状态外，其余接口都要求登录并具备对应 RBAC 权限。

| 方法与路径 | 说明 | 权限 |
|---|---|---|
| `POST /api/auth/login` | 账号密码登录，写入 Session Cookie | 公开 |
| `GET /api/auth/me` | 当前登录用户与系统开放状态 | 公开（未登录返回 401） |
| `POST /api/auth/logout` | 退出登录，销毁 Session | 公开 |
| `GET /api/system/status` | 系统是否开放 | 公开 |
| `POST /api/admin/system-status` | 管理员开关系统 | `system:manage` |
| `GET/POST/PUT/DELETE /api/admin/users...` | 用户列表、创建、启停、删除 | `user:manage` |
| `GET /api/admin/roles` | 角色与权限列表 | `user:manage` |
| `POST /api/route-plan` | 高德路线规划代理（驾车/步行/骑行），带 Redis 缓存 | `route:plan` |
| `POST /api/travel-ai` | 旅游 AI 问答 | `travel:ai` |
| `POST /api/spot-analysis` | 景点 AI 分析（游览建议、预算区间） | `spot:analyze` |
| `POST /api/trajectory-analysis` | 轨迹分析（高德 POI + AI，失败时规则兜底） | `trajectory:analyze` |
| `POST /api/path-completion` | BiGRU 轨迹补全（模型权重在 `backend/src/main/resources/model/agent3-weights.json`） | `path:complete` |

## RBAC 权限设计

- 管理员角色 `ADMIN` 拥有全部权限，普通角色 `USER` 拥有业务权限：`route:plan`、`travel:ai`、`spot:analyze`、`trajectory:analyze`、`path:complete`。
- 管理权限：`system:manage`（系统开关）、`user:manage`（用户与角色管理）。
- 后端通过 `DatabaseUserDetailsService` 从数据库加载用户的角色与权限，转换为 Spring Security 的 `ROLE_*` 与权限 Code；控制器使用 `@PreAuthorize("hasAuthority('...')")` 做方法级鉴权。
- 系统关闭时，普通用户登录返回 403，已登录普通用户调用业务 API 返回 503；管理员不受影响，可重新开放系统。

## 日志与缓存

- 日志：`backend/src/main/resources/logback-spring.xml`，输出到控制台与 `backend/logs/atom-traveler.log`，按天/大小滚动压缩。
- Redis：
  - `atom:system:enabled`：系统开放状态缓存（持久化值仍在 `sys_config` 表，Redis 不可用时自动回退数据库）
  - `atom:amap:route:*`：路线规划结果缓存（10 分钟）

## 构建与测试

```bash
# 后端编译/打包
cd backend
mvnw.cmd -DskipTests package

# 前端构建
cd frontend
npm run build
```

## 说明

- 轨迹补全模型已从 Node 版完整迁移为 Java 实现，测试样例（`docs/测试集合/模块6.csv`）与原 Node 模型输出逐点一致。
- 地图地点搜索、旅游景点分段路线仍由前端直接调用高德 JS/Web 服务（使用 `VITE_AMAP_KEY`）；其余涉及密钥的路线规划、逆地理编码和 AI 调用都由后端完成。
- 本项目为课程演示项目，请勿将演示账号和密钥用于正式生产环境；如密钥曾提交到仓库，建议轮换。
