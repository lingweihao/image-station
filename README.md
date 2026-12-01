# 图片小站（image-station）

一个前后端分离的个人图片管理站点：注册登录后即可上传、浏览、重命名与下载自己的图片，数据按用户严格隔离。

## 功能特性

- **认证与会话**：用户名/邮箱注册（重名自动追加序号）、登录签发 JWT（24h）、刷新自动恢复会话、退出即清理
- **图库浏览**：三种布局——展览（无限滚动，每批 6 张）、网格 / 列表（分页，每页 6/12/24/48 可选）；布局、每页数量、浏览位置均被记忆
- **图片上传**：拖拽或点选，本地预览与校验（PNG/JPEG/WebP、≤5 MiB），服务端按文件头魔数二次识别
- **重命名**：弹窗改名、前后端双重校验（1–80 字符、禁斜杠与控制字符），成功后卡片原位更新
- **灯箱预览**：大图 + 名称/日期/格式/体积详情，键盘 ←/→ 切换、缩略图跳转、Esc 关闭
- **下载原图**：文件名自动补齐扩展名，中文名按 `filename*` 正确解码
- **异常处理**：接口 401 全局登出回登录页；加载失败保留已有内容并提供重试；图片内容失效显示失败占位

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 21 · Spring Boot · Spring Data JPA · MySQL · JWT（jjwt） |
| 前端 | Next.js（App Router）· React 19 · TypeScript · Tailwind CSS 4 |
| 工程 | OpenSpec 规格驱动开发 · 接口契约见 [api.md](api.md) |

## 目录结构

```
├── image-station-backend/    # Spring Boot 后端（REST API，:8080）
├── image-station-frontend/   # Next.js 前端（:3000，/api 代理到后端）
├── openspec/                 # 能力规格与变更归档
└── api.md                    # 后端接口文档
```

## 快速开始

### 1. 准备 MySQL

创建数据库 `image_station`（表结构由 JPA 自动维护）。

### 2. 启动后端

在 `image-station-backend/` 下新建 `.env`（参考变量名见 `application.properties`）：

```properties
DB_HOST=127.0.0.1
DB_PORT=3306
DB_USER=<你的数据库用户>
DB_PASSWORD=<密码>
DB_NAME=image_station
JWT_SECRET=<至少 32 字节的随机密钥>
STORAGE_ROOT=./data/storage
```

启动（默认端口 8080）：

```bash
./mvnw spring-boot:run        # Windows 用 mvnw.cmd
```

### 3. 启动前端

```bash
cd image-station-frontend
npm install
npm run dev                   # http://localhost:3000
```

前端通过 Next.js rewrites 将 `/api/*` 代理到后端，可用环境变量 `BACKEND_ORIGIN` 覆盖后端地址。

## API 概览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/auth/register` | 注册（用户名或邮箱） |
| POST | `/api/auth/login` | 登录，返回 `{user, token}` |
| GET / POST | `/api/auth/profile` / `/api/auth/logout` | 会话恢复 / 退出 |
| GET | `/api/images?page&size` | 分页列表（`uploadTime` 倒序） |
| POST | `/api/images` | 上传图片（multipart） |
| PATCH | `/api/images/{id}` | 重命名 |
| GET | `/api/images/{id}/content?width=160|480|960` | 图片内容（缩放档） |
| GET | `/api/images/{id}/download` | 下载原图 |

统一错误体 `{"code","message"}`；未登录 401，越权/不存在一律 404。详见 [api.md](api.md)。

## 质量保障

- 后端：JUnit 集成测试（认证全流程、存储、校验、错误处理）
- 前端：ESLint + 生产构建零告警；核心流程经浏览器端到端走查
- 规格：`openspec/specs/` 下四个能力（user-auth、image-management、frontend-auth、frontend-image-management）的可测试行为契约
