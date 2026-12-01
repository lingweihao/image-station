# Tasks

## 1. 依赖与配置预置

- [x] 1.1 在 `pom.xml` 添加 Thumbnailator 与 TwelveMonkeys `imageio-webp`（runtime）依赖，运行 `mvnw dependency:resolve` 确认解析成功，并写一个最小冒烟测试：用 ImageIO 读取 `prototype/gallery/photo-0-160.webp` 能解码为 `BufferedImage`，且 Thumbnailator 能将其缩放为 JPEG 字节
- [x] 1.2 在 `application.properties` 增加 `spring.servlet.multipart.max-file-size=5MB`、`max-request-size=6MB` 与 `app.storage.root=${STORAGE_ROOT:./data/storage}`，新建 `StorageProperties` 绑定类，验证应用上下文加载测试通过且属性能注入

## 2. 数据模型与用户隔离查询

- [x] 2.1 新建 `Image` 实体（`id`/`userId`/`name`/`size`/`type`/`uploadTime`，复合索引 `(user_id, upload_time, id)`），启动应用核对 MySQL 中自动创建的 `images` 表结构与索引符合设计，且 `users` 表数据未受影响
- [x] 2.2 新建 `ImageRepository`（`findByUserId` 分页 + `findByIdAndUserId`），编写仓储测试覆盖：按 `uploadTime` 倒序、同刻按 `id` 倒序、分页仅返回本人数据、按 id 查他人图片返回空，运行测试通过

## 3. 校验与类型识别工具

- [x] 3.1 新建 `ImageNameValidator`（trim 后 1–80 字符、禁 `/` `\` 与控制字符，失败抛 400 `VALIDATION_ERROR` 中文文案），单元测试覆盖合法名、需 trim 的名、含斜杠、超长、全空白、含控制字符各分支并通过
- [x] 3.2 新建 `ImageTypeSniffer`（按文件头魔数识别 PNG `89 50 4E 47`、JPEG `FF D8 FF`、WebP `RIFF....WEBP`，未识别抛 415 `UNSUPPORTED_MEDIA_TYPE`），单元测试覆盖三种合法魔数、伪装扩展名的非图片字节、字节数不足三种情况并通过

## 4. 错误契约扩展

- [x] 4.1 在 `ApiException` 增加 `imageNotFound()`（404 `IMAGE_NOT_FOUND`）、`fileTooLarge()`（413 `FILE_TOO_LARGE`）、`unsupportedMediaType()`（415 `UNSUPPORTED_MEDIA_TYPE`）静态工厂，单元测试断言各工厂的 HTTP 状态、code 与中文 message 并通过
- [x] 4.2 在 `GlobalExceptionHandler` 增加 `MaxUploadSizeExceededException → 413 FILE_TOO_LARGE` 映射，用 MockMvc 切片测试（测试用 controller 抛出该异常）验证响应为 413 且响应体为 `{"code":"FILE_TOO_LARGE","message":"..."}`，而非兜底 500

## 5. 共享响应形状

- [x] 5.1 新建 `ImageResponse` DTO（`record`，恰含 `id`/`name`/`size`/`type`/`uploadTime`，`uploadTime` 序列化为 UTC ISO 8601），序列化单元测试断言字段集合不含 `userId` 与存储路径、时间格式形如 `2026-10-23T10:00:17.000Z`，并通过

## 6. 原图存储实现

- [x] 6.1 新建 `ImageStorage` 接口与 `LocalDiskImageStorage` 实现（路径 `{storageRoot}/{userId}/{id}.{ext}`，ext 由 MIME 映射 png/jpg/webp；读缺失文件抛 404 `IMAGE_NOT_FOUND`），单元测试覆盖保存后读回逐字节一致、不同 userId 目录隔离、读取不存在标识抛错三种情况并通过

## 7. 集成核对

- [x] 7.1 运行 `mvnw test` 全量通过（含既有认证测试回归），启动应用确认 `images` 表存在、`/hello` 与认证接口行为不变、未新增任何 `/api/images` 对外端点（请求返回 401/404 而非新行为）

## Workflow follow-up

- 本变更合并 main 后：在 `lab11` 根 `git init` 并提交（若尚未初始化），从 main 拉出 image-upload-rename、image-list-detail、image-content-download 三个 worktree 并行开发。
- 评审通过且实现完成后，归档本变更，将 `image-management` 能力同步为主规格。
