"use client";

import { useEffect, useRef, useState } from "react";

import { ApiError, imageApi, type Image } from "@/lib/api";

const MAX_BYTES = 5 * 1024 * 1024;
const ALLOWED_MIME = ["image/png", "image/jpeg", "image/webp"];
const ALLOWED_EXT = ["png", "jpg", "jpeg", "webp"];

interface UploadModalProps {
  onClose: () => void;
  onUploaded: (image: Image) => void;
}

export function UploadModal({ onClose, onUploaded }: UploadModalProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const previewUrlRef = useRef<string | null>(null);
  const [file, setFile] = useState<File | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const [name, setName] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [dragging, setDragging] = useState(false);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (dialog && !dialog.open) dialog.showModal();
    return () => {
      if (previewUrlRef.current) URL.revokeObjectURL(previewUrlRef.current);
    };
  }, []);

  const pickFile = (next: File | null) => {
    if (previewUrlRef.current) {
      URL.revokeObjectURL(previewUrlRef.current);
      previewUrlRef.current = null;
    }
    setFile(next);
    if (next) {
      const url = URL.createObjectURL(next);
      previewUrlRef.current = url;
      setPreview(url);
    } else {
      setPreview(null);
    }
    setError(null);
  };

  const close = () => {
    dialogRef.current?.close();
  };

  const handleSubmit = async () => {
    if (!file) {
      setError("请选择要上传的图片文件");
      return;
    }
    const ext = file.name.includes(".") ? file.name.split(".").pop()!.toLowerCase() : "";
    if (!ALLOWED_MIME.includes(file.type) && !ALLOWED_EXT.includes(ext)) {
      setError("仅支持 PNG、JPEG、WebP 格式的图片");
      return;
    }
    if (file.size > MAX_BYTES) {
      setError("文件超过 5 MiB，请选择更小的图片");
      return;
    }
    const trimmed = name.trim();
    if (trimmed.length > 80) {
      setError("图片名称须为 1–80 个字符");
      return;
    }
    setError(null);
    setSubmitting(true);
    try {
      const image = await imageApi.upload(file, trimmed || undefined);
      onUploaded(image);
      close();
    } catch (e) {
      setSubmitting(false);
      setError(e instanceof ApiError ? e.message : "上传失败，请重试");
    }
  };

  return (
    <dialog
      ref={dialogRef}
      onClose={onClose}
      className="w-full max-w-md rounded-2xl border border-zinc-200 bg-white p-0 shadow-xl backdrop:bg-black/50 dark:border-zinc-700 dark:bg-zinc-900"
    >
      <form
        onSubmit={(e) => {
          e.preventDefault();
          void handleSubmit();
        }}
        className="flex flex-col gap-4 p-5"
      >
        <h2 className="text-lg font-semibold text-zinc-900 dark:text-zinc-50">上传图片</h2>

        <div
          onDragOver={(e) => {
            e.preventDefault();
            setDragging(true);
          }}
          onDragLeave={() => setDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragging(false);
            const dropped = e.dataTransfer.files[0];
            if (dropped) pickFile(dropped);
          }}
          className={`rounded-xl border-2 border-dashed p-4 text-center transition-colors ${
            dragging
              ? "border-blue-500 bg-blue-50 dark:bg-blue-950/30"
              : "border-zinc-300 dark:border-zinc-700"
          }`}
        >
          {preview ? (
            <div className="flex flex-col items-center gap-2">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={preview}
                alt="本地预览"
                className="max-h-40 w-auto rounded-lg object-contain"
              />
              <p className="max-w-full truncate text-xs text-zinc-500 dark:text-zinc-400">
                {file?.name}
              </p>
            </div>
          ) : (
            <p className="text-sm text-zinc-500 dark:text-zinc-400">
              拖拽图片到此处，或
              <label className="cursor-pointer font-medium text-blue-600 hover:underline dark:text-blue-400">
                点击选择
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  className="sr-only"
                  onChange={(e) => pickFile(e.target.files?.[0] ?? null)}
                />
              </label>
            </p>
          )}
        </div>

        <label className="flex flex-col gap-1 text-sm text-zinc-700 dark:text-zinc-300">
          图片名称（选填）
          <input
            type="text"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder={file?.name ?? "留空则使用原文件名"}
            maxLength={80}
            className="rounded-lg border border-zinc-300 bg-white px-3 py-2 text-sm text-zinc-900 outline-none focus:border-blue-500 dark:border-zinc-700 dark:bg-zinc-800 dark:text-zinc-50"
          />
        </label>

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
            {submitting ? "上传中…" : "上传"}
          </button>
        </div>
      </form>
    </dialog>
  );
}
