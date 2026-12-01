"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from "react";

import { authApi, setUnauthorizedHandler, type User } from "@/lib/api";
import { clearBlobCache } from "@/lib/blobCache";
import { clearToken, getToken, setToken } from "@/lib/session";

export type AuthStatus = "booting" | "anonymous" | "authenticated";

interface AuthContextValue {
  status: AuthStatus;
  user: User | null;
  login: (identifier: string, password: string) => Promise<void>;
  register: (identifier: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>("booting");
  const [user, setUser] = useState<User | null>(null);

  const resetSession = useCallback(() => {
    clearToken();
    clearBlobCache();
    setUser(null);
    setStatus("anonymous");
  }, []);

  // 启动时恢复会话：有本地令牌则调用 profile 验证。
  useEffect(() => {
    let cancelled = false;
    const finish = (profile: User | null) => {
      if (cancelled) return;
      setUser(profile);
      setStatus(profile ? "authenticated" : "anonymous");
    };
    if (!getToken()) {
      void Promise.resolve().then(() => finish(null));
      return () => {
        cancelled = true;
      };
    }
    authApi
      .profile()
      .then((profile) => finish(profile))
      .catch(() => {
        // 401 时 apiFetch 已清除令牌；其他故障（如后端不可达）保留令牌，下次启动重试。
        finish(null);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  // 任意受保护请求收到 401 UNAUTHORIZED 时全局清空会话。
  useEffect(() => {
    setUnauthorizedHandler(() => {
      clearBlobCache();
      setUser(null);
      setStatus("anonymous");
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  const login = useCallback(async (identifier: string, password: string) => {
    const result = await authApi.login(identifier, password);
    setToken(result.token);
    setUser(result.user);
    setStatus("authenticated");
  }, []);

  const register = useCallback(async (identifier: string, password: string) => {
    await authApi.register(identifier, password);
  }, []);

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } catch {
      // 退出接口失败也要清理本地会话。
    }
    resetSession();
  }, [resetSession]);

  return (
    <AuthContext.Provider value={{ status, user, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth 必须在 AuthProvider 内使用");
  return context;
}
