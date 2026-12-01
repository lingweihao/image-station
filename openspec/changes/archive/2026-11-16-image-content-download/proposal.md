# Proposal

## Why

卡片缩略图、灯箱大图与下载按钮都需要把存储中的原图字节变成 HTTP 图片流：预览要按宽度即时缩放以省流量，下载要回原始字节并带上正确的文件名。`add-image-core` 已交付 `ImageStorage` 读取、`ImageRepository` 用户隔离查询、413/415 之外的错误码工厂，并在 `pom.xml` 预置了 Thumbnailator 与 imageio-webp 解码依赖，本变更把"图片内容"与"下载"两个字节流端点落成 HTTP 行为——只新增自己的文件，不修改任何共享文件。

## What Changes

- 新增 `GET /api/images/{id}/content`：返回当前用户图片的二进制内容；query `width` 选填，仅 `160`/`480`/`960` 生效（即时缩放，变体以 JPEG 编码输出），缺省或非法值返回原图；原图宽度不大于请求宽度时不放大、直接返回原图；响应带 `Content-Type`（原图为存储 MIME，变体为 `image/jpeg`）、`Cache-Control: private` 与 `ETag`（支持 `If-None-Match` → 304）。
- 新增 `GET /api/images/{id}/download`：返回原始字节流，`Content-Type` 为图片 MIME，`Content-Disposition: attachment` 文件名以 `name` 为准、缺失扩展名时按 `type` 补 `.png`/`.jpg`/`.webp`（非 ASCII 文件名用 RFC 5987 `filename*` 编码）。
- 两个端点均要求登录；图片不存在、不属于当前用户或存储文件缺失一律 404 `IMAGE_NOT_FOUND`。
- 复用公共基础，零共享改动：不新增依赖（缩放库与 WebP 解码已预置）、不改配置/异常/存储/仓储。
- 契约依据 `api.md` §3.5、§3.6；变体不落盘、即时生成（已确认决策）。

无破坏性变更（BREAKING：无）。

## Capabilities

### New Capabilities

（无——沿用 `add-image-core` 建立的 `image-management`。）

### Modified Capabilities

- `image-management`：新增两条端点级需求——"获取图片内容（预览）"与"下载原图"。

## Impact

- 新增文件：`web/ImageContentController.java`、`service/ImageContentService.java` 及配套测试；不触碰其他既有文件。
- API：`/api/images/{id}/content` 与 `/api/images/{id}/download` 两个 GET 操作（springdoc 自动生成）。
- 数据：只读 `images` 表与存储文件，无写入。
- 并行协作：与 `image-upload-rename`（POST/PATCH）、`image-list-detail`（GET 列表/详情）文件集与"方法+路径"组合不相交；依赖地基冒烟测试已验证的 WebP 解码→JPEG 缩放链路。
