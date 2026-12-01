# Tasks

## 1. 图片内容端点（预览/缩放）

- [x] 1.1 新建 `ImageContentService.content`：按 D2 回落链实现（width 白名单→解码→不放大→JPEG 缩放），返回字节 + 对应 `Content-Type`；单测覆盖：无 width 返回原图字节一致、960 宽图 `width=160` 输出解码宽 160 的 JPEG、`width=abc`/`width=320` 回落原图、160 宽图请求 480 不放大、WebP 样本（`prototype/gallery/photo-0-160.webp`）缩放为合法 JPEG、缩放过程不新增存储文件，运行通过
- [x] 1.2 新建 `ImageContentController` 的 `GET /api/images/{id}/content`：`@AuthenticationPrincipal` 取 userId、D1 归属校验、D3 ETag/`checkNotModified`/`Cache-Control: private`；MockMvc 集成测试（直灌仓储+存储造数）：200 原图与变体的 `Content-Type` 正确、ETag 二次请求 304 无响应体、他人/不存在/文件缺失均 404、未登录 401，运行通过

## 2. 下载端点

- [x] 2.1 `ImageContentService.downloadName`（无 `.` 补扩展、已有扩展保持）与控制器 `GET /api/images/{id}/download`（`ContentDisposition.attachment().filename(name, UTF_8)`，原图字节 + 存储 MIME）；单测覆盖三种 MIME 的补扩展与不重复补；集成测试断言：中文 name 响应含 `filename*=UTF-8''` 且解码还原、字节与存储原图一致、下载内容不等于任何缩放变体、404/401 与 content 端点一致，运行通过

## 3. 并行约束与契约核对

- [x] 3.1 核对文件清单：`git status` 仅出现本变更新增的 2 个主文件与测试文件，共享文件（`pom.xml`、配置、异常/处理器、实体/仓储/存储/校验器/DTO）零改动；核对 springdoc：`/v3/api-docs` 中 content 端点含 `width` 参数描述与 `image/*` 响应、download 端点为二进制流响应与 404 schema

## 4. 集成核对

- [x] 4.1 以 `--server.port=8084` 启动本 worktree 服务，运行 `mvnw test` 全量通过（含地基与既有认证回归）；E2E：注册（`content_download_` 前缀）→登录→造 960 宽 JPEG 与 WebP 各一张→原图/三档变体/非法 width/304/下载中文名/越权 404 全链路核对，清理测试行与临时存储目录

## Workflow follow-up

- 完成后提交本分支（代码+测试+本变更工件），由评审者合并回 main；三个并行变更合并顺序任意、无文件冲突。
- 评审通过并合并后归档本变更，将"获取图片内容（预览）""下载原图"同步进 `image-management` 主规格。
