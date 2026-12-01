# Design

## Context

- 认证后端已就绪：`SecurityConfig` 以 `anyRequest().authenticated()` 兜底，新增 `/api/images/**` 无需改动安全配置；`ApiException` + `GlobalExceptionHandler` 已建立 `{"code","message"}` 错误契约；JPA + MySQL，`spring.jpa.hibernate.ddl-auto=update`。
- 现有工程以 `pom.xml` 为准：Spring Boot 4.1.2、Java 17（`config.yaml` 中"Java 21"与实际不符，工件遵循现有项目）。包根 `com.gzus.image_station_backend`。
- 接口契约来源 `api.md`；行为基线见 `specs/image-management/spec.md`。
- 关键约束：后续三个功能变更将在独立 git worktree 并行开发，且**只新增自己的文件**。因此一切"多功能共享的文件"（实体、仓储、存储、DTO、校验工具、错误工厂、`pom.xml`、`application.properties`）必须在本变更一次改完。

## Goals / Non-Goals

**Goals:**

- 交付图片管理的共享地基：数据模型、用户隔离查询、原图存储、名称/类型/大小校验、统一错误码、响应形状。
- 预置后续预览接口所需的依赖与配置，使并行变更零共享文件改动。
- 每个共享契约都有可直接运行的单元/切片测试。

**Non-Goals:**

- 不新增任何 HTTP 端点（上传/列表/详情/更名/预览/下载由后续变更承接）。
- 不预生成 160/480/960 变体、不做缩放缓存（已确认"请求时即时缩放"，本变更只预加库）。
- 不做删除、搜索、标签、收藏；不引入对象存储/S3。

## Decisions

### D1 数据模型：`images` 表，`userId` 用普通列而非实体关联

字段：`id BIGINT AUTO_INCREMENT PK`、`user_id BIGINT NOT NULL`、`name VARCHAR(80) NOT NULL`、`size BIGINT NOT NULL`、`type VARCHAR(32) NOT NULL`（MIME）、`upload_time DATETIME(3) NOT NULL`；复合索引 `(user_id, upload_time, id)` 支撑"用户过滤 + uploadTime 倒序、同刻 id 倒序"分页（MySQL 可反向扫描，无需 DESC 索引）。
`user_id` 存 `Long` 而非 `@ManyToOne User`：避免改动现有 `User.java`（共享文件），归属关系由服务端从 Token 注入。备选"文件字节存库 BLOB"被否——5MB 级字节膨胀数据库且流式下载不便。
`ddl-auto=update` 只新建表，不触碰既有 `users` 表与数据，满足"涉及持久化时保留已有数据"。

### D2 存储键约定：`{app.storage.root}/{userId}/{id}.{ext}`

按用户分目录实现物理隔离；`ext` 由 `type` 固定映射（`image/png→png`、`image/jpeg→jpg`、`image/webp→webp`），数据库不存路径列，避免路径与元数据不一致。备选"扁平 `{id}.{ext}`"被否：单目录文件数增长后难管理且无隔离。存储根目录经 `StorageProperties`（`app.storage.root`，默认 `./data/storage`，可用环境变量覆盖）绑定，属新增文件。

### D3 存储抽象：`ImageStorage` 接口 + `LocalDiskImageStorage` 实现

接口形如 `save(long userId, long imageId, String mime, byte[] content)` / `byte[] read(long userId, long imageId, String mime)`，读取缺失文件抛 `ApiException.imageNotFound()`。5 MiB 上限下整读 `byte[]` 可接受；将来换对象存储只替换实现，接口不变。后续上传/预览/下载变更只依赖接口。

### D4 错误扩展：在现有 `ApiException` 上加工厂，在 `GlobalExceptionHandler` 加一个 handler

新增 `imageNotFound()`（404 `IMAGE_NOT_FOUND`）、`fileTooLarge()`（413 `FILE_TOO_LARGE`）、`unsupportedMediaType()`（415 `UNSUPPORTED_MEDIA_TYPE`）静态工厂；`GlobalExceptionHandler` 增加 `MaxUploadSizeExceededException → 413 FILE_TOO_LARGE` 映射（否则 multipart 超限会落入兜底 handler 变 500）。备选"独立 ImageApiException 类"被否：现有 `ApiException` 已是统一载体，且这两处共享文件的改动必须在本变更完成。中文文案与 `api.md` 第五章一致。

### D5 依赖预置：Thumbnailator + TwelveMonkeys imageio-webp

预览接口"请求时即时缩放"已确认，缩放库必须在 foundation 就进 `pom.xml`（否则并行分支要改共享文件）。选型：Thumbnailator（纯 Java、API 简单）+ `com.twelvemonkeys.imageio:imageio-webp`（runtime 范围，补齐 ImageIO 不认 WebP 的解码缺口）。已知限制：TwelveMonkeys WebP 只解码不编码，故 width 变体统一输出 JPEG——与 `api.md` "建议 WebP/JPEG"一致；原图下载仍返回原始字节。

### D6 共享契约类的包与形态

- `entity/Image.java`、`repository/ImageRepository.java`（`Page<Image> findByUserId(Long userId, Pageable)`、`Optional<Image> findByIdAndUserId(Long id, Long userId)`）。
- `dto/ImageResponse.java`：`record` + `static from(Image)`，恰含 `id/name/size/type/uploadTime`，`uploadTime` 序列化为 UTC ISO 8601；不暴露 `userId` 与存储路径。
- `validation/ImageNameValidator.java`：静态校验（trim 后 1–80、禁 `/` `\` 控制字符），失败抛 `validationError` 并返回规范化名称。
- `validation/ImageTypeSniffer.java`：读前 12 字节魔数，返回 MIME 或抛 `unsupportedMediaType`。
均落在现有包结构旁（`entity`/`repository`/`validation` 已存在或自然新建），不重命名既有类。

### D7 multipart 配置

`application.properties` 增 `spring.servlet.multipart.max-file-size=5MB`（Spring 的 MB 为 1024²，恰为 5 MiB）与 `max-request-size=6MB`（给表单字段留余量）。业务层仍按 5 MiB 复核，双保险。

## Risks / Trade-offs

- [TwelveMonkeys/Thumbnailator 与 Boot 4.1.2 的兼容性未在仓库验证] → apply 阶段先跑最小解码/缩放冒烟测试；若 imageio-webp 不可用，预览接口对 WebP 回落返回原图（记入预览变更，不影响本变更其余交付）。
- [并行 worktree 共用 MySQL 与 8080 端口] → 各分支用 `SERVER_PORT` 错开；E2E 测试使用互不相同的用户名前缀，避免唯一约束互踩。
- [git 仓库尚未初始化，worktree 流程无从谈起] → 前置动作：在 `lab11` 根 `git init` 并提交现状（含 `openspec/`），本变更合并 main 后再拉三个分支。
- [`byte[]` 全量进内存] → 5 MiB 上限下吞吐可接受；接口抽象已隔离该决定，后续可无痛改流式。
- [`ddl-auto=update` 不做列删除/收缩] → 本变更只增表零迁移；schema 演进风险留给后续统一处理。

## Migration Plan

上线即 `mvn spring-boot:run` 自动建 `images` 表，无数据迁移、无停机。回滚：删除 `images` 表与 `{storageRoot}` 目录即可，`users` 与认证功能不受影响（新表无外键约束到 `users`，仅逻辑归属）。

## Open Questions

- 存储根目录生产环境的实际路径与权限（部署时定，默认 `./data/storage` 可被环境变量覆盖）。
- 预览响应的 `Cache-Control`/`ETag` 具体策略（属 image-content-download 变更）。
