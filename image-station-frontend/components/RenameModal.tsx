"use client";

import { useEffect, useRef, useState } from "react";

import { ApiError, imageApi, type Image } from "@/lib/api";

const CONTROL_CHARS = /[\x00-\x1f\x7f]/;

interface RenameModalProps {
  image: Image;
  onClose: () => void;
  onRenamed: (image: Image) => void;
  /** 后端 404（图片已不存在）时，关闭弹窗后由父级刷新列表。 */
  onStale: () => void;
}

export function RenameModal({ image, onClose, onRenamed, onStale }: RenameModalProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const staleRef = useRef(false);
  const [name, setName] = useState(image.name);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (dialog && !dialog.open) dialog.showModal();
  }, []);

  const close = () => {
    dialogRef.current?.close();
  };

  const validate = (): string | null => {
    const trimmed = name.trim();
    if (trimmed.length < 1 || trimmed.length > 80) return "图片名称须为 1–80 个字符";
    if (trimmed.includes("/") || trimmed.includes("\\")) {
      return "图片名称不能包含斜杠";
    }
    if (CONTROL_CHARS.test(trimmed)) return "图片名称不能包含控制字符";
    return null;
  };

  const handleSubmit = async () => {
    const localError = validate();
    if (localError) {
      setError(localError);
      return;
    }
    setError(null);
    setSubmitting(true);
    try {
      const updated = await imageApi.rename(image.id, name.trim());
      onRenamed(updated);
      close();
    } catch (e) {
      setSubmitting(false);
      if (e instanceof ApiError && e.code === "IMAGE_NOT_FOUND") {
        staleRef.current = true;
        setError("图片不存在，可能已被删除");
      } else {
        setError(e instanceof ApiError ? e.message : "重命名失败，请重试");
      }
    }
  };

  return (
    <dialog
      ref={dialogRef}
      onClose={() => {
        if (staleRef.current) onStale();
        onClose();
      }}
      className="w-full max-w-sm rounded-2xl border border-zinc-200 bg-white p-0 shadow-xl backdrop:bg-black/50 dark:border-zinc-700 dark:bg-zinc-900"
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          void handleSubmit();
        }}
        className="flex flex-col gap-4 p-5"
      >
        <h2 className="text-lg font-semibold text-zinc-900 dark:text-zinc-50">更改图片名称</h2>

        <input
          type="text"
          value={name}
          onChange={(e) => {
            setName(e.target.value);
            if (error && !validate()) setError(null);
          }}
          maxLength={80}
          autoFocus
          aria-label="图片名称"
          className="rounded-lg border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900 outline-none focus:border-blue-500 dark:border-zinc-700 dark:bg-zinc-800 dark:text-zinc-50"
        />

        {error && (
          <p role="alert" className="text-sm text-red-600 dark:text-red-400">
            {error}
          </p>
        )}

        <div className="flex justify-end gap-2">
          <button
            type="button"
            onClick={close}
            disabled={submitting}
            className="rounded-lg px-4 py-2 text-sm text-zinc-600 transition-colors hover:bg-zinc-100 disabled:opacity-50 dark:text-zinc-300 dark:hover:bg-zinc-800"
          >
            取消
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-500 disabled:cursor-not-allowed disabled:opacity-60"
          >
            {submitting ? "保存中…" : "保存"}
          </button>
        </div>
      </form>
    </dialog>
  );
}
