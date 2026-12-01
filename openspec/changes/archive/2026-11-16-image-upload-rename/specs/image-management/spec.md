# Spec Delta

## ADDED Requirements

### Requirement: 上传图片
系统 SHALL 提供 `POST /api/images`（`multipart/form-data`）：`file` 必填且非空、不超过 5 MiB、按文件头魔数识别为 PNG/JPEG/WebP；`name` 选填，留空时 SHALL 采用上传文件的原始文件名；两者均按图片名称与类型校验规则执行。成功 SHALL 返回 201 与 `ImageResponse`，其中 `id` 由服务端生成、`size` 为实际字节数、`type` 为魔数识别结果、`uploadTime` 为服务端当前 UTC 时间，图片 SHALL 归属当前登录用户且原始字节被持久存储。

#### Scenario: 上传成功
- **WHEN** 已登录用户提交一个 3 MiB 的合法 JPEG 文件并指定名称"峡湾之上"
- **THEN** 返回 201，响应恰含 `id`/`name`/`size`/`type`/`uploadTime`，`type` 为 `image/jpeg`、`size` 等于文件字节数，该图片仅在当前用户的图库数据中可见，且原始字节可按同一 `id` 读回

#### Scenario: 留空名称取原文件名
- **WHEN** 已登录用户提交合法 PNG 文件但未填写 `name`，文件原始名为 `IMG_0236.png`
- **THEN** 返回 201，`name` 为 `IMG_0236.png`

#### Scenario: 空文件被拒
- **WHEN** 提交的 `file` 为空（0 字节）
- **THEN** 返回 400 `VALIDATION_ERROR`，不落库、不落盘

#### Scenario: 超过 5 MiB 被拒
- **WHEN** 提交一个 6 MiB 的合法 PNG 文件
- **THEN** 返回 413 `FILE_TOO_LARGE`，不落库、不落盘

#### Scenario: 伪装扩展名被拒
- **WHEN** 提交扩展名为 `.png` 但文件头不是受支持魔数的文件
- **THEN** 返回 415 `UNSUPPORTED_MEDIA_TYPE`，不落库、不落盘

#### Scenario: 非法名称被拒
- **WHEN** 提交的 `name` 含 `/` 或去除首尾空白后超过 80 字符
- **THEN** 返回 400 `VALIDATION_ERROR`，不落库、不落盘

#### Scenario: 未登录上传
- **WHEN** 请求未携带有效 Bearer Token
- **THEN** 返回 401，不产生任何图片数据

### Requirement: 修改图片名称
系统 SHALL 提供 `PATCH /api/images/{id}`：Body 含必填 `name`，服务端按图片名称校验规则做最终校验；目标图片不存在或不属于当前登录用户时 SHALL 返回 404 `IMAGE_NOT_FOUND`；成功 SHALL 返回 200 与更新后的 `ImageResponse`，且除 `name` 外的字段（`size`、`type`、`uploadTime`）MUST NOT 改变。

#### Scenario: 更名成功
- **WHEN** 已登录用户将自己某张图片的 `name` 改为合法新名称
- **THEN** 返回 200，响应 `name` 为新名称，`id`/`size`/`type`/`uploadTime` 与更名前一致

#### Scenario: 非法名称被拒
- **WHEN** 提交的 `name` 为空白、超过 80 字符或含控制字符
- **THEN** 返回 400 `VALIDATION_ERROR`，图片名称保持原值

#### Scenario: 更名他人图片
- **WHEN** 以属于其他用户的图片 `id` 提交合法名称
- **THEN** 返回 404 `IMAGE_NOT_FOUND`，不暴露该图片是否存在

#### Scenario: 更名不存在的图片
- **WHEN** 以不存在的图片 `id` 提交合法名称
- **THEN** 返回 404 `IMAGE_NOT_FOUND`

#### Scenario: 未登录更名
- **WHEN** 请求未携带有效 Bearer Token
- **THEN** 返回 401，图片名称不变
