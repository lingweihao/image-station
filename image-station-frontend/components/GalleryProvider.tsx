"use client";

import {
  createContext,
  useContext,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from "react";

import { ApiError, imageApi, type Image } from "@/lib/api";

export type GalleryView = "exhibit" | "grid" | "list";

const EXHIBIT_BATCH = 6;
export const PAGE_SIZES = [6, 12, 24, 48];
const DEFAULT_PAGE_SIZE = 12;
const VIEW_KEY = "image-station-view";
const PAGE_SIZE_KEY = "image-station-page-size";

export interface ExhibitFeed {
  items: Image[];
  nextPage: number;
  totalElements: number | null;
  loading: boolean;
  error: string | null;
}

export interface PagedFeed {
  page: number;
  pageSize: number;
  content: Image[];
  totalElements: number | null;
  totalPages: number;
  loading: boolean;
  error: string | null;
}

interface GalleryContextValue {
  view: GalleryView;
  exhibit: ExhibitFeed;
  paged: PagedFeed;
  setView: (view: GalleryView) => void;
  loadMoreExhibit: () => void;
  goToPage: (page: number) => void;
  retryPaged: () => void;
  setPageSize: (size: number) => void;
  refresh: () => void;
  reset: () => void;
  renameLocal: (id: number, name: string) => void;
}

function errorMessage(e: unknown): string {
  return e instanceof ApiError ? e.message : "请求失败，请重试";
}

function isView(value: string | null): value is GalleryView {
  return value === "exhibit" || value === "grid" || value === "list";
}

const GalleryContext = createContext<GalleryContextValue | null>(null);

export function GalleryProvider({ children }: { children: ReactNode }) {
  const [view, setView_] = useState<GalleryView>("exhibit");
  const [exhibit, setExhibit] = useState<ExhibitFeed>({
    items: [],
    nextPage: 1,
    totalElements: null,
    loading: false,
    error: null,
  });
  const [paged, setPaged] = useState<PagedFeed>({
    page: 1,
    pageSize: DEFAULT_PAGE_SIZE,
    content: [],
    totalElements: null,
    totalPages: 0,
    loading: false,
    error: null,
  });

  // refs 保存最新状态，避免请求回调读到过期闭包；代际号变更后丢弃在途响应。
  const viewRef = useRef<GalleryView>("exhibit");
  const exhibitRef = useRef(exhibit);
  const pagedRef = useRef(paged);
  const exhibitGenRef = useRef(0);
  const pagedGenRef = useRef(0);
  const scrollPositions = useRef(new Map<GalleryView, number>());

  const patchExhibit = (patch: Partial<ExhibitFeed>) => {
    const next = { ...exhibitRef.current, ...patch };
    exhibitRef.current = next;
    setExhibit(next);
  };

  const patchPaged = (patch: Partial<PagedFeed>) => {
    const next = { ...pagedRef.current, ...patch };
    pagedRef.current = next;
    setPaged(next);
  };

  /** 追加加载展览批次（首批与续载共用）；保留已展示内容，失败仅置错误。 */
  const loadMoreExhibit = () => {
    const cur = exhibitRef.current;
    if (cur.loading) return;
    const page = cur.nextPage;
    // nextPage===1 表示首批（重新）加载：成功后整体替换而非追加。
    const replace = page === 1;
    if (!replace && cur.totalElements !== null && cur.items.length >= cur.totalElements) return;
    const gen = exhibitGenRef.current;
    patchExhibit({ loading: true, error: null });
    imageApi.list(page, EXHIBIT_BATCH).then(
      (data) => {
        if (gen !== exhibitGenRef.current) return;
        patchExhibit({
          items: replace ? data.content : [...exhibitRef.current.items, ...data.content],
          nextPage: page + 1,
          totalElements: data.totalElements,
          loading: false,
          error: null,
        });
      },
      (e) => {
        if (gen !== exhibitGenRef.current) return;
        patchExhibit({ loading: false, error: errorMessage(e) });
      },
    );
  };

  /** 重新加载展览首批（刷新/重置），成功后整体替换 items。 */
  const reloadExhibit = () => {
    const gen = ++exhibitGenRef.current;
    patchExhibit({ loading: true, error: null });
    imageApi.list(1, EXHIBIT_BATCH).then(
      (data) => {
        if (gen !== exhibitGenRef.current) return;
        patchExhibit({
          items: data.content,
          nextPage: 2,
          totalElements: data.totalElements,
          loading: false,
          error: null,
        });
      },
      (e) => {
        if (gen !== exhibitGenRef.current) return;
        // 失败后把下一页指回第 1 页，使"重新加载"以替换语义重试首批。
        patchExhibit({ loading: false, error: errorMessage(e), nextPage: 1 });
      },
    );
  };

  const loadPaged = (page: number, pageSize: number) => {
    const gen = ++pagedGenRef.current;
    patchPaged({ page, pageSize, loading: true, error: null });
    imageApi.list(page, pageSize).then(
      (data) => {
        if (gen !== pagedGenRef.current) return;
        // 页码越界（如他端删减后刷新）自动回退最后一页。
        if (data.content.length === 0 && data.totalPages > 0 && page > data.totalPages) {
          loadPaged(data.totalPages, pageSize);
          return;
        }
        patchPaged({
          page,
          pageSize,
          content: data.content,
          totalElements: data.totalElements,
          totalPages: data.totalPages,
          loading: false,
          error: null,
        });
      },
      (e) => {
        if (gen !== pagedGenRef.current) return;
        patchPaged({ loading: false, error: errorMessage(e) });
      },
    );
  };

  const setView = (next: GalleryView) => {
    if (next === viewRef.current) return;
    scrollPositions.current.set(viewRef.current, window.scrollY);
    viewRef.current = next;
    window.localStorage.setItem(VIEW_KEY, next);
    setView_(next);
  };

  const goToPage = (page: number) => {
    const cur = pagedRef.current;
    if (cur.loading) return;
    const target = Math.max(1, Math.floor(page));
    if (target === cur.page) return;
    loadPaged(target, cur.pageSize);
  };

  const retryPaged = () => {
    loadPaged(pagedRef.current.page, pagedRef.current.pageSize);
  };

  const setPageSize = (size: number) => {
    if (!PAGE_SIZES.includes(size)) return;
    window.localStorage.setItem(PAGE_SIZE_KEY, String(size));
    loadPaged(1, size);
  };

  const refresh = () => {
    reloadExhibit();
    loadPaged(pagedRef.current.page, pagedRef.current.pageSize);
  };

  /** 上传成功/陈旧数据后调用：两套缓存失效重载、回第 1 页与顶部。 */
  const reset = () => {
    scrollPositions.current.clear();
    window.scrollTo(0, 0);
    reloadExhibit();
    loadPaged(1, pagedRef.current.pageSize);
  };

  /** 重命名成功后仅原位更新，不重新请求列表。 */
  const renameLocal = (id: number, name: string) => {
    patchExhibit({
      items: exhibitRef.current.items.map((it) => (it.id === id ? { ...it, name } : it)),
    });
    patchPaged({
      content: pagedRef.current.content.map((it) => (it.id === id ? { ...it, name } : it)),
    });
  };

  // 挂载：异步读取持久化的布局与每页数量（避免 effect 内同步 setState），再加载两套 feed。
  useEffect(() => {
    let cancelled = false;
    void Promise.resolve().then(() => {
      if (cancelled) return;
      const savedView = window.localStorage.getItem(VIEW_KEY);
      if (isView(savedView)) {
        viewRef.current = savedView;
        setView_(savedView);
      }
      const savedSize = Number(window.localStorage.getItem(PAGE_SIZE_KEY));
      const pageSize = PAGE_SIZES.includes(savedSize) ? savedSize : DEFAULT_PAGE_SIZE;
      patchPaged({ pageSize });
      reloadExhibit();
      loadPaged(1, pageSize);
    });
    return () => {
      cancelled = true;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // 切回某布局时恢复其滚动位置（渲染后执行）。
  useEffect(() => {
    const saved = scrollPositions.current.get(view);
    if (saved === undefined) return;
    const raf = requestAnimationFrame(() => window.scrollTo(0, saved));
    return () => cancelAnimationFrame(raf);
  }, [view]);

  const value: GalleryContextValue = {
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
  };

  return <GalleryContext.Provider value={value}>{children}</GalleryContext.Provider>;
}

export function useGallery(): GalleryContextValue {
  const context = useContext(GalleryContext);
  if (!context) throw new Error("useGallery 必须在 GalleryProvider 内使用");
  return context;
}
