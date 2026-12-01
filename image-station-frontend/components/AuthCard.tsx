"use client";

import { useState, type FormEvent } from "react";

import { ApiError } from "@/lib/api";
import { useAuth } from "./AuthProvider";

type AuthMode = "login" | "register";

function validate(identifier: string, password: string): string | null {
  const value = identifier.trim();
  if (value.includes("@")) {
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value) || value.length > 254) {
      return "请输入有效邮箱";
    }
  } else if (!/^[^\s]{2,32}$/.test(value)) {
    return "用户名须为2—32个字符，且不能包含空格";
  }
  if (password.length < 6 || password.length > 64) {
    return "密码须为6—64字符";
  }
  return null;
}

export function AuthCard() {
  const { login, register } = useAuth();
  const [mode, setMode] = useState<AuthMode>("login");
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const switchMode = (next: AuthMode) => {
    if (busy || next === mode) return;
    setMode(next);
    setPassword("");
    setError("");
    setNotice("");
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (busy) return;
    const invalid = validate(identifier, password);
    if (invalid) {
      setError(invalid);
      return;
    }
    setError("");
    setNotice("");
    setBusy(true);
    try {
      if (mode === "register") {
        await register(identifier.trim(), password);
        setMode("login");
        setPassword("");
        setNotice("注册成功，使用新账号登录。");
      } else {
        await login(identifier.trim(), password);
      }
    } catch (reason: unknown) {
      setError(
        reason instanceof ApiError
          ? reason.message
          : "请求失败，请重试。",
      );
    } finally {
      setBusy(false);
    }
  };

  return (
    <main className="flex min-h-dvh flex-1 items-center justify-center px-4 py-10">
      <section
        aria-label="账号登录与注册"
        className="w-full max-w-sm rounded-3xl border border-black/8 bg-white p-8 shadow-[0_24px_60px_-30px_rgba(15,23,42,0.35)] dark:border-white/10 dark:bg-zinc-900"
      >
        <div className="mb-1 text-2xl">🖼️</div>
        <h1 className="text-xl font-semibold tracking-tight text-zinc-900 dark:text-zinc-50">
          {mode === "login" ? "欢迎回来" : "创建你的图库"}
        </h1>

        <div
          role="tablist"
          aria-label="账号操作"
          className="mt-5 grid grid-cols-2 gap-1 rounded-full bg-zinc-100 p-1 dark:bg-zinc-800"
        >
          {(["login", "register"] as const).map((tab) => (
            <button
              key={tab}
              type="button"
              role="tab"
              aria-selected={mode === tab}
              onClick={() => switchMode(tab)}
              className={`min-h-10 rounded-full text-sm font-medium transition-colors ${
                mode === tab
                  ? "bg-white text-zinc-900 shadow-sm dark:bg-zinc-700 dark:text-zinc-50"
                  : "text-zinc-500 hover:text-zinc-800 dark:text-zinc-400 dark:hover:text-zinc-200"
              }`}
            >
              {tab === "login" ? "登录" : "注册"}
            </button>
          ))}
        </div>

        {error && (
          <div
            role="alert"
            className="mt-4 rounded-xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-700 dark:border-red-900 dark:bg-red-950 dark:text-red-300"
          >
            {error}
          </div>
        )}
        {notice && !error && (
          <div
            role="status"
            className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-sm text-emerald-700 dark:border-emerald-900 dark:bg-emerald-950 dark:text-emerald-300"
          >
            {notice}
          </div>
        )}

        <form onSubmit={submit} className="mt-5 space-y-4" noValidate>
          <div>
            <label htmlFor="identifier" className="mb-1.5 block text-sm font-medium text-zinc-700 dark:text-zinc-300">
              用户名或邮箱
            </label>
            <input
              id="identifier"
              type="text"
              autoComplete="username"
              required
              maxLength={254}
              disabled={busy}
              value={identifier}
              onChange={(e) => setIdentifier(e.target.value)}
              placeholder="用户名或邮箱"
              className="h-11 w-full rounded-xl border border-zinc-300 bg-white px-3.5 text-sm outline-none transition-colors focus:border-blue-500 disabled:opacity-60 dark:border-zinc-700 dark:bg-zinc-900"
            />
          </div>
          <div>
            <label htmlFor="password" className="mb-1.5 block text-sm font-medium text-zinc-700 dark:text-zinc-300">
              密码
            </label>
            <div className="relative">
              <input
                id="password"
                type={showPassword ? "text" : "password"}
                autoComplete={mode === "login" ? "current-password" : "new-password"}
                required
                minLength={6}
                maxLength={64}
                disabled={busy}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                aria-describedby="password-hint"
                className="h-11 w-full rounded-xl border border-zinc-300 bg-white px-3.5 pr-11 text-sm outline-none transition-colors focus:border-blue-500 disabled:opacity-60 dark:border-zinc-700 dark:bg-zinc-900"
              />
              <button
                type="button"
                onClick={() => setShowPassword((v) => !v)}
                aria-label={showPassword ? "隐藏密码" : "显示密码"}
                className="absolute right-1.5 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-lg text-zinc-500 transition-colors hover:bg-zinc-100 dark:hover:bg-zinc-800"
              >
                {showPassword ? "🙈" : "👁"}
              </button>
            </div>
            <p id="password-hint" className="mt-1.5 text-xs text-zinc-500 dark:text-zinc-400">
              6—64个字符
            </p>
          </div>
          <button
            type="submit"
            disabled={busy}
            className="h-11 w-full rounded-xl bg-zinc-900 text-sm font-semibold text-white transition-colors hover:bg-zinc-700 disabled:opacity-60 dark:bg-zinc-50 dark:text-zinc-900 dark:hover:bg-white"
          >
            {busy ? "正在处理…" : mode === "login" ? "登录图片小站" : "注册账号"}
          </button>
        </form>
      </section>
    </main>
  );
}
