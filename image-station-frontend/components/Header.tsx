"use client";

import { useState } from "react";

import { useAuth } from "./AuthProvider";

export function Header() {
  const { user, logout } = useAuth();
  const [busy, setBusy] = useState(false);
  if (!user) return null;

  const handleLogout = async () => {
    setBusy(true);
    try {
      await logout();
    } finally {
      setBusy(false);
    }
  };

  return (
    <header className="sticky top-0 z-10 border-b border-black/8 bg-white/80 backdrop-blur dark:border-white/10 dark:bg-zinc-950/80">
      <div className="mx-auto flex h-16 w-full max-w-5xl items-center justify-between px-4">
        <span className="text-lg font-semibold tracking-tight text-zinc-900 dark:text-zinc-50">
          图片小站
        </span>
        <div className="flex items-center gap-3">
          <span
            title={user.username}
            className="flex items-center gap-2 rounded-full bg-zinc-100 py-1.5 pl-1.5 pr-3.5 text-sm text-zinc-800 dark:bg-zinc-800 dark:text-zinc-100"
          >
            <span className="flex h-7 w-7 items-center justify-center rounded-full bg-blue-600 text-xs font-bold text-white">
              {user.username[0]?.toUpperCase()}
            </span>
            <span className="max-w-40 truncate">{user.username}</span>
          </span>
          <button
            type="button"
            onClick={handleLogout}
            disabled={busy}
            aria-label="退出登录"
            title="退出登录"
            className="flex h-10 min-w-10 items-center justify-center rounded-xl border border-zinc-300 px-3 text-sm text-zinc-600 transition-colors hover:bg-zinc-100 disabled:opacity-60 dark:border-zinc-700 dark:text-zinc-300 dark:hover:bg-zinc-800"
          >
            {busy ? "…" : "退出"}
          </button>
        </div>
      </div>
    </header>
  );
}
