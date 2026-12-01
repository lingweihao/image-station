# Tasks

## 1. 依赖与配置基座

- [x] 1.1 在 `image-station-backend/pom.xml` 添加 spring-boot-starter-security、spring-boot-starter-data-jpa、jjwt（api/impl/jackson，0.13.x），运行 `.\mvnw.cmd -q compile` 验证依赖解析与编译通过
- [x] 1.2 在 `application.properties` 配置 `spring.config.import=optional:file:.env[.properties]`、数据源（`${DB_HOST:127.0.0.1}` 等映射 `.env` 键）、JPA（`ddl-auto=update`、MySQL dialect），并新增 `app.jwt.secret=${JWT_SECRET}`、`app.jwt.expiration=PT24H`；在 `.env` 追加 `JWT_SECRET` 开发用随机密钥并核对 `.gitignore` 已排除 `.env`
- [x] 1.3 运行 `.\mvnw.cmd -Dtest=DatabaseConnectivityTest test` 验证改造后数据源接线仍连通 MySQL

## 2. 用户持久化

- [x] 2.1 创建 `User` 实体（表 `users`：`username` UNIQUE NOT NULL、`email` UNIQUE NULLABLE、`password_hash` NOT NULL、`created_at` NOT NULL）与 `UserRepository`（`existsByUsername`、`existsByEmail`、`findByUsername`、`findByEmail`，均按小写查询），启动应用验证 Hibernate 在 `image_station` 库自动建表且未改动既有表
- [x] 2.2 实现 `UsernameGenerator` 纯函数（邮箱前缀过滤 `[a-zA-Z0-9._-]`、截断 24、空回退 `user`、冲突追加 2/3…），编写单元测试覆盖重名追加、非法字符过滤、超长截断、空前缀回退场景并运行通过
- [x] 2.3 编写持久化核对测试（依赖本地 MySQL）：两个用户名注册的用户共存（email 均为 NULL 不冲突）、同邮箱重复入库被唯一约束拒绝，运行通过

## 3. 注册与登录服务

- [x] 3.1 实现 `AuthService.register`：identifier 小写化、含 `@` 按邮箱否则按用户名分支、Bean Validation（用户名 2–32 无空白、邮箱 ≤254、密码 6–64）、唯一性检查、BCrypt 加密入库、email 注册走用户名派生；编写单元测试覆盖成功、非法参数、EMAIL_EXISTS、USERNAME_EXISTS 与并发唯一约束兜底（捕获 `DataIntegrityViolationException`）场景并运行通过
- [x] 3.2 实现 `AuthService.login`：按用户名或邮箱（小写）查用户、`PasswordEncoder.matches` 校验、失败统一抛 `INVALID_CREDENTIALS`（不区分原因）；编写单元测试覆盖邮箱登录、用户名登录、用户不存在、密码错误四种路径并运行通过
- [x] 3.3 实现 `JwtService`（HS256 签发/解析，claims 含 sub/username/时间戳，过期与坏签名抛异常）与 `JwtAuthFilter`（解析 `Authorization: Bearer`，填充 SecurityContext，非法令牌不抛 500）；编写 JwtService 单元测试覆盖往返一致、篡改签名、过期令牌并运行通过

## 4. 安全链与接口

- [x] 4.1 编写 `SecurityConfig`：STATELESS、CSRF 关闭、register/login/`/hello` permitAll、其余 `/api/**` 需认证、挂载 `JwtAuthFilter`、401/403 输出 `{"code":"UNAUTHORIZED",...}` JSON；启动应用用 `curl`/Invoke-WebRequest 验证无令牌访问 `/api/auth/profile` 返回 401 JSON 而非登录页
- [x] 4.2 实现 `AuthController` 四个接口（register 201、login 200 返回 `{user, token}`、logout 204、profile 200），响应 `User` 结构对齐 api.md 4.1（email NULL 映射为 `""`，不含密码字段）
- [x] 4.3 实现 `@RestControllerAdvice` 全局异常映射：400 `VALIDATION_ERROR`、401 `INVALID_CREDENTIALS`/`UNAUTHORIZED`、409 `EMAIL_EXISTS`/`USERNAME_EXISTS`，message 为 api.md 风格中文文案；编写 MockMvc 控制器测试覆盖各错误码状态与响应体并运行通过

## 5. 集成验证

- [x] 5.1 编写端到端认证流集成测试（MockMvc + 本地 MySQL）：注册→登录取 token→带 token 访问 profile 返回本人→无 token/坏 token 访问 profile 返回 401→logout 返回 204，运行通过
- [x] 5.2 运行 `.\mvnw.cmd test` 全量测试通过，并核对 api.md 3.1 的 4 个接口路径、状态码、错误码与实现一致；如有出入，在变更目录记录差异说明

## 差异说明（任务 5.2 核对结果）

- api.md 3.1 的 4 个接口路径、方法、状态码（201/200/204/200）与错误码（VALIDATION_ERROR、UNAUTHORIZED、INVALID_CREDENTIALS、EMAIL_EXISTS、USERNAME_EXISTS）均与实现一致。
- 实现额外包含两个 api.md 未定义的防御性错误体：403 `FORBIDDEN`（已认证但无权，正常流程不会触发）与 500 `INTERNAL_ERROR`（兜底），不影响契约场景。
- springdoc 的 `/swagger-ui/**`、`/v3/api-docs/**` 已在开发阶段放行（无令牌可直接访问文档页）；api.md 未涉及该组接口。

## Workflow follow-up

- Archive the change after the project's review requirements are satisfied.
- Verify the archived result.
