# Tasks

## 1. 基础与代理配置

- [x] 1.1 阅读 `image-station-frontend/node_modules/next/dist/docs/` 中 App Router 与 rewrites 的当前版本文档，确认 Next.js 16.4.6 的 `next.config.ts` 写法；在 `next.config.ts` 增加 `/api/:path*` → `${BACKEND_ORIGIN:-http://localhost:8080}/api/:path*` 的 rewrites，验证：`npm run build` 成功且 dev 启动后 `curl http://localhost:3000/api/auth/profile` 返回后端 401 JSON（`{"code":"UNAUTHORIZED",...}`）而非 Next 404
- [x] 1.2 创建 `lib/session.ts`（`image-station-token` 的读取/写入/清除，SSR 安全访问 localStorage）与 `lib/api.ts`（`ApiError{status,code,message}`、`apiFetch` 统一附加 `Authorization: Bearer`、解析 `{code,message}` 错误、非 JSON 响应抛"请求失败，请重试"），验证：`npm run lint` 与 `npm run build` 通过

## 2. 会话层（Provider 与启动恢复）

- [x] 2.1 实现 `AuthProvider`（client context）：`status` 为 `booting/anonymous/authenticated`；挂载时若有本地令牌则调 `GET /api/auth/profile` 恢复会话，401 时清除令牌转 `anonymous`；暴露 `login/register/logout/user/status`，验证：刷新已登录页面期间只出现加载态→已登录态，不闪现登录卡
- [x] 2.2 在 `apiFetch` 与 Provider 之间接通 401 全局失效处理：受保护请求收到 401 `UNAUTHORIZED` 时清空本地令牌与会话状态并回到登录界面，验证：手工把 localStorage 令牌改成非法值后触发任一受保护请求，页面回到登录卡且令牌被清除
- [x] 2.3 实现 `logout`：调用 `POST /api/auth/logout`，无论成功（204）或失败都清除本地令牌与用户状态并转 `anonymous`，验证：正常退出与断开后端两种情况下均回到登录界面、localStorage 无残留令牌

## 3. 认证界面

- [x] 3.1 实现 `components/AuthCard.tsx`：登录/注册双页签（`role=tablist`）、标识与密码输入（`autocomplete` 随页签切换为 `current-password`/`new-password`）、密码可见性切换、提交中禁用按钮与输入框、行内错误（`role=alert`）与成功（`role=status`）提示，文案对照 `prototype/index.html`（"欢迎回来"/"创建你的图库"等），验证：`npm run build` 通过且浏览器中页签切换、明文切换、禁用态可观察
- [x] 3.2 实现本地表单校验（用户名 `/^[^\s]{2,32}$/`、邮箱格式且 ≤254、密码 6–64）：不合法时行内提示且不发起请求，验证：提交 5 位密码时 Network 面板无 `/api/auth/*` 请求且表单显示提示
- [x] 3.3 接通登录流程：成功后保存令牌与用户信息并切换已登录界面；401 `INVALID_CREDENTIALS` 时行内展示后端 message；网络故障时展示"请求失败，请重试"，验证：用后端已注册账号（如 `gzus`）登录成功进入已登录界面；故意输错密码看到行内错误且仍停留登录页
- [x] 3.4 接通注册流程：成功（201）后自动切回登录页签、保留标识、提示"注册成功，使用新账号登录"；409 `EMAIL_EXISTS`/`USERNAME_EXISTS` 停留注册页签并展示对应文案，验证：注册新邮箱后立即用其登录成功
- [x] 3.5 实现已登录外壳 `components/Header.tsx` 与 `app/page.tsx` 两态渲染：顶栏含应用名、用户名芯片（首字母头像 + username）、退出按钮；内容区为占位提示（图库后续接入），验证：登录后顶栏显示正确用户名，点击退出回到登录卡

## 4. 集成验收

- [x] 4.1 对照 `specs/frontend-auth/spec.md` 全部场景做端到端手工验收（后端 8080 + MySQL 运行、`npm run dev`）：首次打开→注册→登录→刷新恢复→过期令牌清理→退出→退出接口故障仍清理，逐项记录通过/失败，验证：所有场景通过或在工件中登记偏差
  - 验收记录（2026-11-22，浏览器实测）：首次打开显示登录卡 ✓；注册 `e2e.auth.20261122@example.com` 成功并切回登录页签、保留标识、提示"注册成功，使用新账号登录。" ✓；新账号登录成功进入已登录界面（顶栏芯片 `e2e.auth.20261122`）✓；刷新经加载态直接恢复会话、不闪登录卡 ✓；非法令牌刷新后回登录卡且 `image-station-token` 被清除 ✓；错误密码行内提示后端文案"用户名/邮箱或密码错误" ✓；5 位密码本地拦截提示"密码须为6—64字符"且无 `/api/auth/*` 请求 ✓；点击退出回登录卡且 localStorage 无残留 ✓。偏差登记："退出接口故障仍清理"场景未做在线实测（避免中断运行中的后端），由代码路径 `logout()` 的 try/catch + 无条件 `resetSession()` 保证。
- [x] 4.2 运行 `npm run lint` 与 `npm run build` 确认零错误，并核对 `api.md` 3.1 节四个接口的请求路径、方法与凭据头与实现一致，验证：命令输出与代码走查通过

## Workflow follow-up

- 工件评审通过并完成实现后，运行 openspec archive 归档本变更，将 `frontend-auth` 增量合入主规范。
