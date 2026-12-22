import { readFileSync } from 'node:fs';
import path from 'node:path';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { PLAN_API_CACHE, clearOfflinePlanCache, isPlanCachedOffline } from '@/utils/pwa';

const ORIGIN = 'https://mohaji.test';
const SW_SOURCE = readFileSync(path.resolve(process.cwd(), 'public/sw.js'), 'utf8');
const INDEX_HTML = readFileSync(path.resolve(process.cwd(), 'index.html'), 'utf8');
const ATTRACTION_DETAIL_VUE = readFileSync(
  path.resolve(process.cwd(), 'src/views/attraction/AttractionDetailView.vue'),
  'utf8',
);

class FakeResponse {
  constructor(body = '', init = {}) {
    this._body = typeof body === 'string' ? body : JSON.stringify(body);
    this.status = init.status ?? 200;
    this.ok = this.status >= 200 && this.status < 300;
    this.headers = init.headers ?? {};
  }

  clone() {
    return new FakeResponse(this._body, { status: this.status, headers: { ...this.headers } });
  }

  async text() {
    return this._body;
  }

  async json() {
    return JSON.parse(this._body);
  }
}

function normalizeCacheKey(reqOrUrl) {
  const raw = typeof reqOrUrl === 'string' ? reqOrUrl : reqOrUrl.url;
  return new URL(raw, ORIGIN).href;
}

function createFakeCaches(initial = {}) {
  const buckets = new Map();
  for (const [name, entries] of Object.entries(initial)) {
    const map = new Map();
    for (const [k, v] of Object.entries(entries)) {
      map.set(normalizeCacheKey(k), v);
    }
    buckets.set(name, map);
  }

  function makeBucket(name) {
    if (!buckets.has(name)) buckets.set(name, new Map());
    const map = buckets.get(name);
    return {
      async match(reqOrUrl) {
        const hit = map.get(normalizeCacheKey(reqOrUrl));
        return hit ? hit.clone() : undefined;
      },
      async put(reqOrUrl, res) {
        map.set(normalizeCacheKey(reqOrUrl), res.clone());
      },
      async delete(reqOrUrl) {
        return map.delete(normalizeCacheKey(reqOrUrl));
      },
      async addAll(urls) {
        for (const u of urls) {
          map.set(normalizeCacheKey(u), new FakeResponse(`cached:${u}`, { status: 200 }));
        }
      },
    };
  }

  return {
    _buckets: buckets,
    async open(name) {
      return makeBucket(name);
    },
    async delete(name) {
      return buckets.delete(name);
    },
    async keys() {
      return [...buckets.keys()];
    },
  };
}

function createSwHarness({ initialCaches = {}, fetchImpl = vi.fn() } = {}) {
  const listeners = new Map();
  const fakeCaches = createFakeCaches(initialCaches);
  const selfObj = {
    location: { origin: ORIGIN },
    skipWaiting: vi.fn().mockResolvedValue(undefined),
    clients: { claim: vi.fn().mockResolvedValue(undefined) },
    addEventListener(type, fn) {
      listeners.set(type, fn);
    },
  };

  const runner = new Function('self', 'caches', 'fetch', 'URL', 'Response', SW_SOURCE);
  runner(selfObj, fakeCaches, fetchImpl, URL, FakeResponse);

  async function dispatchFetch(path, { method = 'GET', mode = 'cors', origin = ORIGIN } = {}) {
    const handler = listeners.get('fetch');
    let responded = null;
    const event = {
      request: { url: `${origin}${path}`, method, mode },
      respondWith(promise) {
        responded = promise;
      },
    };
    handler(event);
    if (!responded) return null;
    return await responded;
  }

  async function dispatchLifecycle(type, extra = {}) {
    const handler = listeners.get(type);
    let waited = Promise.resolve();
    handler({
      ...extra,
      waitUntil(p) {
        waited = p;
      },
    });
    await waited;
  }

  return { selfObj, fakeCaches, fetchImpl, dispatchFetch, dispatchLifecycle };
}

describe('public/sw.js 캐시 정책', () => {
  it('캐시 버전을 올렸고 activate 때 이전 버전 캐시를 정리한다', async () => {
    expect(SW_SOURCE).toContain("const SHELL_CACHE = 'enjoytrip-shell-v4'");
    expect(SW_SOURCE).toContain("const PLAN_API_CACHE = 'enjoytrip-plan-api-v2'");

    const { fakeCaches, dispatchLifecycle } = createSwHarness({
      initialCaches: {
        'enjoytrip-shell-v3': { '/': new FakeResponse('old') },
        'enjoytrip-plan-api-v1': { '/api/plans/1': new FakeResponse({ mine: true }) },
        'enjoytrip-shell-v4': { '/': new FakeResponse('new') },
      },
    });

    await dispatchLifecycle('activate');
    expect(await fakeCaches.keys()).toEqual(['enjoytrip-shell-v4']);
  });

  it("'/'·'/index.html' 탐색은 네트워크 우선이고 실패 때만 저장본을 돌려준다", async () => {
    const fetchImpl = vi.fn()
      .mockResolvedValueOnce(new FakeResponse('<html>fresh-root</html>', { status: 200 }))
      .mockResolvedValueOnce(new FakeResponse('<html>fresh-index</html>', { status: 200 }))
      .mockRejectedValueOnce(new Error('offline'))
      .mockRejectedValueOnce(new Error('offline'));

    const { dispatchFetch } = createSwHarness({
      initialCaches: {
        'enjoytrip-shell-v4': { '/': new FakeResponse('<html>stale</html>', { status: 200 }) },
      },
      fetchImpl,
    });

    const resRoot = await dispatchFetch('/', { mode: 'navigate' });
    expect(await resRoot.text()).toBe('<html>fresh-root</html>');

    const resIndex = await dispatchFetch('/index.html', { mode: 'navigate' });
    expect(await resIndex.text()).toBe('<html>fresh-index</html>');

    // 오프라인이면 직전 네트워크 응답이 저장된 '/' 저장본으로 폴백한다
    const offlineRoot = await dispatchFetch('/', { mode: 'navigate' });
    expect(offlineRoot.status).toBe(200);
    expect(await offlineRoot.text()).toBe('<html>fresh-index</html>');

    const offlineIndex = await dispatchFetch('/index.html', { mode: 'navigate' });
    expect(offlineIndex.status).toBe(200);
    expect(await offlineIndex.text()).toBe('<html>fresh-index</html>');
    expect(fetchImpl).toHaveBeenCalledTimes(4);
  });

  it('/assets 정적 자원은 저장본 우선을 유지한다', async () => {
    const fetchImpl = vi.fn().mockResolvedValue(new FakeResponse('new-bundle', { status: 200 }));
    const { dispatchFetch } = createSwHarness({
      initialCaches: {
        'enjoytrip-shell-v4': { '/assets/app-123.js': new FakeResponse('cached-bundle', { status: 200 }) },
      },
      fetchImpl,
    });

    const cachedRes = await dispatchFetch('/assets/app-123.js');
    expect(await cachedRes.text()).toBe('cached-bundle');
    expect(fetchImpl).not.toHaveBeenCalled();

    const fetchedRes = await dispatchFetch('/assets/new-456.js');
    expect(await fetchedRes.text()).toBe('new-bundle');
    expect(fetchImpl).toHaveBeenCalledTimes(1);
  });

  it('체크리스트는 계획 상세가 mine=true 로 저장돼 있을 때만 저장하고, 아니면 저장하지 않는다', async () => {
    const fetchImpl = vi.fn(async (req) => {
      if (req.url.endsWith('/api/plans/10/checklist')) {
        return new FakeResponse([{ itemId: 1, title: '우산' }], { status: 200 });
      }
      if (req.url.endsWith('/api/plans/10')) {
        return new FakeResponse({ mine: true, plan: { planId: 10 } }, { status: 200 });
      }
      if (req.url.endsWith('/api/plans/20')) {
        return new FakeResponse({ mine: false, plan: { planId: 20 } }, { status: 200 });
      }
      if (req.url.endsWith('/api/plans/20/checklist')) {
        return new FakeResponse([{ itemId: 2, title: '남의 준비물' }], { status: 200 });
      }
      return new FakeResponse({}, { status: 404 });
    });

    const { fakeCaches, dispatchFetch } = createSwHarness({ fetchImpl });

    // 계획 상세가 아직 없으면 체크리스트를 저장하지 않는다
    await dispatchFetch('/api/plans/10/checklist');
    const apiCache = await fakeCaches.open('enjoytrip-plan-api-v2');
    expect(await apiCache.match('/api/plans/10/checklist')).toBeUndefined();

    // mine=true 계획 상세를 먼저 받은 뒤 체크리스트를 받으면 저장한다
    await dispatchFetch('/api/plans/10');
    expect(await apiCache.match('/api/plans/10')).toBeDefined();
    await dispatchFetch('/api/plans/10/checklist');
    expect(await apiCache.match('/api/plans/10/checklist')).toBeDefined();

    // mine=false 계획은 상세·체크리스트 모두 저장하지 않는다
    await dispatchFetch('/api/plans/20');
    await dispatchFetch('/api/plans/20/checklist');
    expect(await apiCache.match('/api/plans/20')).toBeUndefined();
    expect(await apiCache.match('/api/plans/20/checklist')).toBeUndefined();
  });

  it('계획 상세·체크리스트가 401·403 이면 기존 저장본을 삭제한다', async () => {
    const fetchImpl = vi.fn()
      .mockResolvedValueOnce(new FakeResponse({ message: 'unauthorized' }, { status: 401 }))
      .mockResolvedValueOnce(new FakeResponse({ message: 'forbidden' }, { status: 403 }));

    const { fakeCaches, dispatchFetch } = createSwHarness({
      initialCaches: {
        'enjoytrip-plan-api-v2': {
          '/api/plans/10': new FakeResponse({ mine: true }, { status: 200 }),
          '/api/plans/10/checklist': new FakeResponse([{ itemId: 1 }], { status: 200 }),
          '/api/plans/11': new FakeResponse({ mine: true }, { status: 200 }),
          '/api/plans/11/checklist': new FakeResponse([{ itemId: 2 }], { status: 200 }),
        },
      },
      fetchImpl,
    });

    const apiCache = await fakeCaches.open('enjoytrip-plan-api-v2');

    // 401 on checklist -> 체크리스트와 상세 저장본 삭제
    const r401 = await dispatchFetch('/api/plans/10/checklist');
    expect(r401.status).toBe(401);
    expect(await apiCache.match('/api/plans/10/checklist')).toBeUndefined();
    expect(await apiCache.match('/api/plans/10')).toBeUndefined();

    // 403 on detail -> 상세와 체크리스트 저장본 삭제
    const r403 = await dispatchFetch('/api/plans/11');
    expect(r403.status).toBe(403);
    expect(await apiCache.match('/api/plans/11')).toBeUndefined();
    expect(await apiCache.match('/api/plans/11/checklist')).toBeUndefined();
  });

  it('CLEAR_PLAN_CACHE 메시지를 받으면 계획 API 캐시를 비운다', async () => {
    const { fakeCaches, dispatchLifecycle } = createSwHarness({
      initialCaches: {
        'enjoytrip-plan-api-v2': { '/api/plans/10': new FakeResponse({ mine: true }) },
      },
    });
    await dispatchLifecycle('message', { data: { type: 'CLEAR_PLAN_CACHE' } });
    expect((await fakeCaches.keys()).includes('enjoytrip-plan-api-v2')).toBe(false);
  });
});

describe('utils/pwa.js 캐시 버전 동기화', () => {
  const origCaches = globalThis.caches;

  afterEach(() => {
    if (origCaches === undefined) delete globalThis.caches;
    else globalThis.caches = origCaches;
  });

  it('PLAN_API_CACHE 버전이 v2 이고 clearOfflinePlanCache 가 현재·이전 계획 캐시를 지운다', async () => {
    expect(PLAN_API_CACHE).toBe('enjoytrip-plan-api-v2');
    const fakeCaches = createFakeCaches({
      'enjoytrip-plan-api-v1': { '/api/plans/1': new FakeResponse({ mine: true }) },
      'enjoytrip-plan-api-v2': { '/api/plans/2': new FakeResponse({ mine: true }) },
      'enjoytrip-shell-v4': { '/': new FakeResponse('shell') },
    });
    globalThis.caches = fakeCaches;

    expect(await isPlanCachedOffline(2)).toBe(true);
    await clearOfflinePlanCache();
    expect(await fakeCaches.keys()).toEqual(['enjoytrip-shell-v4']);
    expect(await isPlanCachedOffline(2)).toBe(false);
  });
});

describe('외부 링크·지도 타일 Referer 점검', () => {
  it('index.html 은 지도 타일 Referer 를 막는 referrer 정책을 두지 않는다', () => {
    expect(INDEX_HTML).not.toMatch(/name=["']referrer["'][^>]*content=["'](?:no-referrer|same-origin)["']/i);
  });

  it('AttractionDetailView 외부 홈페이지 링크는 rel="noopener noreferrer" 를 가진다', () => {
    expect(ATTRACTION_DETAIL_VUE).toContain('target="_blank" rel="noopener noreferrer"');
  });
});
