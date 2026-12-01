# Tasks

## 1. 上传服务（校验链与落库落盘）

- [x] 1.1 新建 `ImageWriteService.upload`：按 D3 顺序实现（魔数嗅探→5 MiB 业务复核→名称回落与校验→保存实体→写存储），`uploadTime` 截断到毫秒、`userId` 由参数传入；服务单测（mock 仓储/存储）覆盖：合法 JPEG 成功返回实体字段正确、空文件 400、6 MiB 413、伪装扩展名 415、`name` 留空取原文件名、原文件名含路径时截路径、非法名 400、存储抛错时事务回滚不留实体行，运行通过
- [x] 1.2 新建 `ImageWriteController` 的 `POST /api/images`（multipart：`file` 必填 + `name` 选填，`@AuthenticationPrincipal` 取 `userId`，201 返回 `ImageResponse`）；MockMvc 集成测试用注册/登录取得的真实 token 上传三种魔数样本各一次，断言 201、响应恰含五个契约字段且 `type/size` 正确、临时存储目录下 `{userId}/{id}.{ext}` 字节与上传一致；未带 token 断言 401 且无落库落盘

## 2. 更名服务与端点

- [x] 2.1 新建 `RenameImageRequest` record 与 `ImageWriteService.rename`（`findByIdAndUserId`→404 `IMAGE_NOT_FOUND`；`ImageNameValidator` 校验；仅更新 `name`）；服务单测覆盖：成功更名且 `size/type/uploadTime` 不变、他人图片 404、不存在 404、非法名 400 且原名称保持，运行通过
- [x] 2.2 补 `ImageWriteController` 的 `PATCH /api/images/{id}`（200 返回更新后 `ImageResponse`）；MockMvc 集成测试：本人图片更名 200 且数据库行仅 `name` 变化、以他人图片 id 更名 404、非法名 400、未登录 401

## 3. 并行约束与契约核对

- [x] 3.1 核对文件清单：`git status` 仅出现本变更新增的 3 个主文件与测试文件，`pom.xml`、`application.properties`、`SecurityConfig`、`ApiException`、`GlobalExceptionHandler`、实体/仓储/存储/校验器/DTO 均无改动；核对 springdoc：`/v3/api-docs` 中 `POST /api/images` 的 requestBody 为 `multipart/form-data`（`file` binary 必填、`name` 选填），`PATCH /api/images/{id}` 含 200/400/404 响应 schema

## 4. 集成核对

- [x] 4.1 以 `--server.port=8082` 启动本 worktree 服务，运行 `mvnw test` 全量通过（含 `add-image-core` 地基测试与既有认证回归）；E2E 走完整链路：注册（唯一前缀用户名）→登录→上传 PNG→上传伪装扩展名 415→上传 6 MiB 413→更名→改他人图片 404，并清理测试用户对应 `images` 行与临时存储文件

## Workflow follow-up

- 完成后提交本分支（代码+测试+本变更工件），由评审者合并回 main；合并顺序任意（与另两个并行变更文件集不相交）。
- 评审通过并合并后归档本变更，将"上传图片""修改图片名称"两条需求同步进 `image-management` 主规格。
