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
| 缓存 | Redis（`spring-boot-starter-data-redis`）：系统开放状态、高德逆地理编码、高德路线规划、景点 AI 分析结果缓存 |
| 日志框架 | SLF4J + Logback，控制台与滚动文件日志（`backend/logs/atom-traveler.log`） |
| 权限认证框架 | Spring Security + 可撤销 Token 会话、BCrypt 密码加密、CSRF 双提交校验、方法级 `@PreAuthorize` 鉴权 |
| 基本 RBAC | `users` / `roles` / `permissions` / `user_roles` / `role_permissions` / `admin_audit_logs` |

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
TOKEN_SECRET=请填写随机长字符串
TOKEN_TTL_HOURS=12
COOKIE_SECURE=false
```

> `.env` 已被 `.gitignore` 忽略，密钥不会进入 Git。迁移后的后端通过 `spring.config.import` 读取仓库根目录 `.env`。

### 3. 初始化数据库

```bash
mysql --default-character-set=utf8mb4 -uroot -p < backend/sql/init.sql
```

脚本会创建数据库 `atom_traveler` 中的 `users`、`roles`、`permissions`、`user_roles`、`role_permissions`、`admin_audit_logs`、`sys_config` 表，并写入角色、权限与演示账号。

### 4. 启动 Redis

使用本机 Redis 服务，或手动启动 Redis：

```bash
redis-server
```

（本机便携版 Redis 放在仓库同级目录，执行 `D:\java_qm\redis\redis-server.exe D:\java_qm\redis\redis.windows.conf`。配置文件已设置 `maxmemory 256mb` 与 `maxmemory-policy allkeys-lru`。）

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
| `Step_miao` | `@Sst232617` | ADMIN（管理员，可使用两个模式并管理普通账号） |
| `user1` | `123456` | USER（普通用户，默认仅有旅游模式） |

登录成功后返回 `{ user: { id, username, role, roles, permissions, status, academicAccess, academicAccessExpiresAt, tourismAccess }, systemEnabled }`，其中 `role` 为 `admin` / `user`。前端不再使用可篡改的 localStorage 角色字段，而是从 `/api/auth/me` 恢复状态。

## 后端接口

所有接口前缀为 `/api`。除登录、当前用户、退出和系统状态外，其余接口都要求登录并具备对应 RBAC 权限。

| 方法与路径 | 说明 | 权限 |
|---|---|---|
| `POST /api/auth/login` | 账号密码登录，签发 Token（HttpOnly Cookie）与 CSRF Cookie | 公开 |
| `GET /api/auth/me` | 返回当前账号状态、角色、有效权限、学术授权与系统开放状态 | 公开（未登录返回 401） |
| `POST /api/auth/logout` | 撤销当前会话并清理 Cookie | 公开（需 CSRF 头） |
| `GET /api/system/status` | 系统是否开放 | 公开 |
| `POST /api/admin/system-status` | 管理员开关系统 | `system:manage` |
| `GET /api/admin/cache/stats` | 三类缓存的命中率、回源次数、耗时与错误统计 | `system:manage` |
| `POST /api/admin/cache/evict` | 按业务前缀使用 SCAN 清理缓存，`business` 可为 `amap-regeo` / `amap-route` / `spot-analysis` | `system:manage` |
| `GET /api/admin/users` | 账号列表，支持 `keyword` / `role` / `status` / `academicAccess` 筛选 | `user:list`（搜索还需 `user:search`） |
| `POST /api/admin/users` | 创建普通账号（初始 `ACTIVE`，默认仅旅游模式） | `user:create` |
| `PATCH /api/admin/users/{id}/academic-access` | 开通/关闭学术模式授权，可选永久或到期时间 | `user:academic-access:update` |
| `PATCH /api/admin/users/{id}/status` | 停用/启用普通账号，立即撤销其会话 | `user:status:update` |
| `POST /api/admin/users/{id}/reset-password` | 重置普通账号密码，立即撤销其会话 | `user:password:reset` |
| `GET /api/admin/audit-logs` | 分页查看账号管理审计记录 | `audit:read` |
| `GET /api/admin/roles` | 角色与权限列表 | `user:list` 或 `user:create` |
| `POST /api/route-plan` | 高德路线规划代理（驾车/步行/骑行），带标准化 Redis 缓存 | `mode:academic:access` |
| `POST /api/place-search` | 高德地点关键字查询后端代理 | `mode:academic:access` |
| `POST /api/travel-leg` | 旅游模式分段路线规划后端代理（驾车/公交/步行/骑行等） | `mode:tourism:access` |
| `POST /api/travel-ai` | 旅游 AI 问答 | `mode:tourism:access` |
| `POST /api/spot-analysis` | 景点 AI 分析（游览建议、预算区间） | `mode:tourism:access` |
| `POST /api/trajectory-analysis` | 轨迹分析（高德 POI + AI，失败时规则兜底） | `mode:academic:access` |
| `POST /api/path-completion` | BiGRU 轨迹补全（模型权重在 `backend/src/main/resources/model/agent3-weights.json`） | `mode:academic:access` |

## RBAC、Token 会话与账号管理

实现依据：[docs/RBAC权限与账号管理开发要求.md](docs/RBAC权限与账号管理开发要求.md)。

- 角色只保留 `ADMIN`（管理员）与 `USER`（普通用户），不创建“付费用户”角色。
- 权限标识：
  - `mode:tourism:access`：旅游模式访问
  - `mode:academic:access`：学术模式访问
  - `user:list`、`user:search`、`user:create`、`user:academic-access:update`、`user:status:update`、`user:password:reset`
  - `audit:read`
  - `system:manage`：系统开放状态与缓存运维（本项目扩展权限，仅管理员拥有）
- 普通用户静态角色权限只有 `mode:tourism:access`；学术模式访问由账号独立字段 `academic_access` 与可空的 `academic_access_expires_at` 决定，后端每次请求实时从数据库计算有效权限，管理员开通/关闭后，用户现有 Token 的下一次请求立即生效，无需重新登录。
- 管理员始终拥有两个模式访问权限和全部管理权限；管理员账号不能通过普通账号管理接口停用、修改学术授权或重置密码，也不能停用自己或让系统失去最后一个有效管理员。
- 登录认证使用 HMAC-SHA256 签名的 Token，保存在 `HttpOnly` Cookie `atom_token` 中（`SameSite=Lax`，生产 HTTPS 环境可设 `COOKIE_SECURE=true`）。Token 载荷包含用户 ID、签发时间、过期时间、会话 ID 与 `token_version`，不含密码或密钥。
- 可撤销会话：Redis 保存 `auth:session:<随机会话ID> -> userId` 与 `auth:user-sessions:<userId>` 集合。停用账号、重置密码会在数据库事务中递增 `token_version`，事务提交后再撤销 Redis 中该用户的全部会话；密码重置/停用后旧 Token 立即失效。
- Redis 故障时认证授权采用 fail-closed（Token 校验返回 503，不放行），一般业务缓存仍按 Redis 缓存文档采用 fail-open。
- 登录失败统一返回“账号或密码错误”；停用账号密码正确时返回明确的 `ACCOUNT_DISABLED` 错误码与“账号已停用，请联系管理员”。
- CSRF 防护：登录后设置非 HttpOnly 的 `atom_csrf` Cookie，前端所有写请求自动发送 `X-CSRF-Token` 头，后端 `ApiSecurityFilter` 做双提交 Cookie + Header 校验（登录接口除外）。
- 审计：创建账号、修改学术授权、停用/启用账号、重置密码均写入 `admin_audit_logs`（操作管理员、目标账号、动作、变更前后状态、时间），不记录密码或 Token。
- 前端：模式选择页仅显示有有效权限的模式入口；管理员可进入 `/admin/users` 账号管理页（搜索、筛选、创建普通账号、学术授权/到期时间、停用/启用、重置密码、查看审计）；前端每 60 秒调用 `/api/auth/me`，账号被停用或会话被撤销后清理状态并回到登录页提示原因。
- 系统关闭时，普通用户登录返回 403 `system_closed`，已登录普通用户调用业务 API 返回 503；管理员不受影响。

## 日志与缓存

- 日志：`backend/src/main/resources/logback-spring.xml`，输出到控制台与 `backend/logs/atom-traveler.log`，按天/大小滚动压缩。

### Redis 缓存实现

实现依据：[docs/Redis缓存开发要求.md](docs/Redis缓存开发要求.md)。

- 统一缓存层：`backend/src/main/java/com/atomtraveler/cache/RedisCacheService.java`
- 缓存值统一为 Redis String + UTF-8 JSON，外层结构：

```json
{ "schemaVersion": 1, "cachedAt": "2026-12-20T09:30:00Z", "data": { } }
```

- Key 规范：`cache:<业务类型>:v<版本>:<参数摘要>`，参数先规范化（文本去首尾空白并合并空白、坐标按业务精度规范化、参数键排序），再用 SHA-256 生成摘要；Key 中不保存原始用户输入、密钥、Cookie 或完整轨迹。

| 业务 | Key 形式 | 缓存内容 | TTL（基础 + 随机抖动） | 锁 TTL |
|---|---|---|---|---|
| 高德逆地理编码 | `cache:amap:regeo:v1:<sha256>` | 规范化后的地址、行政区、附近 POI、AOI/商圈字段 | 24 小时 + 0–2 小时 | 25 秒 |
| 高德路线规划 | `cache:amap:route:v1:<mode>:<sha256>` | 前端所需的高德成功响应结构 | 1 小时 + 0–15 分钟 | 25 秒 |
| 景点 AI 分析 | `cache:spot-analysis:v1:<sha256>` | 服务端校验后的完整分析对象（含费用区间与总费用） | 7 天 + 0–24 小时 | 35 秒 |

- 失败不缓存：参数无效直接 4xx；高德失败/空结果、AI 调用失败或输出校验失败都不写入缓存，不做负缓存；空结果不缓存。
- 并发合并：未命中时以 `lock:<缓存Key>` 为目标用 `SET NX PX` 加锁（随机 token），同 Key 请求最多等待 2 秒并按 200–300 毫秒间隔重查缓存；等待超时后允许自行回源；释放锁使用 Lua 比较 token 后删除。
- 保护：单条缓存值超过 256 KB 正常返回但不缓存；所有 Redis 读写/加锁异常采用 fail-open，业务直接回源，不影响成功响应。
- 限流：`/api/route-plan`、`/api/spot-analysis`、`/api/travel-ai`、`/api/trajectory-analysis`、`/api/path-completion` 按接口 + 客户端标识（IP）做 60 秒滑动窗口限流（每窗口 60 次），超限返回 429。
- 可观测性：日志记录业务类型、命中/未命中、回源耗时、锁等待与超时、写入失败、错误类别（不记录密钥、Cookie、完整轨迹或缓存正文）；管理员可通过 `GET /api/admin/cache/stats` 查看各类缓存命中率、回源次数、平均回源耗时和错误计数。
- 运维清理：`POST /api/admin/cache/evict` 使用 Redis `SCAN` 按业务前缀迭代删除，不使用 `KEYS *`；版本或数据结构变化时提升 Key 中的版本号即可让旧缓存由 TTL 自然过期。
- 系统开放状态仍使用 `atom:system:enabled` 缓存，持久化在 MySQL `sys_config` 表；Redis 不可用时自动回退数据库。

## 日志、请求追踪与审计

实现依据：[docs/日志需求与开发规范.md](docs/日志需求与开发规范.md)。

### 运行日志

- 全部业务代码使用 SLF4J API；Logback 通过 `logstash-logback-encoder` 7.4 输出**一行一条 UTF-8 JSON**。
- 公共字段：`timestamp`（UTC ISO 8601）、`level`、`service`、`environment`、`logger_name`、`thread_name`、`message`；业务事件通过结构化参数附加 `module`、`event`、`result`、`duration_ms`、`status_code`、`error_code`、`count` / `success_count` / `failure_count`、`target_user_id` 等字段。
- 每个 HTTP 请求由 `RequestIdFilter` 建立 `request_id`：接受合法 `X-Request-ID`（1–128 位字母数字 `._-`），否则生成 UUID；写入 MDC 并随响应头 `X-Request-ID` 返回，请求结束后清理 MDC。错误响应 JSON 同时包含 `request_id`。
- 日志文件：`backend/logs/atom-traveler.log`；按日期滚动并限制单文件 **20 MB**，最多保留 **7 天**，归档总量上限 **100 MB**，启动时清理超限旧归档；同时输出到标准输出，便于 Render 等平台收集（应用文件日志不作为持久存储）。
- 部署到 Render 时以标准输出 JSON 日志为主，不依赖临时磁盘作为持久日志库；若平台支持自定义日志保留期，建议设置为 7 天，若当前套餐不支持则按平台实际限制为准。
- 覆盖事件：登录成功/失败（失败日志按来源和账号做 30 秒窗口聚合，不刷屏且统计不丢失）、停用账号登录与请求拒绝、Token/会话失效与撤销、退登、管理操作摘要、地点查询、路线规划、旅游分段路线、景点分析、旅游 AI、轨迹分析、轨迹补全批处理（任务类型、总数、成功数、失败数、总耗时）、外部服务调用（高德/SiliconFlow：结果、状态码/错误类别、耗时）、Redis 缓存命中/未命中/回源/锁等待/写入失败、依赖健康状态与应用启停。
- 不记录密码、密码哈希、Token、Cookie、Authorization、API Key、完整 GPS 轨迹/坐标序列、提示词或 AI 响应正文；日志仅服务端可读，不提供网页查看运行日志的接口。
- 客户端浏览器内完成的 CSV 文件解析/导出目前属于浏览器本地操作，不进入服务端运行日志；服务端批量接口（如轨迹补全）记录批量统计。若需要客户端文件操作日志，可在后续增加受保护的客户端事件上报接口。

### 管理员审计

- 审计表 `admin_audit_logs` 独立保存在 MySQL，不随运行日志轮转删除。
- 字段：审计 ID、操作管理员 ID、目标账号 ID、动作、结果（`SUCCESS` / `FAILURE`）、安全错误类别、请求关联 ID、变更前状态摘要、变更后状态摘要、操作时间。
- 创建账号、修改学术授权、停用/启用、重置密码成功时在同一数据库事务中写入审计；失败操作由 `AdminAuditFailureRecorder` 在独立事务中记录结果与安全错误类别（不记录请求体或密码）。
- `GET /api/admin/audit-logs` 支持 `targetUserId` / `targetUsername`、`operatorUserId` / `operatorUsername`、`action`、`from` / `to` 时间范围筛选并分页；前端管理员页面“操作审计”标签提供对应筛选与结果展示。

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
