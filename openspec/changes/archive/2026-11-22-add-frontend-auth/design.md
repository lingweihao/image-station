# Design

## Context

- 目标工程 `image-station-frontend/` 是 Next.js 16.4.6（App Router）+ React 19.3 + Tailwind CSS 4.3 的初始脚手架，仅有默认 `app/page.tsx`，无任何业务代码。
- 后端 `image-station-backend/` 已实现 `api.md` 3.1 节的四个认证接口：JWT 无状态令牌（有效期 24h，`app.jwt.expiration=PT24H`），仅接受 `Authorization: Bearer <token>`，未配置 CORS，也未使用 Cookie 会话。
- `prototype/index.html` 的 auth 区域给出了登录/注册卡片的交互基准：双页签、密码可见性切换、提交禁用态、行内 `feedback error/success` 提示、启动时 `api.profile()` 恢复会话。
- 约束：`api.md` 约定接口与页面同源（基础路径 `/api`）；错误响应统一为 `{code, message}`，`message` 可直接展示。

动机见 proposal.md - Why；行为要求见 specs/frontend-auth/spec.md。

## Goals / Non-Goals

**Goals:**

- 建立可复用的前端会话层（令牌存取、请求封装、401 全局处理），后续图库功能直接复用。
- 按原型行为实现登录/注册/退出/会话恢复的完整闭环。
- 开发期前端与后端零 CORS 配置即可联调。

**Non-Goals:**

- 不实现图库列表、上传、重命名、预览、下载界面（后续变更）。
- 不改动后端接口、令牌签发方式或数据库。
- 不做"记住我"、令牌自动续签、多标签页会话同步；不做国际化。

## Decisions

### D1 令牌存放：localStorage + Bearer 头
登录响应中的 `token` 存入 `localStorage`（键 `image-station-token`），由统一的 `apiFetch` 封装附加 `Authorization: Bearer <token>`。
备选：Next.js Route Handler 代理并写 HttpOnly Cookie——后端只认 Bearer 头，需在前端再维护一层令牌转存，复杂度高于收益；`api.md` 明确允许"前端存储 + Bearer"。JWT 暴露于 XSS 的风险在课程项目范围内可接受，并在 Risks 中记录。

### D2 同源代理：Next.js rewrites
`next.config.ts` 增加 `rewrites`：`/api/:path*` → `${BACKEND_ORIGIN:-http://localhost:8080}/api/:path*`，前端代码一律请求相对路径 `/api/...`，满足 `api.md` 同源约定且无需后端 CORS。
备选：浏览器直连 `http://localhost:8080` 并要求后端加 CORS——改动后端且违背同源约定，不采用。

### D3 会话状态：客户端 Context + 启动引导
`app` 下新增 `AuthProvider`（client component）：
- 挂载时读取 localStorage 令牌；有令牌则 `GET /api/auth/profile` 验证，期间 `status='booting'` 渲染加载态（对应"恢复期间不闪跳"）；成功 `status='authenticated'`，401 清令牌转 `anonymous`。
- 暴露 `login/register/logout/user/status`；`logout` 先调 `POST /api/auth/logout`，无论成败都清除本地状态（对应"退出接口失败"场景）。
- `apiFetch` 收到 401 `UNAUTHORIZED` 时通过回调通知 Provider 清空会话，实现全局失效处理。
备选：NextAuth/Auth.js——后端是自定义 JWT 契约，接入适配成本高于一个约 100 行的 Context。

### D4 界面结构：单页两态，组件对照原型
- `app/page.tsx`（client）按 `status` 渲染：`booting` → 居中加载指示；`anonymous` → `<AuthCard>`；`authenticated` → 顶栏（应用名 + 用户名芯片 + 退出按钮）+ 占位内容区（"已登录，图库即将上线"）。
- `<AuthCard>` 复刻原型：登录/注册页签（`role=tablist`）、标识与密码输入（`autocomplete=username/current-password/new-password`，页签切换时更新）、密码可见性按钮、行内错误/成功提示（`role=alert`/`role=status`）、提交中禁用。
- 文案与原型一致（"欢迎回来"/"创建你的图库"/"注册成功，使用新账号登录"等），样式用 Tailwind 重写，不引入原型 CSS。

### D5 校验与错误映射
提交前本地校验按 `api.md` 5.1 规则（用户名 `/^[^\s]{2,32}$/`、邮箱格式且 ≤254、密码 6–64），失败仅行内提示不发请求。请求失败时优先展示后端 `message`；网络异常展示"请求失败，请重试"。不按 `code` 在前端另写一套文案（后端 message 已是中文可直接展示）。

### D6 模块布局
```
app/
  page.tsx            # 两态路由入口（client）
  layout.tsx          # 挂载 AuthProvider
components/AuthCard.tsx, Header.tsx
lib/api.ts            # apiFetch + auth 四个接口函数 + ApiError{status,code,message}
lib/session.ts        # localStorage 读写（image-station-token）
```
不引入状态管理库、不新增运行时依赖。

## Risks / Trade-offs

- [JWT 存 localStorage 可被 XSS 读取] → 本项目无第三方脚本注入面，表单均用 React 文本渲染转义；生产化时应改 HttpOnly Cookie 方案，已在 D1 记录备选。
- [rewrites 代理使后端故障表现为前端同源 500/超时] → `apiFetch` 对非 JSON 响应统一抛出"请求失败，请重试"，登录卡行内提示，不白屏。
- [令牌 24h 过期后仅在请求时才暴露] → 已有 D3 启动验证 + 全局 401 清会话兜底，用户体验为回到登录页。
- [Next.js 16 与训练数据存在 API 差异（AGENTS.md 已警告）] → 实现前阅读 `node_modules/next/dist/docs/` 中 rewrites 与 App Router 相关文档，以实际版本文档为准。

## Migration Plan

纯新增前端代码，无数据迁移。回滚即移除新增文件与 `next.config.ts` 的 rewrites。本地联调步骤：后端 `mvn spring-boot:run`（8080）+ 前端 `npm run dev`（3000），无需其他配置；`BACKEND_ORIGIN` 环境变量可覆盖后端地址。

## Open Questions

- 已登录占位内容区未来由图库界面替换的具体挂载点，等图库前端变更时再定，不影响本变更结构。
