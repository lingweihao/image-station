import { clearToken, getToken } from "./session";
import { clearBlobCache, getCachedBlobUrl, putCachedBlobUrl } from "./blobCache";

export interface User {
  id: number;
  username: string;
  email: string;
  createdAt: string;
}

export interface Image {
  id: number;
  name: string;
  size: number;
  type: string;
  uploadTime: string;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  currentPage: number;
  size: number;
}

export interface LoginResult {
  user: User;
  token: string;
}

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    public readonly code: string,
    message: string,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

let unauthorizedHandler: (() => void) | null = null;

/** 注册全局 401 UNAUTHORIZED 处理回调（由 AuthProvider 挂载时设置）。 */
export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

interface RequestOptions {
  method?: "GET" | "POST" | "PATCH";
  body?: unknown;
  /** multipart 上传：浏览器自动带 boundary，不手动设 Content-Type。 */
  formData?: FormData;
  /** 注册/登录等公开接口不携带令牌，其 401 也不触发全局登出。 */
  attachToken?: boolean;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = "GET", body, formData, attachToken = true } = options;
  const headers = new Headers();
  const token = attachToken ? getToken() : null;
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (body !== undefined && formData === undefined) {
    headers.set("Content-Type", "application/json");
  }

  let response: Response;
  try {
    response = await fetch(`/api${path}`, {
      method,
      headers,
      body: formData ?? (body === undefined ? undefined : JSON.stringify(body)),
    });
  } catch {
    throw new ApiError(0, "NETWORK_ERROR", "请求失败，请重试");
  }

  if (response.status === 204) return undefined as T;

  let data: unknown = null;
  const contentType = response.headers.get("content-type") ?? "";
  if (contentType.includes("application/json")) {
    try {
      data = await response.json();
    } catch {
      data = null;
    }
  }

  const record = (typeof data === "object" && data !== null ? data : {}) as Partial<{
    code: string;
    message: string;
  }>;

  if (!response.ok) {
    const code = record.code ?? "HTTP_ERROR";
    const message = record.message ?? "请求失败，请重试";
    if (attachToken && response.status === 401 && code === "UNAUTHORIZED") {
      clearToken();
      clearBlobCache();
      unauthorizedHandler?.();
    }
    throw new ApiError(response.status, code, message);
  }

  if (data === null) throw new ApiError(response.status, "INVALID_RESPONSE", "请求失败，请重试");
  return data as T;
}

export const authApi = {
  register(identifier: string, password: string): Promise<User> {
    return request<User>("/auth/register", {
      method: "POST",
      body: { identifier, password },
      attachToken: false,
    });
  },
  login(identifier: string, password: string): Promise<LoginResult> {
    return request<LoginResult>("/auth/login", {
      method: "POST",
      body: { identifier, password },
      attachToken: false,
    });
  },
  profile(): Promise<User> {
    return request<User>("/auth/profile");
  },
  logout(): Promise<void> {
    return request<void>("/auth/logout", { method: "POST" });
  },
};

/** 二进制接口：带 Bearer 取回 Blob；401 走与 JSON 请求相同的全局登出路径。 */
async function requestBlob(path: string): Promise<{ blob: Blob; headers: Headers }> {
  const headers = new Headers();
  const token = getToken();
  if (token) headers.set("Authorization", `Bearer ${token}`);

  let response: Response;
  try {
    response = await fetch(`/api${path}`, { headers });
  } catch {
    throw new ApiError(0, "NETWORK_ERROR", "请求失败，请重试");
  }

  if (!response.ok) {
    let code = "HTTP_ERROR";
    let message = "请求失败，请重试";
    try {
      const data: unknown = await response.json();
      const record = (typeof data === "object" && data !== null ? data : {}) as Partial<{
        code: string;
        message: string;
      }>;
      code = record.code ?? code;
      message = record.message ?? message;
    } catch {
      // 非 JSON 错误体，使用默认文案。
    }
    if (response.status === 401 && code === "UNAUTHORIZED") {
      clearToken();
      clearBlobCache();
      unauthorizedHandler?.();
    }
    throw new ApiError(response.status, code, message);
  }

  return { blob: await response.blob(), headers: response.headers };
}

/** 解析 Content-Disposition 的 filename*（RFC 5987）或 filename，失败回落 fallback。 */
function parseFilename(disposition: string | null, fallback: string): string {
  if (disposition) {
    const extended = /filename\*\s*=\s*(?:[\w-]+'')?([^;]+)/i.exec(disposition);
    if (extended) {
      try {
        const decoded = decodeURIComponent(extended[1].trim().replace(/^"|"$/g, ""));
        if (decoded) return decoded;
      } catch {
        // 非法百分号编码，继续尝试 filename。
      }
    }
    const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(disposition);
    if (plain) {
      const value = plain[1].trim();
      if (value) return value;
    }
  }
  return fallback;
}

const EXT_BY_TYPE: Record<string, string> = {
  "image/png": "png",
  "image/jpeg": "jpg",
  "image/webp": "webp",
};

function fallbackFilename(name: string, type: string): string {
  if (/\.[A-Za-z0-9]+$/.test(name)) return name;
  return `${name}.${EXT_BY_TYPE[type] ?? "bin"}`;
}

export const imageApi = {
  list(page: number, size: number): Promise<Page<Image>> {
    return request<Page<Image>>(`/images?page=${page}&size=${size}`);
  },
  rename(id: number, name: string): Promise<Image> {
    return request<Image>(`/images/${id}`, { method: "PATCH", body: { name } });
  },
  upload(file: File, name?: string): Promise<Image> {
    const form = new FormData();
    form.set("file", file);
    const trimmed = name?.trim();
    if (trimmed) form.set("name", trimmed);
    return request<Image>("/images", { method: "POST", formData: form });
  },
  /** 经 blob 缓存取图片内容 Object URL；width 缺省为原图。 */
  contentUrl(id: number, width?: 160 | 480 | 960): Promise<string> {
    const key = `image-${id}-${width ?? "orig"}`;
    const cached = getCachedBlobUrl(key);
    if (cached) return Promise.resolve(cached);
    const query = width === undefined ? "" : `?width=${width}`;
    return requestBlob(`/images/${id}/content${query}`).then(({ blob }) =>
      putCachedBlobUrl(key, blob),
    );
  },
  async download(id: number, name: string, type: string): Promise<{ blob: Blob; filename: string }> {
    const { blob, headers } = await requestBlob(`/images/${id}/download`);
    return {
      blob,
      filename: parseFilename(headers.get("content-disposition"), fallbackFilename(name, type)),
    };
  },
};
