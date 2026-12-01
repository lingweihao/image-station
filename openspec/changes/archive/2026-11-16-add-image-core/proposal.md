# Proposal

## Why

认证后端已完成，但个人图片管理的六个接口（上传、列表、详情、更名、预览、下载）缺少共享地基：它们都依赖同一批"会被多个功能同时触碰"的文件（实体、仓储、文件存储、校验规则、错误码、依赖与配置）。为了后续用 git worktree 并行开发三个功能变更并保证"每个变更只新增自己的文件、合并不冲突"，必须先把这些共享物一次性沉到一个公共基础变更中。

## What Changes

- 新增 `Image` JPA 实体与 `ImageRepository`：按用户隔离查询、`uploadTime`/`id` 倒序分页、`findByIdAndUserId` 访问他人图片返回空（不暴露资源存在性）。
- 新增 `ImageStorage` 接口与本地磁盘实现：保存/读取原始文件字节，存储键约定 `{storageRoot}/{userId}/{id}.{ext}`，只存原图（缩放变体由后续预览接口即时生成，不落盘）。
- 新增共享契约：`ImageResponse` DTO（`id`/`name`/`size`/`type`/`uploadTime`，不返回 `userId`）、图片名称校验（1–80 字符、禁止斜杠与控制字符）、PNG/JPEG/WebP 魔数类型嗅探。
- 扩展 `ApiException`：新增 `IMAGE_NOT_FOUND`（404）、`FILE_TOO_LARGE`（413）、`UNSUPPORTED_MEDIA_TYPE`（415）错误工厂；`GlobalExceptionHandler` 将 multipart 超限异常统一映射为 413 `FILE_TOO_LARGE`。
- `pom.xml` 预加图片缩放库（Thumbnailator）与 WebP 解码插件（TwelveMonkeys imageio-webp），`application.properties` 预配 multipart 上限（单文件 5MB）与存储根目录——确保后续并行变更不再修改这两个共享文件。
- 本变更不新增任何对外 HTTP 端点；端点行为由后续三个并行变更（image-upload-rename / image-list-detail / image-content-download）承接。

无破坏性变更（BREAKING：无）。

## Capabilities

### New Capabilities

- `image-management`：个人图片管理的共享契约——图片元数据模型与用户隔离、原图文件存储、名称与类型校验规则、统一错误码与响应数据形状。后续功能变更（上传/更名、列表/详情、预览/下载）将向本能力追加端点级需求。

### Modified Capabilities

（无。`user-auth` 需求不变；`/api/images/**` 的登录保护已由现有 SecurityConfig 的 `anyRequest().authenticated()` 覆盖。）

## Impact

- 代码：`image-station-backend/` 下新增 entity/repository/storage/validation 相关类；改动既有共享文件 `ApiException.java`、`GlobalExceptionHandler.java`、`pom.xml`、`application.properties`（均在本变更内一次完成）。
- 数据：新表 `images`（`ddl-auto=update` 自动建表，不触碰现有 `users` 表与数据）。
- 配置：`spring.servlet.multipart.*`、`app.storage.root`。
- 依赖：Thumbnailator（缩放）、TwelveMonkeys imageio-webp（WebP 解码，供后续预览接口使用）。
- 协作流程：本变更合并 main 后，从 main 拉出三个 git worktree 并行开发；前提是先在 `lab11` 根目录初始化 git 仓库（`git init` + 提交现状，属流程前置动作，不是本变更的代码交付物）。
- 参考：接口契约依据 `api.md`（第三、四、五章）。
