# Proposal

## Why

图片小站后端目前只有一个 `HelloController`，没有任何用户与认证能力，而 api.md 已约定"注册、登录之外的所有接口都需要登录"。图库、上传等后续模块全部依赖"当前登录用户"这一身份前提，因此需要先落地用户认证，作为整个后端访问控制的基座。

## What Changes

- 新增用户注册能力：按 api.md 契约提交 `identifier`（用户名或邮箱）与 `password`，服务端校验合法性与唯一性，密码使用 BCrypt 加密后持久化到 MySQL。
- 新增用户登录能力：支持用户名或邮箱 + 密码登录，验证成功后签发 JWT。
- 新增 JWT 身份认证能力：接入 Spring Security，`Authorization: Bearer <token>` 校验受保护接口；未登录/Token 失效统一返回 401 `UNAUTHORIZED`。
- 新增获取当前登录用户信息接口（`GET /api/auth/profile`）与退出登录接口（`POST /api/auth/logout`，无状态 JWT 下为客户端丢弃令牌的服务端确认）。
- 引入依赖：Spring Security、JPA、JWT 库（jjwt）；新增 `users` 表。
- 数据库配置改为从 `.env` / 环境变量读取（沿用现有 `DB_HOST` 等键名）。

> 假设记录：需求描述中"用户名、邮箱和密码注册"采用 api.md 的双字段契约（`identifier` + `password`）实现——邮箱注册时自动生成用户名，用户名注册时 `email` 为空字符串，以保持与前端原型和既有接口文档兼容。若确认改为三字段注册，需另行修订 api.md 与本变更。

## Capabilities

### New Capabilities

- `user-auth`: 用户注册、登录、JWT 令牌签发与校验、当前用户识别、退出登录等认证与会话行为。

### Modified Capabilities

（无——项目尚无既有 spec。）

## Impact

- **代码**：`image-station-backend/` 新增 entity/repository/service/controller/security 包；`HelloController` 不受影响，但将被纳入访问控制策略（公开或受保护在 design 中决定）。
- **依赖**：`pom.xml` 新增 spring-boot-starter-security、spring-boot-starter-data-jpa、jjwt（api/impl/jackson）。
- **数据库**：MySQL `image_station` 库新增 `users` 表；JPA DDL 策略需保证不破坏已有数据。
- **接口**：新增 api.md 3.1 节定义的 4 个 `/api/auth/*` 接口；错误响应遵循 api.md 5.2 错误码表。
- **配置**：`application.properties` 新增数据源、JPA、JWT 密钥与有效期配置；密钥不得硬编码。
