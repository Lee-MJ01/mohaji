/**
 * 탭 간 로그인 상태 동기화 유틸 (BroadcastChannel 우선, 없으면 localStorage + storage 이벤트).
 * - BroadcastChannel 전송 및 구독자 전달 형식: { type: 'login' | 'logout', userId?, at }
 * - localStorage 폴백 저장 형식: { type: 'login' | 'logout', userId?, at, tabId }
 *   (tabId는 같은 탭의 storage 이벤트를 무시하기 위한 임시 식별자이며 HTTP 세션 ID와 무관, 구독자 전달 시 제거)
 * 비밀번호·세션 ID·토큰 등 비밀 값은 절대 담지 않는다.
 */

export const USER_AUTH_CHANNEL = 'mohaji-auth';
export const ADMIN_AUTH_CHANNEL = 'mohaji-admin-auth';
export const USER_RELOAD_NOTICE_KEY = 'mohaji:auth-sync-notice';
export const ADMIN_RELOAD_NOTICE_KEY = 'mohaji:admin-auth-sync-notice';

let authReloading = false;

/** 다른 탭의 인증 변경으로 페이지를 새로 여는 중임을 표시한다 (중복 reload·beforeunload 차단 방지) */
export function markAuthReloading() {
  authReloading = true;
}

/** 인증 변경에 따른 페이지 새로 열기가 진행 중인지 반환한다 */
export function isAuthReloading() {
  return authReloading;
}

/** 테스트 전용: 전역 reload 진행 플래그를 초기화한다 */
export function resetAuthReloading() {
  authReloading = false;
}

/** 로그인 후 돌아갈 주소 : 내부 경로(/ 로 시작, // 아님)만 허용 — 오픈 리다이렉트 방지 */
export function safeRedirect(value) {
  return typeof value === 'string' && value.startsWith('/') && !value.startsWith('//') ? value : '/';
}

/** 라우터가 있으면 로그인 route의 실제 URL을 구하고, 없으면 기본 로그인 경로로 폴백한다 */
export function resolveLoginUrl(router, redirectPath, fallbackBase) {
  const target = redirectPath ? { name: 'login', query: { redirect: redirectPath } } : { name: 'login' };
  if (router && typeof router.resolve === 'function') {
    try {
      const resolved = router.resolve(target);
      if (resolved?.href) return resolved.href;
    } catch {
      // 폴백 사용
    }
  }
  return redirectPath
    ? `${fallbackBase}?redirect=${encodeURIComponent(redirectPath)}`
    : fallbackBase;
}

let tabSeq = 0;
function makeTabId() {
  tabSeq += 1;
  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}-${tabSeq}`;
}

function normalizeMessage(raw, selfTabId) {
  if (!raw || typeof raw !== 'object') return null;
  if (raw.type !== 'login' && raw.type !== 'logout') return null;
  if (raw.tabId && raw.tabId === selfTabId) return null;
  const msg = { type: raw.type, at: typeof raw.at === 'number' ? raw.at : Date.now() };
  if (raw.userId != null && raw.userId !== '') {
    msg.userId = String(raw.userId);
  }
  return msg;
}

/**
 * @param {string} channel 채널 이름 (예: 'mohaji-auth', 'mohaji-admin-auth')
 * @param {object} [options] 테스트 주입용 옵션 ({ BroadcastChannel, win, storage, tabId, now })
 */
export function createAuthSync(channel, options = {}) {
  const win = 'win' in options ? options.win : (typeof window !== 'undefined' ? window : null);
  const storage = 'storage' in options ? options.storage : (() => {
    try {
      return win?.localStorage ?? null;
    } catch {
      return null;
    }
  })();
  const BC = 'BroadcastChannel' in options
    ? options.BroadcastChannel
    : (win?.BroadcastChannel ?? (typeof BroadcastChannel === 'function' ? BroadcastChannel : null));
  const tabId = options.tabId ?? makeTabId();
  const now = options.now ?? (() => Date.now());
  const storageKey = `${channel}:event`;

  const handlers = new Set();
  let closed = false;
  let bc = null;
  let useBc = false;

  const dispatch = (raw) => {
    if (closed) return;
    const msg = normalizeMessage(raw, tabId);
    if (!msg) return;
    for (const fn of [...handlers]) {
      try {
        fn(msg);
      } catch {
        // 개별 구독자 오류가 다른 구독자를 막지 않게 한다
      }
    }
  };

  const onBcMessage = (event) => {
    dispatch(event?.data);
  };

  const onStorage = (event) => {
    if (!event || event.key !== storageKey || !event.newValue) return;
    try {
      dispatch(JSON.parse(event.newValue));
    } catch {
      // 잘못된 JSON 무시
    }
  };

  if (typeof BC === 'function') {
    try {
      bc = new BC(channel);
      if (typeof bc.addEventListener === 'function') {
        bc.addEventListener('message', onBcMessage);
      } else {
        bc.onmessage = onBcMessage;
      }
      useBc = true;
    } catch {
      bc = null;
      useBc = false;
    }
  }

  if (!useBc && win && typeof win.addEventListener === 'function') {
    win.addEventListener('storage', onStorage);
  }

  return {
    notify(type, userId) {
      if (closed) return;
      if (type !== 'login' && type !== 'logout') return;
      const payload = { type, at: now() };
      if (userId != null && userId !== '') {
        payload.userId = String(userId);
      }
      if (useBc && bc) {
        try {
          bc.postMessage(payload);
        } catch {
          // 닫힌 채널 등 무시
        }
        return;
      }
      if (storage && typeof storage.setItem === 'function') {
        try {
          // localStorage 저장 형식에는 자기 탭 storage 이벤트 필터링용 tabId를 포함한다 (구독자 전달 전 제거)
          storage.setItem(storageKey, JSON.stringify({ ...payload, tabId }));
        } catch {
          // 저장소 접근 불가 무시
        }
      }
    },

    subscribe(handler) {
      if (typeof handler !== 'function') return () => {};
      handlers.add(handler);
      return () => {
        handlers.delete(handler);
      };
    },

    close() {
      if (closed) return;
      closed = true;
      handlers.clear();
      if (useBc && bc) {
        try {
          if (typeof bc.removeEventListener === 'function') {
            bc.removeEventListener('message', onBcMessage);
          } else {
            bc.onmessage = null;
          }
          bc.close?.();
        } catch {
          // 무시
        }
        bc = null;
      } else if (win && typeof win.removeEventListener === 'function') {
        win.removeEventListener('storage', onStorage);
      }
    },
  };
}

/**
 * 탭이 다시 보일 때(visibilitychange -> visible) 최소 간격(minIntervalMs)을 지켜 check 를 실행한다.
 */
export function watchVisibility(check, options = {}) {
  const {
    minIntervalMs = 5000,
    doc = typeof document !== 'undefined' ? document : null,
    now = () => Date.now(),
  } = options;

  if (!doc || typeof doc.addEventListener !== 'function' || typeof check !== 'function') {
    return () => {};
  }

  let lastCheckedAt = -Infinity;
  let inFlight = false;

  const onVisibility = () => {
    if (doc.visibilityState !== 'visible') return;
    const current = now();
    if (current - lastCheckedAt < minIntervalMs) return;
    if (inFlight) return;
    lastCheckedAt = current;
    inFlight = true;
    try {
      const res = check();
      if (res && typeof res.finally === 'function') {
        res.catch(() => {}).finally(() => {
          inFlight = false;
        });
      } else {
        inFlight = false;
      }
    } catch {
      inFlight = false;
    }
  };

  doc.addEventListener('visibilitychange', onVisibility);
  return () => {
    doc.removeEventListener('visibilitychange', onVisibility);
  };
}

function defaultSessionStorage() {
  try {
    return typeof sessionStorage !== 'undefined' ? sessionStorage : null;
  } catch {
    return null;
  }
}

export function saveReloadNotice(key, message, storage = defaultSessionStorage()) {
  if (!storage || !message) return;
  try {
    storage.setItem(key, message);
  } catch {
    // 저장소 접근 불가 무시
  }
}

export function consumeReloadNotice(key, storage = defaultSessionStorage()) {
  if (!storage) return null;
  try {
    const msg = storage.getItem(key);
    if (msg) {
      storage.removeItem(key);
      return msg;
    }
  } catch {
    // 저장소 접근 불가 무시
  }
  return null;
}
