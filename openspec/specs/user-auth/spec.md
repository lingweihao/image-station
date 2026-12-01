# user-auth Specification

## Purpose

定义图片小站的用户认证与会话能力：注册、登录、令牌签发与校验、当前用户识别与退出登录，为所有需要登录的业务接口提供统一的身份边界。

## Requirements

### Requirement: 用户注册
系统 SHALL 提供 `POST /api/auth/register`，接收 `identifier`（用户名或邮箱）与 `password`，校验通过后创建用户并返回 201 与 `User` 对象（`id`、`username`、`email`、`createdAt`）。`identifier` 不区分大小写，服务端统一转小写后处理；含 `@` 按邮箱校验，否则按用户名校验。

#### Scenario: 用户名注册成功
- **WHEN** 客户端提交合法用户名（2–32 字符、不含空白）与合法密码（6–64 字符）
- **THEN** 返回 201，`User` 中 `username` 为提交的用户名（小写），`email` 为空字符串

#### Scenario: 邮箱注册成功
- **WHEN** 客户端提交合法邮箱（格式合法且长度 ≤ 254）与合法密码
- **THEN** 返回 201，`User` 中 `email` 为提交的邮箱（小写），`username` 由邮箱前缀派生

#### Scenario: 参数不合法
- **WHEN** 提交的 `identifier` 或 `password` 不满足校验规则（如密码少于 6 字符、用户名含空白）
- **THEN** 返回 400 与错误码 `VALIDATION_ERROR`，`message` 为可直接展示的中文文案，且不创建用户

### Requirement: 邮箱前缀派生用户名
以邮箱注册时，系统 SHALL 取邮箱 `@` 前部分，仅保留字母、数字、下划线、点、连字符并截断至 24 字符作为初始用户名；若与已有用户名重复，SHALL 依次追加 `2`、`3`… 直到不重复。

#### Scenario: 前缀未占用
- **WHEN** 用 `alice@example.com` 注册且用户名 `alice` 未被占用
- **THEN** 新用户的 `username` 为 `alice`

#### Scenario: 前缀重名自动追加序号
- **WHEN** 用户名 `alice` 已存在，新用户用 `alice@example.com` 注册
- **THEN** 新用户的 `username` 为 `alice2`；若 `alice2` 也被占用则为 `alice3`，依此类推

### Requirement: 注册唯一性冲突
当 `identifier` 对应的邮箱或用户名已存在时，系统 SHALL 拒绝注册：重复邮箱返回 409 `EMAIL_EXISTS`，重复用户名返回 409 `USERNAME_EXISTS`。

#### Scenario: 重复邮箱
- **WHEN** 用已注册的邮箱再次注册
- **THEN** 返回 409 与错误码 `EMAIL_EXISTS`

#### Scenario: 重复用户名
- **WHEN** 用已注册的用户名再次注册
- **THEN** 返回 409 与错误码 `USERNAME_EXISTS`

### Requirement: 用户登录
系统 SHALL 提供 `POST /api/auth/login`，接收 `identifier`（用户名或邮箱，不区分大小写）与 `password`，验证成功后签发访问令牌并返回 200 与 `{"user": User, "token": "..."}`。

#### Scenario: 邮箱登录成功
- **WHEN** 客户端用已注册邮箱（任意大小写）与正确密码登录
- **THEN** 返回 200，响应包含该用户的 `User` 对象与非空 `token`

#### Scenario: 用户名登录成功
- **WHEN** 客户端用已注册用户名与正确密码登录
- **THEN** 返回 200，响应包含 `User` 对象与 `token`

#### Scenario: 凭据错误
- **WHEN** `identifier` 不存在或密码错误
- **THEN** 返回 401 与错误码 `INVALID_CREDENTIALS`，不签发令牌，且不区分"用户不存在"与"密码错误"

### Requirement: 密码加密存储
系统 MUST NOT 以明文存储或返回用户密码；持久化的密码凭据 MUST 使用不可逆的强哈希算法（BCrypt）保存，任何接口响应 MUST NOT 包含密码字段。

#### Scenario: 注册后数据库中的凭据
- **WHEN** 用户注册成功
- **THEN** 数据库中保存的是密码的哈希值而非原文，且注册响应中不含密码

### Requirement: 受保护接口需要有效令牌
除 `POST /api/auth/register` 与 `POST /api/auth/login` 外，`/api` 下的接口 SHALL 要求请求携带有效的 `Authorization: Bearer <token>`；系统 SHALL 从令牌解析出当前用户身份。

#### Scenario: 携带有效令牌访问
- **WHEN** 已登录用户携带有效令牌请求受保护接口
- **THEN** 请求通过认证，服务端以令牌对应的用户身份处理

#### Scenario: 缺失令牌
- **WHEN** 请求受保护接口时未携带 `Authorization` 头
- **THEN** 返回 401 与错误码 `UNAUTHORIZED`

#### Scenario: 令牌无效或过期
- **WHEN** 请求携带签名非法、格式错误或已过期的令牌
- **THEN** 返回 401 与错误码 `UNAUTHORIZED`

### Requirement: 获取当前登录用户
系统 SHALL 提供 `GET /api/auth/profile`，从令牌解析身份并返回 200 与当前用户的 `User` 对象；未登录或令牌失效时返回 401。

#### Scenario: 已登录获取自身信息
- **WHEN** 用户携带有效令牌请求 profile
- **THEN** 返回 200 与该用户的 `id`、`username`、`email`、`createdAt`

#### Scenario: 令牌失效获取资料
- **WHEN** 未携带令牌或令牌已过期时请求 profile
- **THEN** 返回 401 与错误码 `UNAUTHORIZED`

### Requirement: 退出登录
系统 SHALL 提供 `POST /api/auth/logout`，要求携带 Bearer 令牌，成功时返回 204 且无响应体。令牌为无状态自校验，退出后由客户端丢弃令牌；服务端 MUST NOT 因该调用改变其他会话。

#### Scenario: 已登录退出
- **WHEN** 已登录用户携带有效令牌请求 logout
- **THEN** 返回 204，无响应体

#### Scenario: 未登录退出
- **WHEN** 未携带有效令牌请求 logout
- **THEN** 返回 401 与错误码 `UNAUTHORIZED`