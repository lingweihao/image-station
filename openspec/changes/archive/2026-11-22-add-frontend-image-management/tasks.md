# Tasks

## 1. API 层扩展（lib/api.ts）

- [x] 1.1 新增 `imageApi.list(page,size)` 与 `imageApi.rename(id,name)`（复用 JSON `request()`，类型 `Page<Image>`/`Image`），并以 `npm run lint && npm run build` 零错误验证
- [x] 1.2 新增 `requestBlob(path)`：fetch 二进制、401 时走既有 `clearToken+unauthorizedHandler`、非 2xx 解析 `{"code","message"}` 抛 `ApiError`；构建通过且浏览器中越权 id 的 content 请求触发回到登录页
- [x] 1.3 实现 blob 缓存（`Map<key,blobUrl>`，键含 width，上限 60 条按插入序淘汰、淘汰时 `revokeObjectURL`；登出/401 时全量 revoke），用浏览器 DevTools 观察 Object URL 数量不随浏览无限增长
- [x] 1.4 新增 `imageApi.upload(file,name)`（FormData，不手动设 Content-Type）与 `imageApi.download(id)`（返回 `{blob, filename}`，解析 `Content-Disposition` 的 `filename*`/`filename`，失败回落 `name+扩展`）；构建零错误

## 2. 图库状态层（GalleryProvider）

- [x] 2.1 新建 `components/GalleryProvider.tsx`：exhibit feed（items/nextPage/totalElements/loading/error）与 paged feed（page/pageSize/data/loading/error）两套独立状态，请求带代际号、代际变更丢弃响应；登录后页面渲染出工具栏与首批数据即验证
- [x] 2.2 布局与每页数量持久化到 `localStorage`（`image-station-view`、`image-station-page-size`），滚动位置内存 Map 保存/恢复；浏览器中切换布局往返后页码与位置保持、刷新后布局恢复
- [x] 2.3 实现 `reset()`（两 feed 失效重载、回顶部/第一页）并挂到上传成功与 404 陈旧数据处理路径；上传后新图出现在三种布局首位

## 3. 工具栏与三种布局

- [x] 3.1 `app/page.tsx` 登录后分支替换占位为 `GalleryProvider` + 图库界面；`GalleryToolbar` 显示"所有照片"、上传入口、总数（加载中"—"、完成后 `totalElements+"张照片"`）、"最新上传"、刷新（加载中禁用）；浏览器核对空账号显示"0张照片"
- [x] 3.2 `ExhibitFeed`：`IntersectionObserver`（rootMargin≈240px）每批 6 张续载，底部 `aria-live` 状态条三态文案（正在加载/已显示 n 张/已显示全部 n 张），失败显示错误+"重新加载"且保留已展示内容；用多图账号滚动验证续载与到底停载
- [x] 3.3 `PagedCollection`+`PaginationBar`：每页 6/12/24/48 默认 12、区间文案"第 x–y 张，共 n 张"、上一页/下一页与页码、请求期间禁用、改每页数量回第 1 页、越界自动回退最后一页；浏览器逐项操作核对
- [x] 3.4 空状态（"暂无照片"+"添加第一张照片"打开上传弹窗）与首次加载失败错误+重试（重试请求当前页/当前批次、已加载内容保留）；断开后端复现错误提示，恢复后重试成功

## 4. 图片卡片

- [x] 4.1 `PhotoCard`：经 blob 缓存请求 `content?width=480`（展览跨列大图 960），骨架占位→onLoad 显影→onError 显示"图片加载失败"占位；首屏前两张 eager 其余懒加载；浏览器核对正常显影与（删除后端存储文件模拟 404 后）失败占位不影响其他卡片
- [x] 4.2 卡片操作入口：预览（打开灯箱）、下载、重命名，网格/列表/展览三种形态布局可用；浏览器逐一点击验证

## 5. 上传弹窗

- [x] 5.1 `UploadModal`：拖拽+点选、`createObjectURL` 本地预览、名称选填（留空显示原文件名）、关闭时释放预览 URL；浏览器验证选择图片即时出预览
- [x] 5.2 本地校验（非 PNG/JPEG/WebP、>5 MiB、名称 1–80）拦截并就地提示、不发请求；提交中禁用按钮防重复；后端 413/415/400 按 `ApiError.code` 行内展示中文文案且弹窗不关闭；分别用超尺寸文件与伪装扩展名文件验证
- [x] 5.3 提交成功后关闭弹窗、提示成功、调用 `reset()` 使新图位于首位；真实上传一张 ≤5 MiB JPEG 并在三种布局确认

## 6. 重命名弹窗

- [x] 6.1 `RenameModal`：预填当前名、即时校验（1–80、禁 `/`、`\`、控制字符）不合法不发请求；成功后仅原位更新该卡片与灯箱标题、不重载列表（Network 面板确认无列表请求）
- [x] 6.2 后端 400/404 错误在弹窗内行内展示；404 时关闭后触发列表 `reset()` 移除陈旧卡片；用不存在的 id（他端删改场景可跳过实测）或代码走查+手工构造验证

## 7. 灯箱预览与下载

- [x] 7.1 `Lightbox`（原生 `<dialog>`）：大图 `width=960`、详情面板（名称、`toLocaleString("zh-CN")` 日期、格式、体积）、缩略图条点击跳转；打开卡片核对四字段与列表数据一致
- [x] 7.2 键盘 ←/→ 在已加载集合内切换（到头/尾停住）、Esc 关闭且焦点归还触发按钮；灯箱内下载与重命名入口可用；键盘逐键验证
- [x] 7.3 下载：卡片与灯箱按钮经 `imageApi.download` 保存原图，文件名取 `Content-Disposition`（含中文 `filename*` 解码），下载中禁用全部下载按钮，404 提示图片不存在并 `reset()`；下载中文名图片核对保存文件名

## 8. 集成验证

- [x] 8.1 `npm run lint && npm run build` 零错误零警告
- [x] 8.2 浏览器端到端走查全链路：登录→三布局浏览/翻页/记忆→上传→重命名→灯箱切换→下载→刷新恢复→退出后再登录无上一会话图片残留（blob 缓存已清空），逐场景对照 specs 核对

## Workflow follow-up

- 工件供用户审核后，由用户显式启动 apply 工作流实施。
- 实施与验证通过后按项目要求归档本变更。
