# Design

## Context

- 后端 `image-station-backend/` 现有状态：Spring Boot parent 4.1.2、`java.version=17`（以 pom.xml 为准；config.yaml 提到的 Java 21 与实际工程不一致，本变更遵循现有工程），依赖仅有 webmvc、springdoc、lombok、mysql-connector-j，尚无 Security、JPA。
- 数据库 `image_station` 已连通（见 `DatabaseConnectivityTest`，MySQL 8.0.12），连接参数在 `.env`（`DB_HOST/DB_PORT/DB_USER/DB_PASSWORD/DB_NAME`）。
- 接口契约以 [api.md](file:///e:/辅助应用开发/第十讲%20AI辅助全栈开发（二）/lab10/api.md) 3.1 节为准：4 个 `/api/auth/*` 接口、错误码表（5.2 节）、`User` 结构（4.1 节）。
- 动机见 proposal.md - Why；行为要求见 specs/user-auth/spec.md。

## Goals / Non-Goals

**Goals:**
- 认证模块分层清晰：controller → service → repository，安全过滤器与业务解耦。
- 令牌自包含（无状态），后续图片模块可直接复用"从令牌解析当前用户"的机制。
- 新增 `users` 表不影响库中已有数据。

**Non-Goals:**
- 不做刷新令牌、记住我、账号锁定/验证码、邮箱验证、角色与权限体系（仅"已登录用户"单一身份）。
- 不实现图片模块接口（仅保证 `/api/**` 默认受保护，为后续模块留好安全边界）。
- 不改前端原型。

## Decisions

### 1. 依赖选型
- `spring-boot-starter-security`、`spring-boot-starter-data-jpa`：与 Boot 4.1.2 版本对齐，由 parent 管理。
- JWT 使用 **jjwt 0.13.x**（`jjwt-api`/`jjwt-impl`/`jjwt-jackson`，runtime/impl 作用域按官方约定）。备选：自研 HMAC 签名（易错）、OAuth2 resource server（本阶段过重）。
- `.env` 加载使用 Boot 原生能力：`application.properties` 中 `spring.config.import=optional:file:.env[.properties]`，再用 `${DB_HOST:127.0.0.1}` 等占位符映射数据源。备选：spring-dotenv 第三方库（多一个依赖，无必要）。

### 2. 数据模型（users 表）
| 列 | 类型 | 约束 |
| --- | --- | --- |
| `id` | BIGINT | PK，自增 |
| `username` | VARCHAR(32) | NOT NULL，UNIQUE |
| `email` | VARCHAR(254) | NULL，UNIQUE |
| `password_hash` | VARCHAR(100) | NOT NULL（BCrypt 输出 60 字符，留余量） |
| `created_at` | DATETIME(3) | NOT NULL |

- **关键决策：用户名注册时 `email` 存 NULL 而非空字符串**。MySQL 唯一索引允许多个 NULL，若存空字符串则第二个用户名注册的用户会撞唯一约束。API 响应层将 NULL 映射为 `""`，与 api.md 的 `User` 结构保持一致。
- `username`、`email` 入库前统一转小写（MySQL 默认排序规则本身大小写不敏感，双保险）。
- DDL 策略：`spring.jpa.hibernate.ddl-auto=update`——只增表不改已有数据；生产迁移留待后续用 Flyway（本变更不引入）。

### 3. 密码与凭据
- `BCryptPasswordEncoder`（Security 自带），强度默认 10。备选：Argon2（需额外依赖，教学项目不必要）。

### 4. JWT 设计
- HS256 对称签名；claims：`sub` = 用户 id、`username`、签发/过期时间。
- 配置项：`app.jwt.secret`（来自环境变量/`.env` 的 `JWT_SECRET`，无默认值、缺失即启动失败）、`app.jwt.expiration`（默认 `PT24H`）。密钥仅用于签名，绝不入库。
- 备选：RS256（多服务场景才需要）；Redis 黑名单实现服务端吊销（引入外部状态，超出本阶段目标，见风险 R2）。

### 5. Spring Security 配置
- 无状态：`SessionCreationPolicy.STATELESS`；注册 `JwtAuthFilter`（OncePerRequestFilter）于 `UsernamePasswordAuthenticationFilter` 之前，解析 Bearer 令牌并填充 `SecurityContext`。
- 规则：`POST /api/auth/register`、`POST /api/auth/login` permitAll；其余 `/api/**` 需认证；现有 `/hello` 保持 permitAll（开发探针，不在 `/api` 契约内）。
- 401 处理：自定义 `AuthenticationEntryPoint` 输出 `{"code":"UNAUTHORIZED","message":"..."}` JSON（HTTP 401），替代默认的登录页跳转；同理 403 输出 JSON。
- 登录不使用 `UserDetailsService` 走 Security 认证链，而是 AuthService 直接用 repository 查用户 + `PasswordEncoder.matches` 校验——因为需要"用户名或邮箱"双路匹配，且响应要携带 `User` 对象，自定义流程更直白。

### 6. 接口与错误映射
- 控制器：`AuthController`（register/login/logout/profile），路径与响应结构严格对齐 api.md 3.1。
- 统一异常处理 `@RestControllerAdvice`：
  - Bean Validation 失败 / 参数非法 → 400 `VALIDATION_ERROR`（中文文案与 api.md 5.1 校验规则一致）；
  - 重复邮箱 → 409 `EMAIL_EXISTS`；重复用户名 → 409 `USERNAME_EXISTS`；
  - 登录失败 → 401 `INVALID_CREDENTIALS`（不区分用户不存在/密码错误）。
- 唯一性冲突的并发兜底：先查后插 + 捕获 `DataIntegrityViolationException` 再映射为对应 409（唯一索引是最终防线）。
- `logout`：校验通过即返回 204，不做服务端状态变更（见 R2）。

### 7. 用户名派生算法（邮箱注册）
1. 取 `@` 前缀；2. 仅保留 `[a-zA-Z0-9._-]`；3. 截断 24 字符；4. 结果为空则回退 `user`；5. 与已有用户名冲突时依次追加 `2`、`3`…（上限 32 字符约束内递增序号）。派生逻辑收敛在 `UsernameGenerator` 一个纯函数类中，便于单测。

## Risks / Trade-offs

- **R1 空 email 唯一性**：若实现误用空字符串代替 NULL，第二个用户名注册用户将注册失败 → 实体层强制 `email = null` 入库，并为该场景写测试（两个用户名注册的用户共存）。
- **R2 无状态 JWT 无法服务端即时吊销**：logout 后令牌在过期前仍有效 → 本阶段接受（短有效期 24h + 客户端丢弃）；后续如需吊销再引入黑名单，接口契约不变。
- **R3 `.env` 中含明文口令**：仅本地开发使用；`.gitignore` 已排除 `.env`（实施时核对），生产用环境变量注入。
- **R4 Boot 4.x 与 springdoc/jjwt 兼容性**：springdoc 3.2.0 已在工程中；jjwt 0.13 不依赖 Boot 版本，风险低。实施任务中包含一次全量 `mvnw test` 冒烟验证。
- **R5 ddl-auto=update 的长期漂移**：教学阶段可接受；正式迁移工具（Flyway）列为后续变更。

## Migration Plan

1. 新增依赖与配置后先运行现有 `DatabaseConnectivityTest` 确认数据源接线不变。
2. 应用启动时 Hibernate `update` 自动创建 `users` 表——不修改、不删除任何既有表与数据。
3. 回滚：移除本变更代码即可；`users` 表可保留（无外键引用，不影响旧行为）或手动 `DROP TABLE users`。

## Open Questions

- JWT 有效期最终值（暂定 24h，可配置，不影响契约与任务拆分）。
