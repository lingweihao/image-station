# Spec Delta

## ADDED Requirements

### Requirement: 获取图片内容（预览）
系统 SHALL 提供 `GET /api/images/{id}/content`：仅当前登录用户的图片可访问；`width` 选填且仅接受 `160`/`480`/`960`，命中时 SHALL 即时按比例缩放原图并以 JPEG 编码返回（`Content-Type: image/jpeg`），缺省、非白名单值或原图宽度不大于请求宽度时 SHALL 原样返回存储的原始字节（`Content-Type` 为图片 MIME）；变体 MUST NOT 落盘缓存。响应 SHALL 带 `Cache-Control: private` 与 `ETag`，`If-None-Match` 命中时 SHALL 返回 304 且无响应体。图片不存在、不属于当前用户或存储文件缺失 SHALL 返回 404 `IMAGE_NOT_FOUND`；未登录 SHALL 返回 401。

#### Scenario: 原图预览
- **WHEN** 已登录用户请求自己 JPEG 图片的内容且不带 `width`
- **THEN** 返回 200，`Content-Type` 为 `image/jpeg`，字节与存储原图完全一致

#### Scenario: 指定宽度即时缩放
- **WHEN** 请求 960 宽原图的 `?width=160`
- **THEN** 返回 200，`Content-Type` 为 `image/jpeg`，解码后宽度为 160 且宽高比与原图一致，存储目录中无新增文件

#### Scenario: 非法宽度回落原图
- **WHEN** 请求 `?width=abc` 或 `?width=320`
- **THEN** 返回 200 原图字节，不报 400

#### Scenario: 小图不放大
- **WHEN** 对宽度 160 的原图请求 `?width=480`
- **THEN** 返回 200 原图字节（不放大）

#### Scenario: WebP 原图缩放
- **WHEN** 对 WebP 原图请求 `?width=480`
- **THEN** 返回 200，`Content-Type` 为 `image/jpeg`，内容为解码后缩放再编码的合法 JPEG

#### Scenario: 协商缓存
- **WHEN** 携带上次响应的 `ETag` 作为 `If-None-Match` 再次请求
- **THEN** 返回 304，无响应体

#### Scenario: 越权与缺失
- **WHEN** 以他人图片 id、不存在 id 或元数据存在但存储文件缺失的 id 请求
- **THEN** 均返回 404 `IMAGE_NOT_FOUND`

### Requirement: 下载原图
系统 SHALL 提供 `GET /api/images/{id}/download`：返回当前登录用户图片的原始字节，`Content-Type` 为图片 MIME，`Content-Disposition: attachment` 的文件名以 `name` 为准，`name` 缺失扩展名时 SHALL 按 `type` 补 `.png`/`.jpg`/`.webp`，含非 ASCII 字符的文件名 SHALL 以 RFC 5987 `filename*=UTF-8''` 形式给出；MUST NOT 返回缩放变体。图片不存在、不属于当前用户或存储文件缺失 SHALL 返回 404 `IMAGE_NOT_FOUND`；未登录 SHALL 返回 401。

#### Scenario: 下载成功且文件名补扩展
- **WHEN** 已登录用户下载 `name` 为"峡湾之上"（无扩展名）、`type` 为 `image/jpeg` 的图片
- **THEN** 返回 200，字节与存储原图一致，`Content-Disposition` 含 `attachment` 且解码后文件名为 `峡湾之上.jpg`

#### Scenario: 已有扩展名不重复补
- **WHEN** 下载 `name` 为 `IMG_0236.png` 的图片
- **THEN** 文件名保持 `IMG_0236.png`，不因 `type` 再追加扩展

#### Scenario: 中文名可还原
- **WHEN** 下载 `name` 为中文的图片
- **THEN** 响应含 `filename*=UTF-8''` 百分号编码形式，按 RFC 5987 解码得到原名称

#### Scenario: 下载的是原图而非变体
- **WHEN** 同一图片分别请求 `content?width=160` 与 `download`
- **THEN** `download` 响应字节与存储原图一致（大于等于变体大小，且解码尺寸等于原图尺寸）

#### Scenario: 越权下载
- **WHEN** 以他人图片 id 请求下载
- **THEN** 返回 404 `IMAGE_NOT_FOUND`
