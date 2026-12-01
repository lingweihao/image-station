"use client";

import { useCallback, useEffect, useRef, useState } from "react";

import { ApiError, imageApi, type Image } from "@/lib/api";
import { PAGE_SIZES, useGallery, type GalleryView } from "./GalleryProvider";
import { PhotoCard } from "./PhotoCard";
import { UploadModal } from "./UploadModal";
import { RenameModal } from "./RenameModal";
import { Lightbox } from "./Lightbox";

const VIEWS: { value: GalleryView; label: string }[] = [
  { value: "exhibit", label: "展览" },
  { value: "grid", label: "网格" },
  { value: "list", label: "列表" },
];

export function Gallery() {
  const {
    view,
    exhibit,
    paged,
    setView,
    loadMoreExhibit,
    goToPage,
    retryPaged,
    setPageSize,
    refresh,
    reset,
    renameLocal,
  } = useGallery();

  const [uploadOpen, setUploadOpen] = useState(false);
  const [renameTarget, setRenameTarget] = useState<Image | null>(null);
  const [lightboxIndex, setLightboxIndex] = useState<number | null>(null);
  const [downloading, setDownloading] = useState(false);
  const [toast, setToast] = useState<string | null>(null);

  const downloadingRef = useRef(false);
  const toastTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const showToast = useCallback((message: string) => {
    if (toastTimer.current) clearTimeout(toastTimer.current);
    setToast(message);
    toastTimer.current = setTimeout(() => setToast(null), 3000);
  }, []);

  useEffect(
    () => () => {
      if (toastTimer.current) clearTimeout(toastTimer.current);
    },
    [],
  );

  const activeItems = view === "exhibit" ? exhibit.items : paged.content;
  const activeTotal = view === "exhibit" ? exhibit.totalElements : paged.totalElements;
  const activeLoading = view === "exhibit" ? exhibit.loading : paged.loading;
  const activeError = view === "exhibit" ? exhibit.error : paged.error;

  // 列表变化（如 reset）后灯箱索引越界时直接关闭。
  useEffect(() => {
    if (lightboxIndex !== null && lightboxIndex >= activeItems.length) {
      void Promise.resolve().then(() => setLightboxIndex(null));
    }
  }, [lightboxIndex, activeItems.length]);

  // 展览模式：滚动接近底部时提前续载。
  const sentinelRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (view !== "exhibit") return;
    const node = sentinelRef.current;
    if (!node) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) loadMoreExhibit();
      },
      { rootMargin: "240px" },
    );
    observer.observe(node);
    return () => observer.disconnect();
  }, [view, loadMoreExhibit]);

  const handleDownload = useCallback(
    async (image: Image) => {
      if (downloadingRef.current) return;
      downloadingRef.current = true;
      setDownloading(true);
      try {
        const { blob, filename } = await imageApi.download(image.id, image.name, image.type);
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement("a");
        anchor.href = url;
        anchor.download = filename;
        document.body.appendChild(anchor);
        anchor.click();
        anchor.remove();
        URL.revokeObjectURL(url);
      } catch (e) {
        if (e instanceof ApiError && e.status === 404) {
          showToast("图片不存在，列表已刷新");
          reset();
        } else {
          showToast(e instanceof ApiError ? e.message : "下载失败，请重试");
        }
      } finally {
        downloadingRef.current = false;
        setDownloading(false);
      }
    },
    [reset, showToast],
  );

  const isEmpty = !activeLoading && activeTotal === 0 && !activeError;

  const renderCards = () => {
    if (view === "list") {
      return (
        <div className="flex flex-col gap-3">
          {activeItems.map((image, index) => (
            <PhotoCard
              key={image.id}
              image={image}
              layout="list"
              eager={index < 2}
              downloading={downloading}
              onPreview={() => setLightboxIndex(index)}
              onDownload={() => void handleDownload(image)}
              onRename={() => setRenameTarget(image)}
            />
          ))}
        </div>
      );
    }
    if (view === "exhibit") {
      return (
        <div className="mx-auto flex w-full max-w-3xl flex-col gap-6">
          {activeItems.map((image, index) => (
            <PhotoCard
              key={image.id}
              image={image}
              layout="exhibit"
              eager={index < 2}
              downloading={downloading}
              onPreview={() => setLightboxIndex(index)}
              onDownload={() => void handleDownload(image)}
              onRename={() => setRenameTarget(image)}
            />
          ))}
        </div>
      );
    }
    return (
      <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-4">
        {activeItems.map((image, index) => (
          <PhotoCard
            key={image.id}
            image={image}
            layout="grid"
            eager={index < 2}
            downloading={downloading}
            onPreview={() => setLightboxIndex(index)}
            onDownload={() => void handleDownload(image)}
            onRename={() => setRenameTarget(image)}
          />
        ))}
      </div>
    );
  };

  const rangeText = () => {
    const total = paged.totalElements ?? 0;
    if (total === 0) return "第 0–0 张，共 0 张";
    const start = (paged.page - 1) * paged.pageSize + 1;
    const end = Math.min(paged.page * paged.pageSize, total);
    return `第 ${start}–${end} 张，共 ${total} 张`;
  };

  return (
    <main className="mx-auto flex w-full max-w-5xl flex-1 flex-col gap-5 px-4 pb-24 pt-6">
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        <h1 className="text-xl font-semibold tracking-tight text-zinc-900 dark:text-zinc-50">
          所有照片
        </h1>
        <span className="text-sm text-zinc-500 dark:text-zinc-400" aria-live="polite">
          {activeTotal === null ? "—" : `${activeTotal}张照片`}
        </span>
        <span className="text-sm text-zinc-400 dark:text-zinc-500">最新上传</span>
        <div className="ml-auto flex items-center gap-2">
          <button
            type="button"
            onClick={refresh}
            disabled={activeLoading}
            className="rounded-lg border border-zinc-300 px-3 py-1.5 text-sm text-zinc-600 transition-colors hover:bg-zinc-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-zinc-700 dark:text-zinc-300 dark:hover:bg-zinc-800"
          >
            刷新
          </button>
          <div className="flex rounded-lg border border-zinc-300 p-0.5 dark:border-zinc-700" role="group" aria-label="布局切换">
            {VIEWS.map((item) => (
              <button
                key={item.value}
                type="button"
                onClick={() => setView(item.value)}
                aria-pressed={view === item.value}
                className={`rounded-md px-3 py-1 text-sm transition-colors ${
                  view === item.value
                    ? "bg-blue-600 text-white"
                    : "text-zinc-600 hover:bg-zinc-100 dark:text-zinc-300 dark:hover:bg-zinc-800"
                }`}
              >
                {item.label}
              </button>
            ))}
          </div>
          <button
            type="button"
            onClick={() => setUploadOpen(true)}
            className="rounded-lg bg-blue-600 px-3.5 py-1.5 text-sm font-medium text-white transition-colors hover:bg-blue-500"
          >
            上传图片
          </button>
        </div>
      </div>

      {view !== "exhibit" && paged.error && (
        <div
          role="alert"
          className="flex items-center justify-center gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-red-700 dark:border-red-900 dark:bg-red-950/40 dark:text-red-300"
        >
          <span>{paged.error}</span>
          <button
            type="button"
            onClick={retryPaged}
            className="rounded-lg border border-red-300 px-2.5 py-1 text-xs transition-colors hover:bg-red-100 dark:border-red-800 dark:hover:bg-red-900/50"
          >
            重试
          </button>
        </div>
      )}

      {isEmpty ? (
        <div className="flex flex-col items-center gap-3 py-24 text-center">
          <p className="text-base font-medium text-zinc-700 dark:text-zinc-300">暂无照片</p>
          <p className="text-sm text-zinc-500 dark:text-zinc-400">上传一张照片，开始你的图片小站。</p>
          <button
            type="button"
            onClick={() => setUploadOpen(true)}
            className="mt-1 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-500"
          >
            添加第一张照片
          </button>
        </div>
      ) : (
        <>
          {renderCards()}

          {view === "exhibit" && (
            <div ref={sentinelRef} aria-live="polite" className="flex items-center justify-center gap-3 py-6 text-sm text-zinc-500 dark:text-zinc-400">
              {exhibit.error ? (
                <>
                  <span>{exhibit.error}</span>
                  <button
                    type="button"
                    onClick={loadMoreExhibit}
                    className="rounded-lg border border-zinc-300 px-2.5 py-1 text-xs text-zinc-600 transition-colors hover:bg-zinc-100 dark:border-zinc-700 dark:text-zinc-300 dark:hover:bg-zinc-800"
                  >
                    重新加载
                  </button>
                </>
              ) : exhibit.loading ? (
                <span>正在加载…</span>
              ) : exhibit.totalElements !== null && exhibit.items.length >= exhibit.totalElements ? (
                <span>已显示全部 {exhibit.totalElements} 张</span>
              ) : (
                <span>已显示 {exhibit.items.length} 张</span>
              )}
            </div>
          )}

          {view !== "exhibit" && (
            <div className="flex flex-wrap items-center justify-center gap-x-4 gap-y-2 py-4 text-sm text-zinc-600 dark:text-zinc-300">
              <span>{rangeText()}</span>
              <label className="flex items-center gap-2">
                每页
                <select
                  value={paged.pageSize}
                  disabled={paged.loading}
                  onChange={(e) => setPageSize(Number(e.target.value))}
                  className="rounded-lg border border-zinc-300 bg-white px-2 py-1 text-sm dark:border-zinc-700 dark:bg-zinc-900"
                >
                  {PAGE_SIZES.map((size) => (
                    <option key={size} value={size}>
                      {size}
                    </option>
                  ))}
                </select>
              </label>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => goToPage(paged.page - 1)}
                  disabled={paged.loading || paged.page <= 1}
                  className="rounded-lg border border-zinc-300 px-3 py-1 transition-colors hover:bg-zinc-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-zinc-700 dark:hover:bg-zinc-800"
                >
                  上一页
                </button>
                <span aria-live="polite">
                  {paged.page} / {Math.max(1, paged.totalPages)}
                </span>
                <button
                  type="button"
                  onClick={() => goToPage(paged.page + 1)}
                  disabled={paged.loading || paged.page >= Math.max(1, paged.totalPages)}
                  className="rounded-lg border border-zinc-300 px-3 py-1 transition-colors hover:bg-zinc-100 disabled:cursor-not-allowed disabled:opacity-50 dark:border-zinc-700 dark:hover:bg-zinc-800"
                >
                  下一页
                </button>
              </div>
            </div>
          )}
        </>
      )}

      {uploadOpen && (
        <UploadModal
          onClose={() => setUploadOpen(false)}
          onUploaded={() => {
            setUploadOpen(false);
            showToast("上传成功");
            reset();
          }}
        />
      )}

      {renameTarget && (
        <RenameModal
          key={renameTarget.id}
          image={renameTarget}
          onClose={() => setRenameTarget(null)}
          onRenamed={(updated) => renameLocal(updated.id, updated.name)}
          onStale={() => reset()}
        />
      )}

      {lightboxIndex !== null && activeItems[lightboxIndex] && (
        <Lightbox
          images={activeItems}
          index={lightboxIndex}
          downloading={downloading}
          onIndexChange={setLightboxIndex}
          onClose={() => setLightboxIndex(null)}
          onDownload={(image) => void handleDownload(image)}
          onRename={(image) => setRenameTarget(image)}
        />
      )}

      {toast && (
        <div
          role="status"
          className="fixed bottom-6 left-1/2 z-50 -translate-x-1/2 rounded-full bg-zinc-900 px-4 py-2 text-sm text-white shadow-lg dark:bg-white dark:text-zinc-900"
        >
          {toast}
        </div>
      )}
    </main>
  );
}
