/**
 * 세션 만료로 강제 전환될 때 작성 중이던 내용을 sessionStorage 에 임시 보관하고,
 * 같은 아이디로 같은 화면에 다시 오면 되살린다.
 * - 1시간이 지나면 버린다.
 * - 다른 아이디로 로그인하면 불러오지 않고 지운다.
 * - 로그아웃을 직접 누르거나 탈퇴하면 모두 지운다.
 */

export const DRAFT_STORAGE_PREFIX = 'mohaji.sessionDraft:';
export const DRAFT_TTL_MS = 60 * 60 * 1000; // 1시간

const activeCapturers = new Set();

function defaultStorage() {
  try {
    return typeof sessionStorage !== 'undefined' ? sessionStorage : null;
  } catch {
    return null;
  }
}

export function draftStorageKey(scope) {
  return `${DRAFT_STORAGE_PREFIX}${scope}`;
}

/** 현재 열린 작성 화면의 임시 보관 공급자를 등록한다. 반환값은 해제 함수. */
export function registerDraftCapturer(capturer) {
  if (typeof capturer !== 'function') return () => {};
  activeCapturers.add(capturer);
  return () => {
    activeCapturers.delete(capturer);
  };
}

/** 테스트 전용: 등록된 공급자를 모두 비운다 */
export function clearDraftCapturers() {
  activeCapturers.clear();
}

export function saveSessionDraft(scope, userId, data, options = {}) {
  if (!scope || !userId || data == null) return false;
  const storage = options.storage !== undefined ? options.storage : defaultStorage();
  const now = options.now ?? (() => Date.now());
  if (!storage) return false;
  try {
    const payload = {
      v: 1,
      userId: String(userId),
      savedAt: now(),
      data,
    };
    storage.setItem(draftStorageKey(scope), JSON.stringify(payload));
    return true;
  } catch {
    return false;
  }
}

/** 세션 만료 강제 전환 직전 호출: 열린 작성 화면의 저장 안 한 내용을 sessionStorage 에 기록한다 */
export function captureActiveDrafts(userId, options = {}) {
  if (!userId) return 0;
  const storage = options.storage !== undefined ? options.storage : defaultStorage();
  const now = options.now ?? (() => Date.now());
  if (!storage) return 0;
  let saved = 0;
  for (const capture of [...activeCapturers]) {
    try {
      const entry = capture();
      if (!entry || !entry.scope || entry.data == null) continue;
      if (saveSessionDraft(entry.scope, userId, entry.data, { storage, now })) {
        saved += 1;
      }
    } catch {
      // 개별 화면 초안 저장 오류가 세션 만료 전환을 막지 않게 한다
    }
  }
  return saved;
}

export function removeSessionDraft(scope, options = {}) {
  if (!scope) return;
  const storage = options.storage !== undefined ? options.storage : defaultStorage();
  if (!storage) return;
  try {
    storage.removeItem(draftStorageKey(scope));
  } catch {
    // 저장소 접근 불가 무시
  }
}

/**
 * 저장된 초안을 읽는다.
 * - 1시간이 지났거나 깨진 값이면 지우고 null
 * - 비로그인(!currentUserId)이면 지우지 않고 null (다시 로그인한 뒤 되살릴 수 있게)
 * - 다른 아이디(currentUserId !== draft.userId)이면 지우고 null
 * - 같은 아이디면 data 반환
 */
export function readSessionDraft(scope, currentUserId, options = {}) {
  if (!scope) return null;
  const storage = options.storage !== undefined ? options.storage : defaultStorage();
  const now = options.now ?? (() => Date.now());
  if (!storage) return null;
  const key = draftStorageKey(scope);
  let raw;
  try {
    raw = storage.getItem(key);
  } catch {
    return null;
  }
  if (!raw) return null;
  let parsed;
  try {
    parsed = JSON.parse(raw);
  } catch {
    removeSessionDraft(scope, { storage });
    return null;
  }
  if (!parsed || parsed.v !== 1 || !parsed.userId || typeof parsed.savedAt !== 'number' || parsed.data == null) {
    removeSessionDraft(scope, { storage });
    return null;
  }
  if (now() - parsed.savedAt > DRAFT_TTL_MS) {
    removeSessionDraft(scope, { storage });
    return null;
  }
  if (!currentUserId) {
    return null;
  }
  if (String(parsed.userId) !== String(currentUserId)) {
    removeSessionDraft(scope, { storage });
    return null;
  }
  return parsed.data;
}

function listDraftKeys(storage) {
  const keys = [];
  if (!storage) return keys;
  try {
    if (typeof storage.length === 'number' && typeof storage.key === 'function') {
      for (let i = 0; i < storage.length; i += 1) {
        const k = storage.key(i);
        if (k && k.startsWith(DRAFT_STORAGE_PREFIX)) keys.push(k);
      }
    } else if (storage._map instanceof Map) {
      for (const k of storage._map.keys()) {
        if (String(k).startsWith(DRAFT_STORAGE_PREFIX)) keys.push(String(k));
      }
    }
  } catch {
    // 무시
  }
  return keys;
}

/** 모든 세션 만료 임시 초안을 지운다 (직접 로그아웃·탈퇴·계정 전환 시) */
export function clearAllSessionDrafts(options = {}) {
  const storage = options.storage !== undefined ? options.storage : defaultStorage();
  if (!storage) return;
  for (const key of listDraftKeys(storage)) {
    try {
      storage.removeItem(key);
    } catch {
      // 무시
    }
  }
}

/** 다른 아이디의 임시 초안과 1시간이 지난 초안을 지운다 */
export function clearOtherUserDrafts(currentUserId, options = {}) {
  const storage = options.storage !== undefined ? options.storage : defaultStorage();
  const now = options.now ?? (() => Date.now());
  if (!storage) return;
  for (const key of listDraftKeys(storage)) {
    try {
      const raw = storage.getItem(key);
      if (!raw) continue;
      const parsed = JSON.parse(raw);
      const expired = !parsed || typeof parsed.savedAt !== 'number' || now() - parsed.savedAt > DRAFT_TTL_MS;
      const otherUser = !currentUserId || !parsed?.userId || String(parsed.userId) !== String(currentUserId);
      if (expired || otherUser) {
        storage.removeItem(key);
      }
    } catch {
      try { storage.removeItem(key); } catch { /* 무시 */ }
    }
  }
}
