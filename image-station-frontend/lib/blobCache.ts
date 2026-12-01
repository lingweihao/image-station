/** 图片二进制 Object URL 缓存：按插入序 LRU 淘汰，登出/会话失效时全量释放。 */

const MAX_ENTRIES = 60;
const cache = new Map<string, string>();

export function getCachedBlobUrl(key: string): string | null {
  const url = cache.get(key);
  if (!url) return null;
  // 命中后移到队尾，保持最近使用。
  cache.delete(key);
  cache.set(key, url);
  return url;
}

export function putCachedBlobUrl(key: string, blob: Blob): string {
  const url = URL.createObjectURL(blob);
  cache.set(key, url);
  while (cache.size > MAX_ENTRIES) {
    const oldest = cache.keys().next();
    if (oldest.done) break;
    const stale = cache.get(oldest.value);
    cache.delete(oldest.value);
    if (stale) URL.revokeObjectURL(stale);
  }
  return url;
}

export function clearBlobCache(): void {
  for (const url of cache.values()) URL.revokeObjectURL(url);
  cache.clear();
}
