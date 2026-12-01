# Design

## Context

见 proposal.md - Why。当前 `image-station-frontend` 已具备：`lib/api.ts` 的 JSON 请求封装 `request()`（自动携带 Bearer、401 全局处理、`ApiError{status,code,message}`）、`lib/session.ts` 令牌存取、`AuthProvider` 三态会话；`app/page.tsx` 登录后的内容区是占位文案。后端已在 8080 运行，`next.config.ts` rewrites 将 `/api/*` 代理到后端，同源请求可直接读取响应头。需求场景见 specs/frontend-image-management/spec.md。

## Goals / Non-Goals

**Goals:**
- 在不改动 frontend-auth 既有行为的前提下，把图库五种数据操作（列表/上传/重命名/预览/下载）接入现有请求封装与会话体系。
- 三布局浏览行为对齐原型：展览无限滚动（每批 6）、网格/列表分页（6/12/24/48 默认 12）、布局与位置记忆。

**Non-Goals:**
- 主题、点线背景、动效强度、鼠标响应、讲解标注等外观功能；错落跨列版式可简化为统一网格。
- 删除图片、搜索、标签、收藏（原型与 api.md 均无）。
- 后端接口与 `image-management` 规范的任何变更。

## Decisions

### D1 二进制资源用 fetch+blob 加载，而非直链
`/api/images/{id}/content|download` 需要 `Authorization` 头，而 `<img src>` 与 `<a href>` 无法携带。方案：统一用 `fetch`（经 `lib/api.ts` 扩展的 `requestBlob()`）取回 `Blob`，`URL.createObjectURL` 生成 src；下载时解析 `Content-Disposition` 的 `filename*`（RFC 5987）/`filename` 作为保存文件名。
备选：短期签名 URL（api.md 提及的 `?token=`）——后端未实现，排除。
配套：模块级 `Map<url, blobUrl>` 缓存（键含 width），`<img>` onLoad/onError 后由持有组件在卸载/替换时 `revokeObjectURL`；缓存超过上限（如 60 条）按插入序淘汰；会话清空（登出/401）时全量 revoke，防止跨账号残留。

### D2 三档宽度按场景选择，替代 srcset 响应式
blob 方案下无法用 `srcset` 由浏览器选档，改为前端按场景请求白名单宽度：网格/列表卡片缩略图 `width=480`、展览首两张跨列大图 `width=960`、灯箱大图 `width=960`（后端对小于 960 的原图自动回落原字节）；下载走 `/download` 原图。ETag/`Cache-Control: private` 由浏览器对 blob 天然免重复请求，缓存以 D1 的 Map 为准。

### D3 两套 feed 状态 + 代际号防竞态
`components/GalleryProvider.tsx`（客户端 Context）集中管理：
- `exhibit`：`items[]`、`nextPage`、`totalElements`、`loading`、`error`、`generation`；
- `paged`：`page`、`pageSize`、`data`、`loading`、`error`、`generation`。
每个请求发起时捕获当前 `generation`，返回时若代际已变（刷新、翻页、登出触发 `identity++`）则丢弃结果——沿用原型做法，避免慢响应覆盖新数据。上传成功/重命名 404/下载 404 后调用 `reset()` 使两套缓存失效并重载当前页/首批。
布局与每页数量持久化到 `localStorage`（键 `image-station-view`、`image-station-page-size`）；各布局滚动位置存内存 `Map<view, scrollY>`，切换布局前保存、渲染后 `scrollTo` 恢复（与原型一致，刷新不保留滚动）。

### D4 `lib/api.ts` 扩展而非重写
新增 `imageApi = { list, upload, rename, content, download }`：`list/rename` 复用现有 JSON `request()`（`rename` 用 PATCH，封装已支持）；`upload` 用 `FormData`（不手动设 `Content-Type`），响应仍为 JSON `Image`；`content/download` 走新的 `requestBlob()`。三者共享同一 401→`clearToken()+unauthorizedHandler` 路径，满足"复用认证会话"的要求，`authApi` 与现有导出签名不变。

### D5 组件划分与交互实现
- `GalleryToolbar`：总数（加载显示"—"）、"最新上传"、刷新、`ViewSwitcher`（展览/网格/列表三态按钮）。
- `ExhibitFeed`：`IntersectionObserver`（rootMargin 约 240px）触发续载，底部 `aria-live=polite` 状态条（正在加载/已显示 n 张/已显示全部 n 张/错误+重新加载）。
- `PagedCollection` + `PaginationBar`：区间文案"第 x–y 张，共 n 张"、每页数量下拉、上一页/下一页与页码，请求期间禁用；页码越界自动回退最后一页。
- `PhotoCard`：骨架占位→blob 显影→失败显示"图片加载失败"；操作入口：预览（打开灯箱）、下载、重命名；首屏前两张 eager、其余懒加载。
- `UploadModal`：拖拽（`dragover/drop`）+ `<input type=file accept="image/png,image/jpeg,image/webp">`；本地预览 `createObjectURL(file)`；本地校验类型（按扩展名+MIME 粗筛，最终以后端魔数为准）、≤5 MiB、名称 1–80；错误按 `ApiError.code` 行内映射（413/415/400），提交中禁用按钮。
- `RenameModal`：预填当前名、即时校验（`/^[\s\S]{1,80}$/` 且不含 `/\\` 与控制字符），成功后仅回调原位更新该 `Image` 的 `name`，不重载列表。
- `Lightbox`：`<dialog>`（原生 showModal，自带焦点圈定与 Esc）；keydown ←/→ 在当前已加载集合内移动（到头/尾停住不循环），缩略图条点击跳转，详情面板显示名称/`toLocaleString("zh-CN")` 日期/格式/体积，含下载与重命名入口；关闭后焦点归还触发卡片按钮（`dialog` 默认行为 + 显式记录 opener）。
- 空状态：`totalElements===0` 时显示"暂无照片"+"添加第一张照片"按钮（复用 `UploadModal`）。

### D6 React 19 约束沿用
effect 内不得同步 `setState`（上变更已验证的 lint 规则）：会话恢复、blob 加载完成等状态更新一律经 Promise/事件回调异步落值。

## Risks / Trade-offs

- [blob 缓存占内存] 480 宽变体约几十 KB/张，浏览数百张仍可控 → Map 上限 60 条 LRU 淘汰 + 登出全量 revoke。
- [扩展名/MIME 粗筛可被伪装文件绕过] 前端拦截仅为体验，最终由后端魔数校验返回 415 → 弹窗按 code 展示后端中文文案，不重复造轮子。
- [`Content-Disposition` 解析出错导致文件名异常] 同源代理下响应头可读 → 解析失败时回落 `${name}.${type 对应扩展}`，与后端补扩展规则一致。
- [展览与分页两套缓存导致上传后状态复杂] → 统一 `reset()` 语义：重置两 feed、回顶部/第一页，行为可预期。
- [灯箱停在未加载批次边界] 已加载集合内切换、到头停住（原型同款），不为灯箱预取全量数据。

## Migration Plan

纯前端增量：新增组件与 `lib/api.ts` 扩展，`app/page.tsx` 登录后分支替换占位为 `<GalleryProvider>` 包裹的图库界面；无数据迁移、无后端改动。回滚 = 还原 `page.tsx` 占位分支。

## Open Questions

（无——外观简化、宽度档位、灯箱不循环等细节已在上文定案，不影响规格场景。）
