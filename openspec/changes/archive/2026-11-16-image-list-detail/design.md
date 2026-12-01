# Design

## Context

- 地基已就绪（`add-image-core`，本分支基点 `b7704e2`）：`ImageRepository.findByUserId(Long, Pageable)` 与 `findByIdAndUserId`、排序契约（`uploadTime` 倒序、同刻 `id` 倒序）、`ImageResponse`、`ApiException.validationError/imageNotFound`、未登录 401 入口。
- 并行约束：只新增文件。`GlobalExceptionHandler` 是共享文件，本分支不得为其追加 `@ExceptionHandler`——参数非法的 400 必须在本变更自己的代码内产生。
- 项目既有风格：服务层手工校验抛 `ApiException`（无 Bean Validation 依赖）。

## Goals / Non-Goals

**Goals:**

- `GET /api/images` 分页信封与 `GET /api/images/{id}` 详情达到 `api.md` §3.2 契约。
- 只新增 `ImageQueryController`、`ImageQueryService`、`ImagePageResponse` 与测试文件。

**Non-Goals:**

- 无限滚动/页码回退等前端交互；上传、更名、图片字节流（分属另两个并行变更）。

## Decisions

### D1 三个新文件，双 GET 端点同控制器

`ImageQueryController`（`@RequestMapping("/api/images")`）：`@GetMapping` list、`@GetMapping("/{id}")` detail。与 `ImageWriteController`（POST/PATCH）、内容下载控制器按文件名与"方法+路径"双重不相交。

### D2 `page`/`size` 以字符串接收并手工解析

因不能给 `GlobalExceptionHandler` 加 `MethodArgumentTypeMismatchException` 映射，`@RequestParam(defaultValue = "1") String page, @RequestParam(defaultValue = "12") String size` 接收，服务层 `parsePositive(page)`/`parseSizeRange(size)`：非整数或越界（page<1、size∉[1,50]）→ `ApiException.validationError("分页参数不合法：page 为不小于1的整数，size 为1—50的整数")`。错误来源是本变更代码，400 形状与全局一致。

### D3 分页信封 `ImagePageResponse` record

`record ImagePageResponse(List<ImageResponse> content, long totalElements, int totalPages, int currentPage, int size)`；`currentPage` 取请求页码（非 `Page.getNumber()+1`，保证超页场景仍回显请求值），`totalPages` 取 `Page.getTotalPages()`（空库自然为 0）。`content` 逐项 `ImageResponse.from`。

### D4 查询与排序

`ImageQueryService.list(userId, page, size)`：`PageRequest.of(page - 1, size, Sort.by(desc("uploadTime"), desc("id")))` → `findByUserId`。排序定义集中在此一处，与地基仓储测试锁定的契约一致。详情走 `findByIdAndUserId(...).orElseThrow(ApiException::imageNotFound)`。

### D5 测试策略

- 服务单测：mock `ImageRepository`，断言 Pageable 参数（页码换算、排序字段）、参数解析 400 分支、信封字段回显。
- 控制器集成：`@SpringBootTest` + `@AutoConfigureMockMvc`，注册唯一前缀用户（`list_detail_`）取 token，直接向 `ImageRepository` 灌 20 张不同 `uploadTime`（含并列时刻）的图片；断言默认分页/排序/超页空 `content`/400/404/401/用户隔离（灌两个用户的数据）。测试结束删除该用户图片行。
- 并行安全：只读端点不写业务表（测试数据自灌自清）；服务端口建议 8083。

## Risks / Trade-offs

- [R1 字符串手工解析分页参数略欠地道] → 受"不改共享文件"约束的最小代价方案；三个并行变更合并后如统一加 `MethodArgumentTypeMismatchException→400` 映射，可再简化（列为后续可选清理）。
- [R2 `size` 缺省 12 与前端展览 6] → 后端只定默认值，前端显式传参；`api.md` 允许。
- [R3 深分页性能] → 图库规模小，`Pageable` offset 足够；不做游标分页。

## Migration Plan

无迁移。回滚 = 删除本分支新增文件，只读端点消失，数据不受影响。

## Open Questions

- 无。
