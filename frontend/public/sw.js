/*
 * 뭐하지 오프라인 열람용 서비스 워커 (F9 · D5).
 * 원칙:
 * 1) 내 계획 보기 화면(/plans/{id})과 그 API 응답(GET /api/plans/{id} 중 mine=true, GET /api/plans/{id}/checklist)만 캐시한다.
 * 2) 로그인 응답(/api/auth/**) 및 그 밖의 API(/api/**)는 절대 캐시하지 않는다.
 * 3) 로그아웃 메시지(CLEAR_PLAN_CACHE)를 받으면 캐시된 내 계획 API 응답을 모두 비운다.
 */

const SHELL_CACHE = 'enjoytrip-shell-v2'; // v2: 뭐하지 로고·아이콘으로 바뀜
const PLAN_API_CACHE = 'enjoytrip-plan-api-v1';
const ALLOWED_CACHES = new Set([SHELL_CACHE, PLAN_API_CACHE]);

const PLAN_PAGE_RE = /^\/plans\/\d+\/?$/;
const PLAN_DETAIL_API_RE = /^\/api\/plans\/\d+$/;
const PLAN_CHECKLIST_API_RE = /^\/api\/plans\/\d+\/checklist$/;

function isPlanViewPage(pathname) {
  return PLAN_PAGE_RE.test(pathname);
}

function isPlanViewApi(pathname) {
  return PLAN_DETAIL_API_RE.test(pathname) || PLAN_CHECKLIST_API_RE.test(pathname);
}

function isAppShellAsset(pathname) {
  return pathname === '/'
    || pathname === '/index.html'
    || pathname === '/manifest.webmanifest'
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

async function handlePlanApi(request, pathname) {
  const cache = await caches.open(PLAN_API_CACHE);
  try {
    const response = await fetch(request);
    if (response && response.ok && response.status === 200) {
      if (PLAN_DETAIL_API_RE.test(pathname)) {
        // 내 계획(mine === true) 응답만 오프라인 캐시에 저장한다
        const data = await response.clone().json().catch(() => null);
        if (data && data.mine === true) {
          await cache.put(request, response.clone());
        } else {
          await cache.delete(request);
        }
      } else {
        await cache.put(request, response.clone());
      }
    }
    return response;
  } catch {
    const cached = await cache.match(request);
    if (cached) return cached;
    return new Response(JSON.stringify({ message: '오프라인 상태라 저장된 일정을 찾지 못했어요.' }), {
      status: 503,
      headers: { 'Content-Type': 'application/json;charset=utf-8' },
    });
  }
}

async function handlePlanNavigation(request) {
  const cache = await caches.open(SHELL_CACHE);
  try {
    const response = await fetch(request);
    if (response && response.ok && response.status === 200) {
      await cache.put('/', response.clone());
    }
    return response;
  } catch {
    const cached = await cache.match('/');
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

  // 2) 내 계획 보기 화면(/plans/{id}) 탐색 요청 — 오프라인 시 저장된 앱 셸 제공
  if (request.mode === 'navigate' && isPlanViewPage(url.pathname)) {
    event.respondWith(handlePlanNavigation(request));
    return;
  }

  // 3) 앱 셸 정적 자원(/assets, /icons, manifest)만 캐시해 오프라인에서도 계획 화면이 열리게 한다
  if (isAppShellAsset(url.pathname)) {
    event.respondWith(handleShellAsset(request));
  }
});
