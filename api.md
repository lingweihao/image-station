# 图片小站 · 后端接口文档

> 依据：[prototype/index.html](prototype/index.html)（纯 HTML 原型，`api` 对象用内存数据模拟服务端）
> 说明：原型中没有真实后端，本文按原型行为推导接口契约，供后续全栈开发使用。当前阶段不编写业务代码。

## 一、通用约定

| 项目 | 约定 |
| --- | --- |
| 基础路径 | `/api`，与前端的页面同源 |
| 数据格式 | JSON 请求/响应统一 `Content-Type: application/json; charset=utf-8`；上传为 `multipart/form-data`；下载/图片内容为二进制流 |
| 认证方式 | `Authorization: Bearer <token>`。注册、登录之外的所有接口都需要登录 |
| 认证失败 | 返回 401，前端立即清空会话并回到登录页 |
| 时间格式 | UTC ISO 8601，如 `2026-10-23T10:00:17.000Z`；由前端按 zh-CN 本地化显示 |
| 分页参数 | `page` 从 1 开始；`size` 为 1–50 的整数 |
| 列表排序 | `uploadTime` 倒序；同一时刻按 `id` 倒序 |
| 用户隔离 | 所有图片接口只操作当前登录用户的数据；访问他人图片统一返回 404，不暴露资源是否存在 |
| 错误响应 | HTTP 状态码 + `{"code":"...","message":"..."}`，`message` 可直接展示给用户 |

## 二、功能模块总览

| 模块 | 用户可见功能 | 后端接口 |
| --- | --- | --- |
| 认证与会话 | 注册、登录、退出登录、刷新后恢复会话、顶栏显示当前账号 | 4 个 |
| 图库浏览 | 展览模式无限滚动、网格/列表分页、每页数量切换、刷新、照片总数与区间文案 | 1 个（列表） |
| 图片上传 | 拖拽/点选图片、本地预览、选填名称、上传后回到图库首位 | 1 个 |
| 图片重命名 | 弹窗改名、即时校验、保存后原位更新卡片标题 | 1 个 |
| 图片预览 | 灯箱查看大图、左右切图、缩略图导航、查看名称/日期/格式/体积 | 1 个（图片内容） |
| 图片下载 | 灯箱与卡片下载原图，文件名自动补扩展名 | 1 个 |
| 外观与动效（纯前端） | 主题、动效强度、鼠标响应、点线背景、讲解标注、布局记忆 | 0 个 |
| 装饰与交互（纯前端） | 点线背景 canvas、骨架屏、图片显影动画、懒加载、立体展台 | 0 个 |

> 原型页面没有“删除图片”入口，`api` 也没有删除方法，因此本文不设计删除接口。

## 三、接口明细

### 3.1 认证与会话

| 接口功能 | 请求方法 | 路径 | 参数 | 返回结果 |
| --- | --- | --- | --- | --- |
| 注册账号 | POST | `/api/auth/register` | Body：`identifier`（用户名或邮箱，必填）、`password`（6–64 字符，必填） | 201，`User` 对象（`id`、`username`、`email`、`createdAt`） |
| 登录 | POST | `/api/auth/login` | Body：`identifier`（用户名或邮箱，必填）、`password`（必填） | 200，`{"user": User, "token": "..."}`；原型只返回 `user`，后端需签发 token |
| 退出登录 | POST | `/api/auth/logout` | 无 Body，需 Bearer Token | 204，无响应体；原型返回 `null` |
| 获取当前账号 | GET | `/api/auth/profile` | 无（身份取自 Token） | 200，`User` 对象；未登录/会话失效返回 401 |

补充说明：

- `identifier` 不区分大小写，服务端统一转小写后匹配；含 `@` 按邮箱校验，否则按用户名校验。
- 注册时若以邮箱注册，`username` 取邮箱前缀（仅保留字母、数字、下划线、点、连字符，截断 24 字符），重名时自动追加 `2`、`3`…；邮箱注册后 `email` 有值，用户名注册后 `email` 为空字符串。
- 重复邮箱返回 409 `EMAIL_EXISTS`，重复用户名返回 409 `USERNAME_EXISTS`。
- 原型登录态只存在内存中，刷新即丢失；后端实现应持久化令牌（HttpOnly Cookie 或前端存储 + Bearer）。

### 3.2 图库列表

| 接口功能 | 请求方法 | 路径 | 参数 | 返回结果 |
| --- | --- | --- | --- | --- |
| 分页获取当前用户图片 | GET | `/api/images` | Query：`page`（整数 ≥1，默认 1）、`size`（整数 1–50，前端默认：网格/列表 12、展览 6） | 200，分页对象：`content`（`Image[]`）、`totalElements`、`totalPages`、`currentPage`、`size` |

补充说明：

- 展览模式每次取 6 张做无限滚动；网格/列表模式共用同一页码与每页数量（可选 6/12/24/48，默认 12）。
- 原型请求失败时会保留已加载内容并给出重试入口；401 直接登出。
- 若页码超过总页数，前端会回退请求最后一页；后端也可直接返回空 `content`。

### 3.3 图片上传

| 接口功能 | 请求方法 | 路径 | 参数 | 返回结果 |
| --- | --- | --- | --- | --- |
| 上传图片 | POST | `/api/images` | `multipart/form-data`：`file`（必填，PNG/JPEG/WebP，非空且 ≤ 5 MiB）、`name`（选填，1–80 字符，留空用原文件名） | 201，`Image` 对象（`id`、`name`、`size`、`type`、`uploadTime`） |

补充说明：

- 文件类型按文件头魔数识别，不信任扩展名：PNG `89 50 4E 47`、JPEG `FF D8 FF`、WebP `RIFF....WEBP`。
- 超过 5 MiB 返回 413 `FILE_TOO_LARGE`；无法识别类型返回 415 `UNSUPPORTED_MEDIA_TYPE`；空文件或名称非法返回 400 `VALIDATION_ERROR`。
- 上传成功后前端重置两套列表缓存、回到第一页/顶部；如对接真实后端，建议响应中带新图片的 `id` 与 `uploadTime`。

### 3.4 图片重命名

| 接口功能 | 请求方法 | 路径 | 参数 | 返回结果 |
| --- | --- | --- | --- | --- |
| 修改图片名称 | PATCH | `/api/images/{id}` | Path：`id`（图片 ID）；Body：`name`（必填，1–80 字符，禁止 `/`、`\` 与控制字符） | 200，更新后的 `Image` 对象 |

补充说明：

- 图片不存在或不属于当前用户时返回 404 `IMAGE_NOT_FOUND`。
- 前端弹窗与数据层各校验一次，后端仍需做最终校验（400 `VALIDATION_ERROR`）。
- 成功后前端只原位更新卡片与预览标题，不重新请求列表。

### 3.5 图片下载

| 接口功能 | 请求方法 | 路径 | 参数 | 返回结果 |
| --- | --- | --- | --- | --- |
| 下载原图 | GET | `/api/images/{id}/download` | Path：`id`（图片 ID） | 200，二进制文件流；`Content-Type` 为图片 MIME；`Content-Disposition: attachment; filename="..."` |

补充说明：

- 下载文件名以 `name` 为准，缺失扩展名时按类型补 `.png` / `.jpg` / `.webp`。
- 图片不存在或不属于当前用户时返回 404 `IMAGE_NOT_FOUND`；未登录返回 401。
- 原型中演示图片只能下载 canvas 生成的占位 JPEG（`file://` 下 `<a download>` 会被浏览器忽略），上传的图片可下载真实字节；后端应统一返回原始文件流。

### 3.6 图片内容 / 预览

| 接口功能 | 请求方法 | 路径 | 参数 | 返回结果 |
| --- | --- | --- | --- | --- |
| 获取图片内容 | GET | `/api/images/{id}/content` | Path：`id`；Query：`width`（选填，160 / 480 / 960，缺省返回原图） | 200，图片二进制流（建议 WebP/JPEG）；可带 `Cache-Control`、`ETag` |

补充说明：

- 原型卡片使用本地 `gallery/photo-N-160/480/960.webp` 三档图，上传图片使用 `URL.createObjectURL`，未走网络；后端需提供该接口供 `<picture>` / 灯箱使用。
- 需要登录；也可改为短期签名 URL（如 `?token=...`），但须保持“仅本人可访问”的隔离规则。
- 详情面板展示名称、上传日期、格式、体积，均来自列表接口的 `Image` 字段，无需额外接口。

## 四、数据结构

### 4.1 User

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | integer | 用户 ID |
| `username` | string | 显示名，2–32 字符 |
| `email` | string | 邮箱；用户名注册时为空字符串 |
| `createdAt` | string | 注册时间，ISO 8601 |

### 4.2 Image

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | integer | 图片 ID，全局递增 |
| `name` | string | 显示名称，通常含扩展名，1–80 字符 |
| `size` | integer | 字节数 |
| `type` | string | MIME：`image/png`、`image/jpeg`、`image/webp` |
| `uploadTime` | string | 上传时间，ISO 8601 |

```json
{
  "id": 10,
  "name": "峡湾之上.jpg",
  "size": 250730,
  "type": "image/jpeg",
  "uploadTime": "2026-10-23T10:00:17.000Z"
}
```

> 原型 `publicImage` 仍会带出 `userId`；后端响应建议不返回该字段，归属关系由服务端从 Token 解析。

### 4.3 分页对象

```json
{
  "content": [],
  "totalElements": 24,
  "totalPages": 4,
  "currentPage": 1,
  "size": 6
}
```

### 4.4 错误对象

```json
{ "code": "VALIDATION_ERROR", "message": "图片名称须为1—80字符，不能包含斜杠或控制字符" }
```

## 五、校验规则与错误码

### 5.1 参数校验

| 参数 | 规则 |
| --- | --- |
| `identifier`（用户名） | 2–32 个字符，不能包含空白 |
| `identifier`（邮箱） | 符合邮箱格式，长度 ≤ 254 |
| `password` | 6–64 个字符 |
| `name`（图片名） | 去除首尾空白后 1–80 个字符，禁止 `/`、`\` 及控制字符（`\x00-\x1f`、`\x7f`） |
| `file` | 非空，≤ 5 MiB，仅 PNG/JPEG/WebP（按魔数识别） |
| `page` / `size` | `page`≥1；`size` 为 1–50 整数 |

### 5.2 错误码

| HTTP | code | 触发场景 | 前端行为 |
| --- | --- | --- | --- |
| 400 | `VALIDATION_ERROR` | 参数格式/范围不合法 | 表单或弹窗内展示错误文案 |
| 401 | `UNAUTHORIZED` | 未登录、Token 缺失或失效 | 清空会话，回到登录页 |
| 401 | `INVALID_CREDENTIALS` | 登录时用户名/邮箱/密码错误 | 登录卡片内提示 |
| 404 | `IMAGE_NOT_FOUND` | 图片不存在或不属于当前用户 | 弹窗/页面提示 |
| 409 | `EMAIL_EXISTS` | 注册邮箱已存在 | 提示直接登录 |
| 409 | `USERNAME_EXISTS` | 注册用户名已存在 | 提示直接登录 |
| 413 | `FILE_TOO_LARGE` | 上传文件超过 5 MiB | 上传弹窗提示 |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | 文件不是 PNG/JPEG/WebP | 上传弹窗提示 |

## 六、前端调用与接口映射

| 原型方法 | 触发位置 | 对应后端接口 |
| --- | --- | --- |
| `api.profile()` | 应用启动时恢复会话 | `GET /api/auth/profile` |
| `api.register()` | 登录卡“注册”页签提交 | `POST /api/auth/register` |
| `api.login()` | 登录卡“登录”页签提交 | `POST /api/auth/login` |
| `api.logout()` | 顶栏退出按钮 | `POST /api/auth/logout` |
| `api.list()` | 首次加载、刷新、翻页、无限滚动 | `GET /api/images` |
| `api.upload()` | 上传图片弹窗提交 | `POST /api/images` |
| `api.rename()` | 更改图片名称弹窗提交 | `PATCH /api/images/{id}` |
| `api.download()` | 卡片/灯箱下载按钮 | `GET /api/images/{id}/download` |
| `api.preview()` | 卡片与灯箱渲染图片 | `GET /api/images/{id}/content` |

## 七、纯前端模块（无后端接口）

| 模块 | 实现方式 | 本地存储键 |
| --- | --- | --- |
| 主题（浅色/深色/跟随系统） | CSS 变量 + `data-theme` | `image-light-theme` |
| 动效强度 | `data-motion`（full/reduced/off） | `image-light-motion-level` |
| 鼠标响应（点线背景交互） | `store.particles` 开关 + 重绘背景 | `image-light-particles` |
| 点线背景 | `data-texture` + canvas 绘制 | `image-light-texture` |
| 布局记忆（展览/网格/列表） | `UI.view` + 三套滚动位置 | `image-light-layout` |
| 讲解标注开关 | `data-notes` + 标注层 | `image-light-notes` |
| 图片加载 | `<picture>` + `srcset` 160/480/960、懒加载、`decode()` 显影动画 | 无 |
| 无限滚动 / 分页交互 | `IntersectionObserver` / 页码状态 | 无 |
| 上传本地预览 | `URL.createObjectURL` | 无 |
| 立体展台、骨架屏、Toast、灯箱 | CSS / 原生 `dialog` | 无 |

## 八、原型与后端实现的差异提示

1. **无删除、无搜索/标签/收藏**：原型只有认证、列表、上传、重命名、预览、下载六类数据操作，后续扩展需另行定义接口。
2. **演示数据**：`STOCK` 中的 Unsplash/Picsum 图片与 `gallery/` 本地占位图仅用于原型；真实后端应保存上传文件并返回真实 `size`、`type`、`uploadTime`。
3. **令牌**：原型 Token 是内存中的用户 ID，刷新即失效；后端应签发正式 Token（建议 HttpOnly Cookie 或 `Authorization: Bearer`），并处理过期与登出失效。
4. **下载文件名**：前端会在名称缺少扩展名时自动补齐，后端返回 `Content-Disposition` 时也应按同样的规则生成。
5. **用户隔离**：列表与单图操作都按当前用户过滤；对他人资源一律 404，避免通过状态码探测资源存在性。
6. **错误文案**：前端直接把 `message` 展示给用户，后端返回的中文文案应与上表校验规则保持一致，或由前端按 `code` 统一映射。
