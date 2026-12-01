"use client";

import { useEffect, useState } from "react";

import { imageApi, type Image } from "@/lib/api";
import { formatBytes, formatDate, formatType } from "@/lib/format";
import type { GalleryView } from "./GalleryProvider";

export type BlobImageStatus = "loading" | "ready" | "error";

/** 经 blob 缓存加载图片内容，返回 Object URL 与状态；URL 由缓存持有，组件不释放。 */
export function useBlobImage(id: number, width: 160 | 480 | 960) {
  const [status, setStatus] = useState<BlobImageStatus>("loading");
  const [url, setUrl] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    imageApi.contentUrl(id, width).then(
      (objectUrl) => {
        if (active) {
          setUrl(objectUrl);
          setStatus("ready");
        }
      },
      () => {
        if (active) setStatus("error");
      },
    );
    return () => {
      active = false;
    };
  }, [id, width]);

  return { status, url };
}

function ImageSurface({
  image,
  width,
  eager,
  className,
  onClick,
}: {
  image: Image;
  width: 160 | 480 | 960;
  eager?: boolean;
  className: string;
  onClick?: () => void;
}) {
  const { status, url } = useBlobImage(image.id, width);
  const [revealed, setRevealed] = useState(false);
  const [imgError, setImgError] = useState(false);

  return (
    <div className={`relative overflow-hidden bg-zinc-100 dark:bg-zinc-800 ${className}`}>
      {status === "loading" && (
        <div role="status" aria-label="图片加载中" className="absolute inset-0 animate-pulse bg-zinc-200 dark:bg-zinc-700" />
      )}
      {status === "ready" && !imgError && url && (
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={url}
          alt={image.name}
          loading={eager ? "eager" : "lazy"}
          onLoad={() => setRevealed(true)}
          onError={() => setImgError(true)}
          onClick={onClick}
          className={`h-full w-full cursor-pointer object-cover transition-opacity duration-500 ${
            revealed ? "opacity-100" : "opacity-0"
          }`}
        />
      )}
      {(status === "error" || imgError) && (
        <div className="absolute inset-0 flex items-center justify-center text-xs text-zinc-500 dark:text-zinc-400">
          图片加载失败
        </div>
      )}
    </div>
  );
}

const actionButtonClass =
  "rounded-lg px-2.5 py-1 text-xs text-zinc-600 transition-colors hover:bg-zinc-100 disabled:cursor-not-allowed disabled:opacity-50 dark:text-zinc-300 dark:hover:bg-zinc-800";

interface PhotoCardProps {
  image: Image;
  layout: GalleryView;
  eager?: boolean;
  downloading: boolean;
  onPreview: () => void;
  onDownload: () => void;
  onRename: () => void;
}

export function PhotoCard({
  image,
  layout,
  eager,
  downloading,
  onPreview,
  onDownload,
  onRename,
}: PhotoCardProps) {
  const width: 480 | 960 = layout === "exhibit" && eager ? 960 : 480;

  const actions = (
    <div className="flex items-center gap-1">
      <button type="button" onClick={onPreview} className={actionButtonClass}>
        预览
      </button>
      <button
        type="button"
        onClick={onDownload}
        disabled={downloading}
        className={actionButtonClass}
      >
        下载
      </button>
      <button type="button" onClick={onRename} className={actionButtonClass}>
        重命名
      </button>
    </div>
  );

  if (layout === "list") {
    return (
      <article className="flex items-center gap-4 rounded-xl border border-zinc-200 bg-white p-3 dark:border-zinc-800 dark:bg-zinc-900">
        <ImageSurface
          image={image}
          width={width}
          eager={eager}
          onClick={onPreview}
          className="h-20 w-28 shrink-0 rounded-lg"
        />
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-medium text-zinc-900 dark:text-zinc-50" title={image.name}>
            {image.name}
          </p>
          <p className="mt-0.5 truncate text-xs text-zinc-500 dark:text-zinc-400">
            {formatDate(image.uploadTime)} · {formatType(image.type)} · {formatBytes(image.size)}
          </p>
        </div>
        {actions}
      </article>
    );
  }

  return (
    <article
      className={
        layout === "exhibit"
          ? "overflow-hidden rounded-2xl border border-zinc-200 bg-white dark:border-zinc-800 dark:bg-zinc-900"
          : "overflow-hidden rounded-xl border border-zinc-200 bg-white dark:border-zinc-800 dark:bg-zinc-900"
      }
    >
      <ImageSurface
        image={image}
        width={width}
        eager={eager}
        onClick={onPreview}
        className={layout === "exhibit" ? "aspect-[16/9] w-full" : "aspect-[4/3] w-full"}
      />
      <div className={`flex items-center justify-between gap-2 ${layout === "exhibit" ? "p-4" : "p-3"}`}>
        <p
          className={`min-w-0 truncate font-medium text-zinc-900 dark:text-zinc-50 ${
            layout === "exhibit" ? "text-base" : "text-sm"
          }`}
          title={image.name}
        >
          {image.name}
        </p>
        {actions}
      </div>
    </article>
  );
}
