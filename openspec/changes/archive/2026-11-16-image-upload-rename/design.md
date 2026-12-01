# Design

## Context

- 地基已就绪（`add-image-core`，本分支基点 `b7704e2`）：`Image`/`ImageRepository`、`ImageStorage`（`{root}/{userId}/{id}.{ext}`）、`ImageNameValidator`、`ImageTypeSniffer`、`ApiException.imageNotFound()/fileTooLarge()/unsupportedMediaType()`、`MaxUploadSizeExceededException→413` 全局映射、`ImageResponse`、multipart 5MB 配置。
- 当前用户获取方式（既有模式）：`JwtAuthFilter` 把 `JwtService.AuthPrincipal(Long id, String username)` 放入 `SecurityContext`，控制器用 `@AuthenticationPrincipal` 取 `id` 作 `userId`。
- 并行约束：本分支只允许新增文件；`image-list-detail`、`image-content-download` 各自新增自己的文件。
- 既有校验风格：服务层手工校验并抛 `ApiException.validationError`（项目未引入 `spring-boot-starter-validation`，不为此新增依赖）。

## Goals / Non-Goals

**Goals:**

- `POST /api/images` 与 `PATCH /api/images/{id}` 两个端点达到 `api.md` §3.3/§3.4 契约。
- 全部校验在产生任何副作用（落库/落盘）之前完成。
- 只新增 `ImageWriteController`、`ImageWriteService`、`RenameImageRequest` 与测试文件。

**Non-Goals:**

- 列表/详情/预览/下载/删除；"上传后回到首位"由列表变更的排序契约体现。
- 孤儿文件清理任务；缩略图生成（属预览变更）。

## Decisions

### D1 单一控制器 `ImageWriteController`，两个端点同文件

`@RestController @RequestMapping("/api/images")`：`@PostMapping(consumes = multipart/form-data)` upload（`@RequestParam("file") MultipartFile` + `@RequestParam(value="name", required=false) String name`）、`@PatchMapping("/{id}")` rename（`@RequestBody RenameImageRequest`）。与 `image-list-detail`/`image-content-download` 的控制器按文件名与"方法+路径"双重不相交。springdoc 自动产出 multipart 与 `width` 无关的 OpenAPI 描述，无需配置改动。

### D2 归属用户取自 `@AuthenticationPrincipal AuthPrincipal`

`userId = principal.id()` 注入实体；请求参数中不存在 `userId` 通道，杜绝越权指定归属。

### D3 上传流程顺序：全量校验 → 落库取 id → 落盘

`ImageWriteService.upload(...)`（`@Transactional`）：
1. `file.getBytes()` → `ImageTypeSniffer.sniff`（空文件→400、未识别→415）；
2. 业务复核 `size > 5 MiB → ApiException.fileTooLarge()`（框架 413 映射之外的双保险，见 D7）；
3. 名称：`name` 去空白后非空则用之，否则取 `originalFilename` 的文件名部分（截去路径，`/`与`\` 最后出现处之后）；再经 `ImageNameValidator.validate`（原文件名缺失或非法 → 400）；
4. 保存 `Image` 实体（`uploadTime = Instant.now().truncatedTo(MILLIS)`，与 DATETIME(3) 精度一致）获得 `id`；
5. `ImageStorage.save(userId, id, mime, bytes)`。
步骤 5 抛 `UncheckedIOException` 时事务回滚实体行，可能残留半写文件——接受为已知风险（R2），不做补偿删除以保持实现最小。

### D4 更名：读-改-写，仅动 `name`

`findByIdAndUserId(id, userId)` → 空则 `imageNotFound()`（404，不区分不存在/他人）；`ImageNameValidator.validate(body.name())` → `setName` → `save`；返回 `ImageResponse.from`。`size/type/uploadTime` 不触碰。

### D5 请求 DTO 与响应

`RenameImageRequest(String name)` record（新增文件；`name` 必填校验走 `ImageNameValidator`，不用 Bean Validation）。响应统一 `ImageResponse`；上传成功 201 带响应体，不设 `Location` 头（`api.md` 未要求）。

### D6 测试策略（复用既有模式，只新增测试文件）

- 服务单测：mock `ImageRepository`/`ImageStorage`（Mockito，Boot 自带），覆盖校验链顺序、名称回落、404 边界。
- 控制器集成：`@SpringBootTest` + `@AutoConfigureMockMvc`，用注册/登录端点取真实 token（同 `AuthFlowE2E` 模式），`multipart()` 上传三种魔数样本与坏样本、PATCH 成功/400/404/401；测试用户用唯一前缀（如 `upload_rename_`）避免并行分支在共享 MySQL 上互踩。
- 落盘断言：临时 `app.storage.root`（测试属性覆盖）下核对 `{userId}/{id}.{ext}` 存在且字节一致。

### D7 5 MiB 判定基准

框架 `max-file-size=5MB`（=5 MiB）先行拦截 → 413；业务复核用 `bytes.length > 5 * 1024 * 1024` → 同样 413 `FILE_TOO_LARGE`，文案一致。两处同值，避免"框架放行/业务拒绝"边界不一致。

## Risks / Trade-offs

- [R1 并行分支同时跑服务/E2E] → 各自 `--server.port` 错开（本分支建议 8082）；E2E 用户名前缀唯一；`images` 表为共享 schema，测试数据用 `userId` 隔离并在清理阶段删除。
- [R2 落盘失败残留孤儿文件] → 接受：文件不可达（无对应行）不影响正确性，仅浪费磁盘；清理任务列为后续扩展。
- [R3 `MultipartFile.getBytes()` 全量进内存] → 与地基 `ImageStorage(byte[])` 契约一致，5 MiB 上限内可接受。
- [R4 原文件名含非法字符（如带斜杠的路径名）] → D3 第 3 步截路径后再校验，仍非法则 400，不静默清洗。

## Migration Plan

无 schema/配置迁移（地基已备）。上线即两个新端点生效；回滚 = 删除本分支新增文件，`images` 表与存储目录不受影响（其他变更不依赖这两个端点）。

## Open Questions

- 上传响应是否需要 `Location` 头指向新资源——`api.md` 未要求，默认不加；若前端需要可在 apply 后补。
