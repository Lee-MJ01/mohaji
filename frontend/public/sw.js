/*
 * 뭐하지 오프라인 열람용 서비스 워커 (F9 · D5).
 * 원칙:
 * 1) 내 계획 보기 화면(/plans/{id})과 그 API 응답(GET /api/plans/{id} 중 mine=true, 내 계획 상세가 저장된 GET /api/plans/{id}/checklist)만 캐시한다.
 * 2) 로그인 응답(/api/auth/**) 및 그 밖의 API(/api/**)는 절대 캐시하지 않는다.
 * 3) '/'·'/index.html' 탐색은 네트워크 우선(실패 때만 저장본), /assets 등 정적 자원은 저장본 우선으로 응답한다.
 * 4) 로그아웃 메시지(CLEAR_PLAN_CACHE)를 받으면 캐시된 내 계획 API 응답을 모두 비운다.
 */

const SHELL_CACHE = 'enjoytrip-shell-v4'; // v4: '/'·'/index.html' 네트워크 우선, 체크리스트 mine 확인·401/403 캐시 삭제
const PLAN_API_CACHE = 'enjoytrip-plan-api-v2';
const ALLOWED_CACHES = new Set([SHELL_CACHE, PLAN_API_CACHE]);

const PLAN_PAGE_RE = /^\/plans\/\d+\/?$/;
const PLAN_DETAIL_API_RE = /^\/api\/plans\/(\d+)$/;
const PLAN_CHECKLIST_API_RE = /^\/api\/plans\/(\d+)\/checklist$/;

function isPlanViewPage(pathname) {
  return PLAN_PAGE_RE.test(pathname);
}

function isPlanViewApi(pathname) {
  return PLAN_DETAIL_API_RE.test(pathname) || PLAN_CHECKLIST_API_RE.test(pathname);
}

function isShellDocument(pathname) {
  return pathname === '/' || pathname === '/index.html';
}

function isStaticAsset(pathname) {
  return pathname === '/manifest.webmanifest'
    || pathname.startsWith('/assets/')
    || pathname.startsWith('/icons/');
}

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(SHELL_CACHE)
      .then((cache) => cache.addAll(['/', '/manifest.webmanifest', '/icons/icon.svg']))
      .catch(() => {})
      .then(() => self.skipWaiting()),
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => !ALLOWED_CACHES.has(k)).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener('message', (event) => {
  if (event.data?.type === 'CLEAR_PLAN_CACHE') {
    event.waitUntil(caches.delete(PLAN_API_CACHE));
  }
});

async function isMyPlanCached(cache, detailUrl) {
  const cached = await cache.match(detailUrl);
  if (!cached) return false;
  const data = await cached.clone().json().catch(() => null);
  return Boolean(data && data.mine === true);
}

async function handlePlanApi(request, pathname) {
  const cache = await caches.open(PLAN_API_CACHE);
  const detailMatch = PLAN_DETAIL_API_RE.exec(pathname);
  const checklistMatch = PLAN_CHECKLIST_API_RE.exec(pathname);
  const planId = detailMatch?.[1] ?? checklistMatch?.[1];
  const detailUrl = new URL(`/api/plans/${planId}`, request.url).href;
  const checklistUrl = new URL(`/api/plans/${planId}/checklist`, request.url).href;

  try {
    const response = await fetch(request);
    if (response && (response.status === 401 || response.status === 403)) {
      await cache.delete(request);
      await cache.delete(detailUrl);
      await cache.delete(checklistUrl);
      return response;
    }
    if (response && response.ok && response.status === 200) {
      if (detailMatch) {
        // 내 계획(mine === true) 응답만 오프라인 캐시에 저장한다
        const data = await response.clone().json().catch(() => null);
        if (data && data.mine === true) {
          await cache.put(request, response.clone());
        } else {
          await cache.delete(request);
          await cache.delete(checklistUrl);
        }
      } else if (checklistMatch) {
        // 체크리스트도 계획 상세가 내 계획(mine === true)으로 저장돼 있을 때만 저장한다
        if (await isMyPlanCached(cache, detailUrl)) {
          await cache.put(request, response.clone());
        } else {
          await cache.delete(request);
        }
      }
    }
    return response;
  } catch {
    if (checklistMatch && !(await isMyPlanCached(cache, detailUrl))) {
      await cache.delete(request);
      return new Response(JSON.stringify({ message: '오프라인 상태라 저장된 일정을 찾지 못했어요.' }), {
        status: 503,
        headers: { 'Content-Type': 'application/json;charset=utf-8' },
      });
    }
    const cached = await cache.match(request);
    if (cached) return cached;
    return new Response(JSON.stringify({ message: '오프라인 상태라 저장된 일정을 찾지 못했어요.' }), {
      status: 503,
      headers: { 'Content-Type': 'application/json;charset=utf-8' },
    });
  }
}

async function handleShellNavigation(request) {
  const cache = await caches.open(SHELL_CACHE);
  try {
    const response = await fetch(request);
    if (response && response.ok && response.status === 200) {
      await cache.put('/', response.clone());
    }
    return response;
  } catch {
    const cached = (await cache.match(request)) || (await cache.match('/'));
    if (cached) return cached;
    return new Response('오프라인 상태예요. 인터넷에 연결된 뒤 다시 열어 주세요.', {
      status: 503,
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
    });
  }
}

async function handleShellAsset(request) {
  const cache = await caches.open(SHELL_CACHE);
  const cached = await cache.match(request);
  if (cached) return cached;
  const response = await fetch(request);
  if (response && response.ok && response.status === 200) {
    await cache.put(request, response.clone());
  }
  return response;
}

self.addEventListener('fetch', (event) => {
  const { request } = event;
  if (request.method !== 'GET') return;

  const url = new URL(request.url);
  if (url.origin !== self.location.origin) return;

  // 1) 내 계획 보기 API만 캐시 — 로그인·다른 API는 절대 가로채지 않는다
  if (url.pathname.startsWith('/api/')) {
    if (isPlanViewApi(url.pathname)) {
      event.respondWith(handlePlanApi(request, url.pathname));
    }
    return;
  }

  // 2) '/'·'/index.html' 및 내 계획 보기 화면(/plans/{id}) 탐색 요청 — 네트워크 우선, 실패 때만 저장본
  if (isShellDocument(url.pathname) || (request.mode === 'navigate' && isPlanViewPage(url.pathname))) {
    event.respondWith(handleShellNavigation(request));
    return;
  }

  // 3) 앱 셸 정적 자원(/assets, /icons, manifest)만 저장본 우선으로 캐시한다
  if (isStaticAsset(url.pathname)) {
    event.respondWith(handleShellAsset(request));
  }
});
