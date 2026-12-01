# Tasks

## 1. 分页列表

- [x] 1.1 新建 `ImageQueryService.list`：字符串解析 `page`/`size`（非整数或 page<1、size∉[1,50] → 400 `VALIDATION_ERROR`），`PageRequest.of(page-1, size, uploadTime desc + id desc)` 调 `findByUserId`，映射 `ImagePageResponse`（`currentPage` 回显请求页码）；服务单测（mock 仓储）覆盖换算与排序参数、默认值、三类 400 分支，运行通过
- [x] 1.2 新建 `ImagePageResponse` record 与 `ImageQueryController` 的 `GET /api/images`（`@AuthenticationPrincipal` 取 userId，200 返回信封）；MockMvc 集成测试：灌 20 张含并列 `uploadTime` 的图片后断言默认首页 12 条/`totalPages=2`/排序正确、`page=2&size=6` 取 7–12 新、`page=9` 空 `content` 且计数正确、`page=0`/`size=51`/`size=abc` 均 400、未登录 401、他人数据不可见，运行通过

## 2. 图片详情

- [x] 2.1 `ImageQueryService.detail`（`findByIdAndUserId` → `orElseThrow(imageNotFound)`）与 `ImageQueryController` 的 `GET /api/images/{id}`；测试覆盖：本人图片 200 且五字段与库一致、他人图片 404 `IMAGE_NOT_FOUND`、不存在 404、未登录 401，运行通过

## 3. 并行约束与契约核对

- [x] 3.1 核对文件清单：`git status` 仅出现本变更新增的 3 个主文件与测试文件，共享文件（`pom.xml`、配置、异常/处理器、实体/仓储/存储/校验器/`ImageResponse`）零改动；核对 springdoc：`/v3/api-docs` 中 `GET /api/images` 含 `page`/`size` 参数描述与分页信封 schema，`GET /api/images/{id}` 含 200/404 响应

## 4. 集成核对

- [x] 4.1 以 `--server.port=8083` 启动本 worktree 服务，运行 `mvnw test` 全量通过（含地基与既有认证回归）；E2E：注册（`list_detail_` 前缀）→登录→空库列表→直灌图片→翻页取全（12+8）→详情 200/404→非法参数 400，清理测试数据

## Workflow follow-up

- 完成后提交本分支（代码+测试+本变更工件），由评审者合并回 main；合并顺序任意。
- 评审通过并合并后归档本变更，将"分页获取图片列表""获取图片详情"同步进 `image-management` 主规格。
