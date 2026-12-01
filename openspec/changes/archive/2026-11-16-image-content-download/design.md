# Design

## Context

- 地基已就绪（`add-image-core`，本分支基点 `b7704e2`）：`ImageStorage.read`（文件缺失抛 404 `IMAGE_NOT_FOUND`）、`ImageRepository.findByIdAndUserId`、`pom.xml` 预置 Thumbnailator 0.4.20 + imageio-webp 3.12.0（冒烟测试已验证 WebP 解码→JPEG 缩放链路）、扩展名映射 `png/jpg/webp` 约定。
- 并行约束：只新增文件；`ImageStorage`/异常/仓储均不可改，越权与缺失语义直接复用其现有抛出。
- 已确认决策：变体即时缩放、不落盘缓存；`width` 非法值回落原图而非 400。

## Goals / Non-Goals

**Goals:**

- `GET /api/images/{id}/content`（含缩放/回落/协商缓存）与 `GET /api/images/{id}/download`（原图 + 文件名规则）达到 `api.md` §3.5/§3.6 契约。
- 只新增 `ImageContentController`、`ImageContentService` 与测试文件。

**Non-Goals:**

- 变体磁盘/内存缓存、按 DPR 多档预生成、签名 URL、下载计数。

## Decisions

### D1 归属与缺失统一为 404

`findByIdAndUserId(id, userId)` 空 → `imageNotFound()`；随后 `ImageStorage.read` 对"元数据在、文件丢"同样抛 404。两条路径对外不可区分，满足隔离与探测防护契约。

### D2 缩放算法与回落链

`ImageContentService.content(userId, image, width)`：
1. `width` 非 `{160,480,960}`（含非数字）→ 原图字节；
2. `ImageIO.read(bytes)` 解码失败（null）→ 原图字节（不报 500，坏文件仍可下载）；
3. 原图宽 ≤ 请求宽 → 原图字节（不放大）；
4. `Thumbnails.of(img).width(w).outputFormat("jpg")` → JPEG 变体，`Content-Type: image/jpeg`；原图路径 `Content-Type` 用存储 MIME。
变体只在响应内存中生成，MUST NOT 写入存储目录。

### D3 ETag 与 304

ETag 值 = `W/"{id}-{uploadTime.toEpochMilli()}"`（`uploadTime` 不可变、更名不改内容，天然稳定）。控制器用 Spring 的 `WebRequest.checkNotModified(etag)` 处理 `If-None-Match`，命中即 304 无响应体；`Cache-Control: private` 仅加在 content 端点（download 为附件下载，不设缓存头）。

### D4 下载文件名规则

`ContentDisposition.attachment().filename(finalName, StandardCharsets.UTF_8)`——Spring 对非 ASCII 自动输出 `filename*=UTF-8''` 百分号编码形式。补扩展：`name` 不含 `.` 时按 `type` 补 `.png`/`.jpg`/`.webp`（复用 `LocalDiskImageStorage.extensionOf` 的映射语义，在本变更服务内实现同表 switch，不触碰共享文件）；已有任意扩展名则保持原样，不做二次猜测。

### D5 测试样本策略

- 单测：`ImageIO.write` 现场生成 960 宽 PNG/JPEG 字节做缩放与回落断言；WebP 样本读取 `../prototype/gallery/photo-0-160.webp`（同地基冒烟测试路径约定），断言解码缩放输出为合法 JPEG。
- 集成：`@SpringBootTest` + `@AutoConfigureMockMvc`，注册 `content_download_` 前缀用户，直接用 `ImageRepository` + `ImageStorage` 灌元数据与原图字节（不依赖上传端点，保证与 `image-upload-rename` 分支可独立测试）；断言原图/变体字节差异、尺寸、304、`Content-Disposition` 解码、404/401；测试后删行删目录。

### D6 并行运行约定

本分支服务端口建议 8084；共享 MySQL 下测试数据按用户隔离并自清理。

## Risks / Trade-offs

- [R1 每次请求即时缩放耗 CPU] → 图库规模小、5 MiB 上限内单帧缩放毫秒级；变体缓存明确列为后续扩展。
- [R2 `ImageIO.read` 对损坏文件返回 null] → D2 回落原图，预览显示由前端容错；不掩盖为 500。
- [R3 ETag 依赖 `uploadTime` 不可变] → 已核对：更名（`image-upload-rename` D4）只动 `name`；若未来引入内容替换需同步变更 ETag 因子（记录于此）。
- [R4 WebP 编码不可用（仅解码插件）] → 变体统一 JPEG 输出，规格已按此写；原图 WebP 直出时 `Content-Type` 仍为 `image/webp`，浏览器兼容由前端 `<picture>` 负责。

## Migration Plan

无迁移、无新配置。回滚 = 删除本分支新增文件，两个只读端点消失。

## Open Questions

- 无。
