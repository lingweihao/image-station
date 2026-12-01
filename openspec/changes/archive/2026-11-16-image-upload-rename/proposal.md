# Proposal

## Why

图库需要"写入"能力：用户上传本地图片进入个人图库、并能为已上传的图片改一个可读的名称。`add-image-core` 已交付全部共享地基（`Image` 实体与仓储、`ImageStorage`、名称校验、魔数嗅探、错误码工厂、`ImageResponse`、multipart 与缩放依赖），本变更只需新增两个端点的控制器、服务与测试——严格遵守并行约束：**只新增自己的文件，不修改任何共享文件**。

## What Changes

- 新增 `POST /api/images`（上传图片，`multipart/form-data`）：`file` 必填（非空、≤5 MiB、按魔数仅收 PNG/JPEG/WebP），`name` 选填（1–80 字符；留空取原文件名）；成功返回 201 与 `ImageResponse`，新图归属当前登录用户、`uploadTime` 为服务端当前时间、原始字节写入 `ImageStorage`。
- 新增 `PATCH /api/images/{id}`（修改图片名称）：Body `{ "name": "..." }`，服务端最终校验名称；成功返回 200 与更新后的 `ImageResponse`，仅名称变化；图片不存在或不属于当前用户返回 404 `IMAGE_NOT_FOUND`。
- 复用公共基础，零共享改动：不新增依赖、不改 `pom.xml`/`application.properties`/`SecurityConfig`/`ApiException`/`GlobalExceptionHandler`/实体/仓储/存储/校验器/DTO；鉴权由现有 `anyRequest().authenticated()` 覆盖。
- 契约依据 `api.md` §3.3、§3.4、§5；行为基线为 `image-management` 能力既有需求（名称校验、魔数识别、大小限制、错误码、响应形状），本变更将其落到端点级。

无破坏性变更（BREAKING：无）。

## Capabilities

### New Capabilities

（无——沿用 `add-image-core` 建立的 `image-management`。）

### Modified Capabilities

- `image-management`：新增两条端点级需求——"上传图片"与"修改图片名称"，把基础变更中的校验/存储/错误契约落实为对外 HTTP 行为。

## Impact

- 新增文件（全部为本变更独有）：`web/ImageWriteController.java`、`service/ImageWriteService.java`、`dto/RenameImageRequest.java` 及配套测试类；不触碰其他任何既有文件。
- API：`/api/images` 的 POST 与 PATCH 两个操作（springdoc 自动生成，无需配置改动）。
- 数据/文件：写入既有 `images` 表与 `{storageRoot}/{userId}/{id}.{ext}`（均为 `add-image-core` 已建结构）。
- 并行协作：`image-list-detail`、`image-content-download` 与本变更文件集不相交；上传后"回到图库首位"的列表行为由 `image-list-detail` 的分页排序契约保证，本变更不实现列表。
