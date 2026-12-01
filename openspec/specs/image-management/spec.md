# image-management Specification

## Purpose

定义图片小站个人图片管理的共享契约：图片元数据模型与用户隔离查询、原图文件的持久存储、名称与类型校验规则、大小限制、统一错误码与响应数据形状，为上传、列表、详情、更名、预览、下载等接口提供一致的行为基线。

## Requirements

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

### Requirement: 分页获取图片列表
系统 SHALL 提供 `GET /api/images`：仅返回当前登录用户的图片，按 `uploadTime` 倒序、同一时刻按 `id` 倒序；query 参数 `page` 为 ≥1 的整数（缺省 1）、`size` 为 1–50 的整数（缺省 12），越界或非整数 SHALL 返回 400 `VALIDATION_ERROR`；成功 SHALL 返回 200 与分页信封 `content`（`ImageResponse` 数组）、`totalElements`、`totalPages`、`currentPage`、`size`，其中 `currentPage` 等于请求页码、`totalPages` 按 `size` 向上取整；页码超出总页数时 `content` SHALL 为空数组且其余字段仍正确。未登录 SHALL 返回 401。

#### Scenario: 首页默认分页
- **WHEN** 拥有 20 张图片的用户请求 `GET /api/images`（不带参数）
- **THEN** 返回 200，`content` 含前 12 张（最新上传在前），`totalElements` 为 20、`totalPages` 为 2、`currentPage` 为 1、`size` 为 12

#### Scenario: 排序规则
- **WHEN** 用户图片中存在上传时间相同的多张
- **THEN** 相同 `uploadTime` 的图片按 `id` 倒序相邻排列，整体按 `uploadTime` 倒序

#### Scenario: 展览模式小页取数
- **WHEN** 请求 `page=2&size=6`
- **THEN** 返回第 7–12 新的图片，`currentPage` 为 2、`size` 为 6

#### Scenario: 参数越界
- **WHEN** 请求 `page=0` 或 `size=51` 或 `size=abc`
- **THEN** 返回 400 `VALIDATION_ERROR`，`message` 可直接展示

#### Scenario: 页码超出总页数
- **WHEN** 用户共 5 张图片而请求 `page=9&size=12`
- **THEN** 返回 200，`content` 为空数组，`totalElements` 为 5、`totalPages` 为 1

#### Scenario: 用户隔离
- **WHEN** 用户 A 请求列表，而用户 B 拥有更多图片
- **THEN** A 的响应只含 A 自己的图片与计数，不含任何他人数据

#### Scenario: 空图库
- **WHEN** 新注册用户请求列表
- **THEN** 返回 200，`content` 为空数组、`totalElements` 为 0、`totalPages` 为 0

### Requirement: 获取图片详情
系统 SHALL 提供 `GET /api/images/{id}`：目标图片存在且属于当前登录用户时返回 200 与 `ImageResponse`；不存在或属于他人时 SHALL 返回 404 `IMAGE_NOT_FOUND`，不通过状态码差异暴露资源存在性。未登录 SHALL 返回 401。

#### Scenario: 详情成功
- **WHEN** 用户以自己某张图片的 `id` 请求详情
- **THEN** 返回 200，响应恰含 `id`/`name`/`size`/`type`/`uploadTime` 五字段且与库中一致

#### Scenario: 他人图片详情
- **WHEN** 以属于其他用户的图片 `id` 请求
- **THEN** 返回 404 `IMAGE_NOT_FOUND`

#### Scenario: 不存在的图片
- **WHEN** 以不存在的 `id` 请求
- **THEN** 返回 404 `IMAGE_NOT_FOUND`

### Requirement: 获取图片内容（预览）
系统 SHALL 提供 `GET /api/images/{id}/content`：仅当前登录用户的图片可访问；`width` 选填且仅接受 `160`/`480`/`960`，命中时 SHALL 即时按比例缩放原图并以 JPEG 编码返回（`Content-Type: image/jpeg`），缺省、非白名单值或原图宽度不大于请求宽度时 SHALL 原样返回存储的原始字节（`Content-Type` 为图片 MIME）；变体 MUST NOT 落盘缓存。响应 SHALL 带 `Cache-Control: private` 与 `ETag`，`If-None-Match` 命中时 SHALL 返回 304 且无响应体。图片不存在、不属于当前用户或存储文件缺失 SHALL 返回 404 `IMAGE_NOT_FOUND`；未登录 SHALL 返回 401。

#### Scenario: 原图预览
- **WHEN** 已登录用户请求自己 JPEG 图片的内容且不带 `width`
- **THEN** 返回 200，`Content-Type` 为 `image/jpeg`，字节与存储原图完全一致

#### Scenario: 指定宽度即时缩放
- **WHEN** 请求 960 宽原图的 `?width=160`
- **THEN** 返回 200，`Content-Type` 为 `image/jpeg`，解码后宽度为 160 且宽高比与原图一致，存储目录中无新增文件

#### Scenario: 非法宽度回落原图
- **WHEN** 请求 `?width=abc` 或 `?width=320`
- **THEN** 返回 200 原图字节，不报 400

#### Scenario: 小图不放大
- **WHEN** 对宽度 160 的原图请求 `?width=480`
- **THEN** 返回 200 原图字节（不放大）

#### Scenario: WebP 原图缩放
- **WHEN** 对 WebP 原图请求 `?width=480`
- **THEN** 返回 200，`Content-Type` 为 `image/jpeg`，内容为解码后缩放再编码的合法 JPEG

#### Scenario: 协商缓存
- **WHEN** 携带上次响应的 `ETag` 作为 `If-None-Match` 再次请求
- **THEN** 返回 304，无响应体

#### Scenario: 越权与缺失
- **WHEN** 以他人图片 id、不存在 id 或元数据存在但存储文件缺失的 id 请求
- **THEN** 均返回 404 `IMAGE_NOT_FOUND`

### Requirement: 下载原图
系统 SHALL 提供 `GET /api/images/{id}/download`：返回当前登录用户图片的原始字节，`Content-Type` 为图片 MIME，`Content-Disposition: attachment` 的文件名以 `name` 为准，`name` 缺失扩展名时 SHALL 按 `type` 补 `.png`/`.jpg`/`.webp`，含非 ASCII 字符的文件名 SHALL 以 RFC 5987 `filename*=UTF-8''` 形式给出；MUST NOT 返回缩放变体。图片不存在、不属于当前用户或存储文件缺失 SHALL 返回 404 `IMAGE_NOT_FOUND`；未登录 SHALL 返回 401。

#### Scenario: 下载成功且文件名补扩展
- **WHEN** 已登录用户下载 `name` 为"峡湾之上"（无扩展名）、`type` 为 `image/jpeg` 的图片
- **THEN** 返回 200，字节与存储原图一致，`Content-Disposition` 含 `attachment` 且解码后文件名为 `峡湾之上.jpg`

#### Scenario: 已有扩展名不重复补
- **WHEN** 下载 `name` 为 `IMG_0236.png` 的图片
- **THEN** 文件名保持 `IMG_0236.png`，不因 `type` 再追加扩展

#### Scenario: 中文名可还原
- **WHEN** 下载 `name` 为中文的图片
- **THEN** 响应含 `filename*=UTF-8''` 百分号编码形式，按 RFC 5987 解码得到原名称

#### Scenario: 下载的是原图而非变体
- **WHEN** 同一图片分别请求 `content?width=160` 与 `download`
- **THEN** `download` 响应字节与存储原图一致（大于等于变体大小，且解码尺寸等于原图尺寸）

#### Scenario: 越权下载
- **WHEN** 以他人图片 id 请求下载
- **THEN** 返回 404 `IMAGE_NOT_FOUND`
