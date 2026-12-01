"use client";

import { useEffect, useRef } from "react";

import type { Image } from "@/lib/api";
import { formatBytes, formatDate, formatType } from "@/lib/format";
import { useBlobImage } from "./PhotoCard";

const THUMB_WINDOW = 15;

function LargeImage({ image }: { image: Image }) {
  const { status, url } = useBlobImage(image.id, 960);
  if (status === "loading") {
    return (
      <div role="status" aria-label="大图加载中" className="flex h-64 items-center justify-center text-sm text-zinc-400">
        正在加载大图…
      </div>
    );
  }
  if (status === "error" || !url) {
    return (
      <div className="flex h-64 items-center justify-center text-sm text-zinc-400">图片加载失败</div>
    );
  }
  // eslint-disable-next-line @next/next/no-img-element
  return <img src={url} alt={image.name} className="max-h-[58vh] w-auto max-w-full object-contain" />;
}

function Thumb({ image, active, onClick }: { image: Image; active: boolean; onClick: () => void }) {
  const { status, url } = useBlobImage(image.id, 160);
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={image.name}
      aria-current={active ? "true" : undefined}
      className={`h-12 w-16 shrink-0 overflow-hidden rounded-md border-2 transition-colors ${
        active ? "border-blue-500" : "border-transparent opacity-60 hover:opacity-100"
      } bg-zinc-800`}
    >
      {status === "ready" && url ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img src={url} alt="" className="h-full w-full object-cover" />
      ) : (
        <span className="block h-full w-full bg-zinc-700" />
      )}
    </button>
  );
}

interface LightboxProps {
  images: Image[];
  index: number;
  downloading: boolean;
  onIndexChange: (index: number) => void;
  onClose: () => void;
  onDownload: (image: Image) => void;
  onRename: (image: Image) => void;
}

export function Lightbox({
  images,
  index,
  downloading,
  onIndexChange,
  onClose,
  onDownload,
  onRename,
}: LightboxProps) {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const current = images[index];

  useEffect(() => {
    const dialog = dialogRef.current;
    if (dialog && !dialog.open) dialog.showModal();
  }, []);

  if (!current) return null;

  const half = Math.floor(THUMB_WINDOW / 2);
  const start = Math.max(0, Math.min(index - half, Math.max(0, images.length - THUMB_WINDOW)));
  const thumbs = images.slice(start, start + THUMB_WINDOW);

  return (
    <dialog
      ref={dialogRef}
      onClose={onClose}
      onKeyDown={(e) => {
        if (e.key === "ArrowRight") {
          e.preventDefault();
          if (index < images.length - 1) onIndexChange(index + 1);
        } else if (e.key === "ArrowLeft") {
          e.preventDefault();
          if (index > 0) onIndexChange(index - 1);
        } else if (e.key === "Escape") {
          dialogRef.current?.close();
        }
      }}
      className="w-full max-w-4xl rounded-2xl bg-zinc-950 p-0 text-zinc-100 shadow-2xl backdrop:bg-black/80"
    >
      <div className="flex items-center justify-between gap-4 px-5 pt-4">
        <h2 className="min-w-0 truncate text-base font-semibold" title={current.name}>
          {current.name}
        </h2>
        <button
          type="button"
          onClick={() => dialogRef.current?.close()}
          aria-label="关闭预览"
          className="rounded-lg px-3 py-1.5 text-sm text-zinc-300 transition-colors hover:bg-zinc-800"
        >
          关闭
        </button>
      </div>

      <div className="flex items-center justify-center bg-black px-5 py-4">
        <LargeImage key={current.id} image={current} />
      </div>

      <dl className="grid grid-cols-2 gap-x-6 gap-y-1 px-5 py-3 text-xs text-zinc-400 sm:grid-cols-4">
        <div>
          <dt className="text-zinc-500">上传时间</dt>
          <dd className="text-zinc-200">{formatDate(current.uploadTime)}</dd>
        </div>
        <div>
          <dt className="text-zinc-500">格式</dt>
          <dd className="text-zinc-200">{formatType(current.type)}</dd>
        </div>
        <div>
          <dt className="text-zinc-500">体积</dt>
          <dd className="text-zinc-200">{formatBytes(current.size)}</dd>
        </div>
        <div>
          <dt className="text-zinc-500">位置</dt>
          <dd className="text-zinc-200">
            {index + 1} / {images.length}
          </dd>
        </div>
      </dl>

      <div className="flex gap-2 overflow-x-auto px-5 pb-3" aria-label="缩略图导航">
        {thumbs.map((thumb, i) => (
          <Thumb
            key={thumb.id}
            image={thumb}
            active={start + i === index}
            onClick={() => onIndexChange(start + i)}
          />
        ))}
      </div>

      <div className="flex items-center justify-end gap-2 border-t border-zinc-800 px-5 py-3">
        <button
          type="button"
          onClick={() => onRename(current)}
          className="rounded-lg px-4 py-2 text-sm text-zinc-200 transition-colors hover:bg-zinc-800"
        >
          重命名
        </button>
        <button
          type="button"
          onClick={() => onDownload(current)}
          disabled={downloading}
          className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-500 disabled:cursor-not-allowed disabled:opacity-60"
        >
          {downloading ? "下载中…" : "下载原图"}
        </button>
      </div>
    </dialog>
  );
}
