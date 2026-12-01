# Spec Delta

## Purpose

定义图片小站个人图片管理的共享契约：图片元数据模型与用户隔离查询、原图文件的持久存储、名称与类型校验规则、大小限制、统一错误码与响应数据形状，为上传、列表、详情、更名、预览、下载等接口提供一致的行为基线。

## ADDED Requirements

### Requirement: 图片元数据与用户隔离查询
系统 SHALL 为每张图片维护元数据：`id`（全局递增）、`name`、`size`（字节数）、`type`（MIME）、`uploadTime`（UTC ISO 8601）与归属用户；对图片数据的查询 MUST 以当前登录用户为边界，按 `uploadTime` 倒序、同一时刻按 `id` 倒序分页返回，`page` 从 1 开始、`size` 为 1–50 的整数。

#### Scenario: 分页查询当前用户图片
- **WHEN** 以 `page=1、size=6` 查询某用户的图片集合
- **THEN** 返回该用户的图片（不含他人数据），按上传时间倒序排列，并给出总数与总页数

#### Scenario: 同一上传时刻按 id 倒序
- **WHEN** 两张图片的 `uploadTime` 相同
- **THEN** `id` 较大的排在前面

#### Scenario: 按 id 访问他人图片
- **WHEN** 以图片 id 查询一张属于其他用户的图片
- **THEN** 查询结果为"未找到"，且不区分"图片不存在"与"图片存在但属于他人"

### Requirement: 原图文件持久存储
系统 SHALL 提供原图字节的持久存储：按图片标识保存字节内容，之后可按同一标识读取回完全一致的字节；不同用户的文件 MUST 相互隔离存放，存储内容 MUST NOT 因 Web 服务重启而丢失。

#### Scenario: 保存后读回一致
- **WHEN** 保存一段图片字节后按该图片标识读取
- **THEN** 读回的字节与保存内容逐字节相同

#### Scenario: 读取不存在的文件
- **WHEN** 按没有对应已保存字节的图片标识读取
- **THEN** 读取失败并交由上层按"图片不存在"处理，不返回空内容或他图内容

### Requirement: 图片名称校验
系统 SHALL 将图片名称校验为：去除首尾空白后长度 1–80 个字符，且不含 `/`、`\` 与控制字符（`\x00-\x1f`、`\x7f`）；校验失败 SHALL 返回 400 与错误码 `VALIDATION_ERROR`，`message` 为可直接展示的中文文案。

#### Scenario: 合法名称通过
- **WHEN** 提交去除首尾空白后为 1–80 字符且不含禁用字符的名称
- **THEN** 校验通过，校验结果采用去除首尾空白后的名称

#### Scenario: 含斜杠的名称被拒
- **WHEN** 提交的名称包含 `/` 或 `\`
- **THEN** 返回 400 `VALIDATION_ERROR`，不修改任何数据

#### Scenario: 超长或空白名称被拒
- **WHEN** 名称去除首尾空白后为空或超过 80 个字符
- **THEN** 返回 400 `VALIDATION_ERROR`

### Requirement: 图片类型按魔数识别
系统 SHALL 依据文件头魔数识别图片类型，仅支持 PNG（`89 50 4E 47`）、JPEG（`FF D8 FF`）、WebP（`RIFF....WEBP`），MUST NOT 信任客户端提交的扩展名或声明的媒体类型；无法识别 SHALL 返回 415 与错误码 `UNSUPPORTED_MEDIA_TYPE`。

#### Scenario: 三种合法格式识别成功
- **WHEN** 分别提交文件头为 PNG、JPEG、WebP 魔数的字节
- **THEN** 识别结果依次为 `image/png`、`image/jpeg`、`image/webp`

#### Scenario: 伪装扩展名不被信任
- **WHEN** 提交一个扩展名为 `.png` 但文件头不是任何受支持魔数的文件
- **THEN** 返回 415 `UNSUPPORTED_MEDIA_TYPE`

### Requirement: 图片文件大小限制
系统 SHALL 限制单个图片文件不超过 5 MiB 且非空：超限 SHALL 返回 413 与错误码 `FILE_TOO_LARGE`（含请求体在到达业务逻辑前被框架拒绝的情形），空文件 SHALL 返回 400 `VALIDATION_ERROR`。

#### Scenario: 超过 5 MiB 被拒
- **WHEN** 提交一个 6 MiB 的图片文件
- **THEN** 返回 413 `FILE_TOO_LARGE`，不落库、不落盘

#### Scenario: 框架层超限同样返回 413
- **WHEN** 请求体大小超过框架配置的单文件上限而未进入业务逻辑
- **THEN** 响应仍为 413 与 `{"code":"FILE_TOO_LARGE","message":"..."}`，而非默认错误页或 500

#### Scenario: 空文件被拒
- **WHEN** 提交 0 字节的文件
- **THEN** 返回 400 `VALIDATION_ERROR`

### Requirement: 图片响应数据形状
系统 SHALL 以固定 JSON 形状返回图片对象：`id`（整数）、`name`、`size`（字节数）、`type`（MIME）、`uploadTime`（UTC ISO 8601）；响应 MUST NOT 包含归属用户字段或文件存储路径等内部信息。

#### Scenario: 返回字段完整且无内部信息
- **WHEN** 任何接口返回一个图片对象
- **THEN** 对象恰含 `id`、`name`、`size`、`type`、`uploadTime` 五个字段，`uploadTime` 形如 `2026-10-23T10:00:17.000Z`，不含 `userId` 或存储路径

### Requirement: 图片错误码统一映射
系统 SHALL 将图片相关失败统一表达为 HTTP 状态码加 `{"code","message"}` 结构：图片不存在或不属于当前用户 SHALL 返回 404 `IMAGE_NOT_FOUND`；错误文案 MUST 与校验规则一致并可直接展示给用户。

#### Scenario: 不存在的图片 id
- **WHEN** 以不存在或不属于当前用户的图片 id 请求单图操作
- **THEN** 返回 404 与 `{"code":"IMAGE_NOT_FOUND","message":"..."}`

#### Scenario: 错误响应结构一致
- **WHEN** 任一图片相关失败被返回
- **THEN** 响应体为仅含 `code` 与 `message` 两个字符串字段的 JSON，且 `Content-Type` 为 `application/json`
