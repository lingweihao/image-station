# Proposal

## Why

后端认证接口（注册、登录、当前用户、退出）已按 `user-auth` 规范实现完毕，但 `image-station-frontend/` 仍是 Next.js 默认脚手架页面，用户无法在 Web 端登录图片小站。需要为前端建立认证会话层与登录/注册界面，作为后续图库功能接入的前提。

## What Changes

- 在 `image-station-frontend/`（Next.js 16 App Router + React 19 + Tailwind 4）新增认证界面：登录/注册双页签卡片，布局与交互参考 `prototype/index.html` 的 auth 区域（页签切换、密码可见性切换、提交中禁用、行内错误提示）。
- 新增前端会话层：登录成功后保存后端签发的 JWT（`Authorization: Bearer <token>` 方式携带凭据），应用刷新后通过 `GET /api/auth/profile` 恢复会话，退出时调用 `POST /api/auth/logout` 并清空本地会话。
- 新增统一的 API 请求封装：按 `api.md` 契约调用 `/api/auth/*`，解析 `{code, message}` 错误响应；任意受保护请求收到 401 时立即清空会话并回到登录页。
- 新增开发期同源代理：通过 Next.js rewrites 将 `/api/*` 转发到 Spring Boot 后端，满足 `api.md` "与前端的页面同源" 的约定并规避浏览器跨域限制。
- 登录成功/未登录时切换页面状态：未登录显示登录卡，已登录显示顶栏账号芯片（用户名 + 退出按钮）与占位内容区；图库业务界面不在本次范围。
- 不修改后端与 `user-auth` 规范的任何要求。

## Capabilities

### New Capabilities

- `frontend-auth`: 图片小站 Web 前端的认证会话能力——注册、登录、凭据携带、刷新恢复会话、退出清理、登录失败的界面反馈。

### Modified Capabilities

（无。后端 `user-auth` 与 `image-management` 的需求均不变，本变更只新增前端行为。）

## Impact

- 受影响代码：`image-station-frontend/app/`（页面与组件）、`image-station-frontend/next.config.ts`（rewrites 代理）、新增 `lib/` 会话与 API 封装模块。
- 依赖的既有接口：`POST /api/auth/register`、`POST /api/auth/login`、`GET /api/auth/profile`、`POST /api/auth/logout`（见 `api.md` 3.1 节，后端已实现）。
- 新增配置：后端基址环境变量（默认 `http://localhost:8080`），令牌本地存储键。
- 不影响：后端代码与数据库、`prototype/`、既有 OpenSpec 主规范。
