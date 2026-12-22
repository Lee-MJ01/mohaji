import { GUEST_KEY } from '@/utils/guestPlan';
import { TASTE_PENDING_KEY } from '@/utils/tastePending';

/** 개인정보가 담길 수 있는 브라우저 저장소 키 */
export const RECENT_ENDPOINTS_KEY = 'enjoytrip.plan.endpoints';
export const AI_GUEST_CONV_KEY = 'enjoytrip.aiGuestConv';
export const LAST_USER_KEY = 'mohaji.lastUserId';

function defaultLocalStorage() {
  try {
    return typeof localStorage !== 'undefined' ? localStorage : null;
  } catch {
    return null;
  }
}

function defaultSessionStorage() {
  try {
    return typeof sessionStorage !== 'undefined' ? sessionStorage : null;
  } catch {
    return null;
  }
}

function safeRemove(storage, key) {
  if (!storage || !key) return;
  try {
    storage.removeItem(key);
  } catch {
    // 저장소 접근 불가 무시
  }
}

/**
 * 로그아웃·탈퇴·계정 전환 때 개인정보가 담긴 브라우저 저장소를 비운다.
 * - 최근 출발지·귀가지 (EndpointPicker RECENT_KEY)
 * - 비회원 임시 계획 (GUEST_KEY)
 * - AI 대화 id (AI_GUEST_CONV_KEY)
 * - 여행 취향 임시 답 (TASTE_PENDING_KEY)
 */
export function clearPersonalBrowserStorage(options = {}) {
  const local = options.localStorage !== undefined ? options.localStorage : defaultLocalStorage();
  const session = options.sessionStorage !== undefined ? options.sessionStorage : defaultSessionStorage();
  safeRemove(local, RECENT_ENDPOINTS_KEY);
  safeRemove(local, GUEST_KEY);
  safeRemove(session, AI_GUEST_CONV_KEY);
  safeRemove(session, TASTE_PENDING_KEY);
}

/** 계정 전환 판별용 마지막 로그인 아이디 (세션 저장소에만 두고 로그아웃·탈퇴 시 삭제) */
export function getLastUserId(storage = defaultSessionStorage()) {
  if (!storage) return null;
  try {
    return storage.getItem(LAST_USER_KEY) || null;
  } catch {
    return null;
  }
}

export function setLastUserId(userId, storage = defaultSessionStorage()) {
  if (!storage || !userId) return;
  try {
    storage.setItem(LAST_USER_KEY, String(userId));
  } catch {
    // 저장소 접근 불가 무시
  }
}

export function clearLastUserId(storage = defaultSessionStorage()) {
  safeRemove(storage, LAST_USER_KEY);
}
