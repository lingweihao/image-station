# Spec Delta

## ADDED Requirements

### Requirement: 分页获取图片列表
系统 SHALL 提供 `GET /api/images`：仅返回当前登录用户的图片，按 `uploadTime` 倒序、同一时刻按 `id` 倒序；query 参数 `page` 为 ≥1 的整数（缺省 1）、`size` 为 1–50 的整数（缺省 12），越界或非整数 SHALL 返回 400 `VALIDATION_ERROR`；成功 SHALL 返回 200 与分页信封 `content`（`ImageResponse` 数组）、`totalElements`、`totalPages`、`currentPage`、`size`，其中 `currentPage` 等于请求页码、`totalPages` 按 `size` 向上取整；页码超出总页数时 `content` SHALL 为空数组且其余字段仍正确。未登录 SHALL 返回 401。

#### Scenario: 首页默认分页
- **WHEN** 拥有 20 张图片的用户请求 `GET /api/images`（不带参数）
- **THEN** 返回 200，`content` 含前 12 张（最新上传在前），`totalElements` 为 20、`totalPages` 为 2、`currentPage` 为 1、`size` 为 12

#### Scenario: 排序规则
- **WHEN** 用户图片中存在上传时间相同的多张
- **THEN** 相同 `uploadTime` 的图片按 `id` 倒序相邻排列，整体按 `uploadTime` 倒序

#### Scenario: 展览模式小页取数
- **WHEN** 请求 `page=2&size=6`
- **THEN** 返回第 7–12 新的图片，`currentPage` 为 2、`size` 为 6

#### Scenario: 参数越界
- **WHEN** 请求 `page=0` 或 `size=51` 或 `size=abc`
- **THEN** 返回 400 `VALIDATION_ERROR`，`message` 可直接展示

#### Scenario: 页码超出总页数
- **WHEN** 用户共 5 张图片而请求 `page=9&size=12`
- **THEN** 返回 200，`content` 为空数组，`totalElements` 为 5、`totalPages` 为 1

#### Scenario: 用户隔离
- **WHEN** 用户 A 请求列表，而用户 B 拥有更多图片
- **THEN** A 的响应只含 A 自己的图片与计数，不含任何他人数据

#### Scenario: 空图库
- **WHEN** 新注册用户请求列表
- **THEN** 返回 200，`content` 为空数组、`totalElements` 为 0、`totalPages` 为 0

### Requirement: 获取图片详情
系统 SHALL 提供 `GET /api/images/{id}`：目标图片存在且属于当前登录用户时返回 200 与 `ImageResponse`；不存在或属于他人时 SHALL 返回 404 `IMAGE_NOT_FOUND`，不通过状态码差异暴露资源存在性。未登录 SHALL 返回 401。

#### Scenario: 详情成功
- **WHEN** 用户以自己某张图片的 `id` 请求详情
- **THEN** 返回 200，响应恰含 `id`/`name`/`size`/`type`/`uploadTime` 五字段且与库中一致

#### Scenario: 他人图片详情
- **WHEN** 以属于其他用户的图片 `id` 请求
- **THEN** 返回 404 `IMAGE_NOT_FOUND`

#### Scenario: 不存在的图片
- **WHEN** 以不存在的 `id` 请求
- **THEN** 返回 404 `IMAGE_NOT_FOUND`
