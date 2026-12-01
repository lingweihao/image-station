# Proposal

## Why

图库浏览（网格/列表分页与展览模式无限滚动）与预览详情面板都只需要一个数据来源：当前用户的分页图片列表，外加按 id 取单张图片详情。`add-image-core` 已交付 `ImageRepository` 的用户隔离分页查询与排序契约、`ImageResponse` 形状，本变更把这两块只读能力落成 HTTP 端点——只新增自己的文件，不修改任何共享文件。

## What Changes

- 新增 `GET /api/images`：query `page`（整数 ≥1，默认 1）、`size`（整数 1–50，默认 12）；按 `uploadTime` 倒序、同一时刻按 `id` 倒序返回当前用户图片；响应为分页信封 `{ content: ImageResponse[], totalElements, totalPages, currentPage, size }`；参数越界返回 400 `VALIDATION_ERROR`；页码超出总页数返回空 `content` 的正常信封。
- 新增 `GET /api/images/{id}`（详情）：返回 200 与 `ImageResponse`；不存在或不属于当前用户返回 404 `IMAGE_NOT_FOUND`。
- 复用公共基础，零共享改动：实体/仓储/DTO/错误码/鉴权全部现成；不新增依赖、不改配置。
- 契约依据 `api.md` §3.2、§4.3、§5；"上传后回到首位""展览无限滚动"分别由排序契约与前端多次请求天然成立，本变更不实现前端行为。

无破坏性变更（BREAKING：无）。

## Capabilities

### New Capabilities

（无——沿用 `add-image-core` 建立的 `image-management`。）

### Modified Capabilities

- `image-management`：新增两条端点级需求——"分页获取图片列表"与"获取图片详情"。

## Impact

- 新增文件：`web/ImageQueryController.java`、`service/ImageQueryService.java`、`dto/ImagePageResponse.java` 及配套测试；不触碰其他既有文件。
- API：`/api/images` 的 GET 列表与 `GET /api/images/{id}` 两个操作（springdoc 自动生成）。
- 数据：只读 `images` 表，无写入、无 schema/配置变更。
- 并行协作：与 `image-upload-rename`（POST/PATCH）、`image-content-download`（content/download）文件集与"方法+路径"组合均不相交；列表 `content` 项形状与所有变更共用 `ImageResponse`。
