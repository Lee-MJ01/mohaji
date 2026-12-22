import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';

vi.mock('@/api/auth', () => ({
  authApi: { session: vi.fn(), login: vi.fn(), logout: vi.fn() },
}));
vi.mock('@/admin/api/adminApi', () => ({
  adminAuthApi: { me: vi.fn(), login: vi.fn(), logout: vi.fn() },
  adminApi: {},
}));
vi.mock('@/utils/pwa', () => ({
  clearOfflinePlanCache: vi.fn().mockResolvedValue(undefined),
}));

import { authApi } from '@/api/auth';
import { adminAuthApi } from '@/admin/api/adminApi';
import { clearOfflinePlanCache } from '@/utils/pwa';
import appRouter from '@/router';
import {
  ADMIN_AUTH_CHANNEL,
  ADMIN_RELOAD_NOTICE_KEY,
  USER_AUTH_CHANNEL,
  USER_RELOAD_NOTICE_KEY,
  consumeReloadNotice,
  createAuthSync,
  isAuthReloading,
  markAuthReloading,
  resetAuthReloading,
  saveReloadNotice,
  watchVisibility,
} from '@/utils/authSync';
import { installAuthSync, setAuthSync, useAuthStore } from '@/stores/auth';
import { useBookmarksStore } from '@/stores/bookmarks';
import { useNotificationsStore } from '@/stores/notifications';
import { handleApiError } from '@/utils/apiError';
import { useToastStore } from '@/stores/toast';
import {
  installAdminAuthSync,
  setAdminAuthSync,
  useAdminAuthStore,
} from '@/admin/stores/adminAuth';

/** 여러 탭 간 BroadcastChannel 을 흉내 내는 가짜 구현 (같은 인스턴스에는 전달하지 않음) */
function createFakeBroadcastChannelClass() {
  const channels = new Map();
  return class FakeBroadcastChannel {
    constructor(name) {
      this.name = name;
      this.closed = false;
      this.listeners = new Set();
      this.onmessage = null;
      if (!channels.has(name)) channels.set(name, new Set());
      channels.get(name).add(this);
    }

    addEventListener(type, fn) {
      if (type === 'message') this.listeners.add(fn);
    }

    removeEventListener(type, fn) {
      if (type === 'message') this.listeners.delete(fn);
    }

    postMessage(data) {
      if (this.closed) return;
      const peers = channels.get(this.name);
      if (!peers) return;
      for (const peer of peers) {
        if (peer === this || peer.closed) continue;
        const event = { data: structuredClone(data) };
        if (typeof peer.onmessage === 'function') peer.onmessage(event);
        for (const fn of peer.listeners) fn(event);
      }
    }

    close() {
      this.closed = true;
      channels.get(this.name)?.delete(this);
      this.listeners.clear();
      this.onmessage = null;
    }
  };
}

/** 가짜 router (currentRoute + push/replace spy) */
function makeMockRouter({ name = 'home', fullPath = '/', meta = {}, query = {} } = {}) {
  return {
    currentRoute: { value: { name, fullPath, meta, query } },
    push: vi.fn().mockResolvedValue(undefined),
    replace: vi.fn().mockResolvedValue(undefined),
  };
}

/** 가짜 location (reload + replace spy) */
function makeMockLocation() {
  return {
    reload: vi.fn(),
    replace: vi.fn(),
  };
}

/** 가짜 storage */
function makeMemoryStorage() {
  const map = new Map();
  return {
    getItem: (k) => (map.has(k) ? map.get(k) : null),
    setItem: (k, v) => { map.set(k, String(v)); },
    removeItem: (k) => { map.delete(k); },
    _map: map,
  };
}

/** 가짜 document (visibilitychange 테스트용) */
function makeMockDoc(initialState = 'visible') {
  const target = new EventTarget();
  return {
    visibilityState: initialState,
    addEventListener: target.addEventListener.bind(target),
    removeEventListener: target.removeEventListener.bind(target),
    dispatchVisibility(state) {
      this.visibilityState = state;
      target.dispatchEvent(new Event('visibilitychange'));
    },
  };
}

/** 비동기 경쟁 제어용 deferred promise */
function createDeferred() {
  let resolve;
  let reject;
  const promise = new Promise((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

describe('U1: utils/authSync.js', () => {
  afterEach(() => {
    resetAuthReloading();
  });

  it('BroadcastChannel 경로로 다른 탭에 login/logout 알림을 전달하고 자기 자신은 무시한다', () => {
    const FakeBC = createFakeBroadcastChannelClass();
    const tabA = createAuthSync(USER_AUTH_CHANNEL, { BroadcastChannel: FakeBC, now: () => 1000 });
    const tabB = createAuthSync(USER_AUTH_CHANNEL, { BroadcastChannel: FakeBC, now: () => 2000 });

    const seenA = [];
    const seenB = [];
    tabA.subscribe((m) => seenA.push(m));
    const unsubB = tabB.subscribe((m) => seenB.push(m));

    tabA.notify('login', 'seaview');
    expect(seenA).toEqual([]);
    expect(seenB).toEqual([{ type: 'login', userId: 'seaview', at: 1000 }]);

    tabA.notify('logout');
    expect(seenA).toEqual([]);
    expect(seenB).toEqual([
      { type: 'login', userId: 'seaview', at: 1000 },
      { type: 'logout', at: 1000 },
    ]);

    unsubB();
    tabA.notify('login', 'traveler1');
    expect(seenB).toHaveLength(2);

    tabA.close();
    tabB.close();
  });

  it('BroadcastChannel이 없으면 localStorage + storage 이벤트로 전달하고 같은 tabId 메시지는 무시한다', () => {
    const winA = new EventTarget();
    const winB = new EventTarget();
    const storage = makeMemoryStorage();

    const tabA = createAuthSync('mohaji-auth', {
      BroadcastChannel: null,
      win: winA,
      storage,
      tabId: 'tab-A',
      now: () => 1234,
    });
    const tabB = createAuthSync('mohaji-auth', {
      BroadcastChannel: null,
      win: winB,
      storage,
      tabId: 'tab-B',
      now: () => 5678,
    });

    const seenA = [];
    const seenB = [];
    tabA.subscribe((m) => seenA.push(m));
    tabB.subscribe((m) => seenB.push(m));

    tabA.notify('login', 'traveler1');
    const raw = storage.getItem('mohaji-auth:event');
    expect(raw).toBeTruthy();
    const parsed = JSON.parse(raw);
    expect(parsed).toEqual({ type: 'login', userId: 'traveler1', at: 1234, tabId: 'tab-A' });

    // 같은 탭(winA)에 storage 이벤트가 들어와도 tabId 비교로 무시된다
    const evSelf = Object.assign(new Event('storage'), { key: 'mohaji-auth:event', newValue: raw });
    winA.dispatchEvent(evSelf);
    expect(seenA).toEqual([]);

    // 다른 탭(winB)에는 정상 전달된다 (tabId 는 내부용이라 핸들러 인자에 노출되지 않는다)
    const evOther = Object.assign(new Event('storage'), { key: 'mohaji-auth:event', newValue: raw });
    winB.dispatchEvent(evOther);
    expect(seenB).toEqual([{ type: 'login', userId: 'traveler1', at: 1234 }]);

    // 다른 키는 무시
    const evIrrelevant = Object.assign(new Event('storage'), { key: 'other:event', newValue: raw });
    winB.dispatchEvent(evIrrelevant);
    expect(seenB).toHaveLength(1);

    tabA.close();
    tabB.close();
  });

  it('watchVisibility는 탭이 보일 때만 실행하고 5초 간격 제한을 지킨다', () => {
    let time = 10000;
    const doc = makeMockDoc('hidden');
    const check = vi.fn();
    const stop = watchVisibility(check, { minIntervalMs: 5000, doc, now: () => time });

    doc.dispatchVisibility('hidden');
    expect(check).not.toHaveBeenCalled();

    doc.dispatchVisibility('visible');
    expect(check).toHaveBeenCalledTimes(1);

    // 4.9초 뒤에는 건너뛴다
    time += 4900;
    doc.dispatchVisibility('visible');
    expect(check).toHaveBeenCalledTimes(1);

    // 5초 지나면 다시 실행
    time += 100;
    doc.dispatchVisibility('visible');
    expect(check).toHaveBeenCalledTimes(2);

    // 정리 후에는 호출 안 됨
    stop();
    time += 10000;
    doc.dispatchVisibility('visible');
    expect(check).toHaveBeenCalledTimes(2);
  });

  it('saveReloadNotice / consumeReloadNotice는 문구를 한 번만 읽고 지우고, markAuthReloading은 전역 상태를 토글한다', () => {
    const storage = makeMemoryStorage();
    saveReloadNotice(USER_RELOAD_NOTICE_KEY, '안내 문구', storage);
    expect(consumeReloadNotice(USER_RELOAD_NOTICE_KEY, storage)).toBe('안내 문구');
    expect(consumeReloadNotice(USER_RELOAD_NOTICE_KEY, storage)).toBeNull();

    expect(isAuthReloading()).toBe(false);
    markAuthReloading();
    expect(isAuthReloading()).toBe(true);
    resetAuthReloading();
    expect(isAuthReloading()).toBe(false);
  });
});

describe('U2: 사용자 auth store 동기화 · 401 처리', () => {
  let pinia;

  beforeEach(() => {
    pinia = createPinia();
    setActivePinia(pinia);
    vi.clearAllMocks();
    localStorage.clear();
    sessionStorage.clear();
    clearOfflinePlanCache.mockResolvedValue(undefined);
    setAuthSync(null);
    resetAuthReloading();
  });

  afterEach(() => {
    setAuthSync(null);
    resetAuthReloading();
  });

  it('login / logout 성공 시 비밀 값 없이 { type, userId? } 알림을 보내고, API 실패 시 알림을 보내지 않는다', async () => {
    const notify = vi.fn();
    setAuthSync({ notify, subscribe: () => () => {}, close: () => {} });

    authApi.login.mockRejectedValueOnce(new Error('401'));
    const auth = useAuthStore();
    await expect(auth.login('traveler1', 'wrong')).rejects.toThrow('401');
    expect(notify).not.toHaveBeenCalled();

    authApi.login.mockResolvedValueOnce({ userId: 'traveler1', userName: '여행자' });
    await auth.login('traveler1', 'secret-pw');
    expect(notify).toHaveBeenCalledWith('login', 'traveler1');

    authApi.logout.mockRejectedValueOnce(new Error('500'));
    await expect(auth.logout()).rejects.toThrow('500');
    expect(notify).toHaveBeenCalledTimes(1);

    authApi.logout.mockResolvedValueOnce({ message: '로그아웃했어요.' });
    await auth.logout();
    expect(notify).toHaveBeenCalledWith('logout');
    expect(auth.isLoggedIn).toBe(false);
  });

  it('logout 수신(보호 화면): 오프라인 캐시 삭제 후 location.replace 호출, router.push 미호출, 재알림 없음', async () => {
    const notify = vi.fn();
    setAuthSync({ notify, subscribe: () => () => {}, close: () => {} });

    const callOrder = [];
    clearOfflinePlanCache.mockImplementation(async () => {
      callOrder.push('clearCache');
    });
    const location = makeMockLocation();
    location.replace.mockImplementation(() => {
      callOrder.push(`replace:reloading=${isAuthReloading()}`);
    });
    const storage = makeMemoryStorage();

    const auth = useAuthStore();
    auth.user = { userId: 'traveler1' };
    auth.loaded = true;
    const router = makeMockRouter({ name: 'plan-edit', fullPath: '/plans/5/edit', meta: { requiresAuth: true } });

    await auth.applyRemoteAuth({ type: 'logout', at: 100 }, router, { location, storage });

    expect(router.push).not.toHaveBeenCalled();
    expect(location.reload).not.toHaveBeenCalled();
    expect(location.replace).toHaveBeenCalledWith('/members/login?redirect=%2Fplans%2F5%2Fedit');
    expect(callOrder).toEqual(['clearCache', 'replace:reloading=true']);
    expect(storage.getItem(USER_RELOAD_NOTICE_KEY)).toBe('다른 탭에서 로그아웃해서 이 탭도 로그아웃했어요.');
    expect(notify).not.toHaveBeenCalled();
  });

  it('logout 수신(공개 화면): 오프라인 캐시 삭제 후 location.reload 호출, router.push·replace 미호출', async () => {
    const callOrder = [];
    clearOfflinePlanCache.mockImplementation(async () => {
      callOrder.push('clearCache');
    });
    const location = makeMockLocation();
    location.reload.mockImplementation(() => {
      callOrder.push('reload');
    });
    const storage = makeMemoryStorage();

    const auth = useAuthStore();
    auth.user = { userId: 'traveler1' };
    auth.loaded = true;
    const router = makeMockRouter({ name: 'plan-view', fullPath: '/plans/12', meta: {} });

    await auth.applyRemoteAuth({ type: 'logout', at: 100 }, router, { location, storage });

    expect(router.push).not.toHaveBeenCalled();
    expect(location.replace).not.toHaveBeenCalled();
    expect(location.reload).toHaveBeenCalledTimes(1);
    expect(callOrder).toEqual(['clearCache', 'reload']);
    expect(storage.getItem(USER_RELOAD_NOTICE_KEY)).toBe('다른 탭에서 로그아웃해서 이 탭도 로그아웃했어요.');
  });

  it('다른 계정 login 수신(로그인 상태): clearOfflinePlanCache 후 reload 호출, 다음 부팅 시 토스트 1회 표시', async () => {
    const callOrder = [];
    clearOfflinePlanCache.mockImplementation(async () => {
      callOrder.push('clearCache');
    });
    const auth = useAuthStore();
    auth.user = { userId: 'traveler1' };
    auth.loaded = true;
    const router = makeMockRouter({ name: 'home', fullPath: '/' });
    const reload = vi.fn(() => {
      callOrder.push(`reload:reloading=${isAuthReloading()}`);
    });
    const storage = makeMemoryStorage();

    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 200 }, router, { reload, storage });

    expect(reload).toHaveBeenCalledTimes(1);
    expect(callOrder).toEqual(['clearCache', 'reload:reloading=true']);
    expect(storage.getItem(USER_RELOAD_NOTICE_KEY)).toBe(
      '다른 탭에서 다른 계정으로 로그인해서 이 탭도 바뀌었어요.',
    );

    // 새로고침 후 installAuthSync가 안내 문구를 토스트로 한 번 보여 주고 지운다
    resetAuthReloading();
    const nextPinia = createPinia();
    setActivePinia(nextPinia);
    const cleanup = installAuthSync(nextPinia, router, {
      sync: { notify: vi.fn(), subscribe: () => () => {}, close: () => {} },
      storage,
      doc: makeMockDoc(),
    });
    expect(useToastStore(nextPinia).items.at(-1)?.message).toBe(
      '다른 탭에서 다른 계정으로 로그인해서 이 탭도 바뀌었어요.',
    );
    expect(storage.getItem(USER_RELOAD_NOTICE_KEY)).toBeNull();
    cleanup();
  });

  it('다른 계정 login 수신(비로그인 상태): 새로고침 없이 session 반영 + 토스트, 로그인 화면이면 safeRedirect로 이동', async () => {
    authApi.session.mockResolvedValue({ userId: 'seaview', userName: '바다' });
    const auth = useAuthStore();
    auth.user = null;
    auth.loaded = true;
    const router = makeMockRouter({ name: 'login', fullPath: '/members/login?redirect=/plans', query: { redirect: '/plans' } });
    const reload = vi.fn();

    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 300 }, router, { reload });

    expect(reload).not.toHaveBeenCalled();
    expect(authApi.session).toHaveBeenCalledTimes(1);
    expect(auth.user).toEqual({ userId: 'seaview', userName: '바다' });
    expect(useToastStore().items.at(-1)?.message).toBe('다른 탭에서 로그인했어요.');
    expect(router.replace).toHaveBeenCalledWith('/plans');

    // 오픈 리다이렉트 방어 확인
    auth.user = null;
    const evilRouter = makeMockRouter({ name: 'login', fullPath: '/members/login', query: { redirect: '//evil.com' } });
    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 301 }, evilRouter, { reload });
    expect(evilRouter.replace).toHaveBeenCalledWith('/');
  });

  it('비로그인 탭 원격 login 시 204(null)·401·네트워크 오류 응답이면 user 미반영 및 토스트 없음', async () => {
    const auth = useAuthStore();
    auth.user = null;
    auth.loaded = true;
    const router = makeMockRouter({ name: 'login', fullPath: '/members/login', query: { redirect: '/plans' } });

    // 204 No Content -> null
    authApi.session.mockResolvedValueOnce(null);
    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 1 }, router);
    expect(auth.user).toBeNull();
    expect(useToastStore().items).toHaveLength(0);
    expect(router.replace).not.toHaveBeenCalled();

    // 401
    authApi.session.mockRejectedValueOnce(Object.assign(new Error('401'), { status: 401 }));
    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 2 }, router);
    expect(auth.user).toBeNull();
    expect(useToastStore().items).toHaveLength(0);

    // 네트워크 오류
    authApi.session.mockRejectedValueOnce(new Error('Network Error'));
    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 3 }, router);
    expect(auth.user).toBeNull();
    expect(useToastStore().items).toHaveLength(0);
  });

  it('조회 중 원격 로그아웃이 도착하면 뒤늦게 도착한 옛 로그인 응답을 무시한다', async () => {
    const pendingSession = createDeferred();
    authApi.session.mockReturnValueOnce(pendingSession.promise);

    const auth = useAuthStore();
    auth.user = null;
    auth.loaded = true;
    const router = makeMockRouter({ name: 'home', fullPath: '/' });

    // 1) 원격 login 수신 -> session 조회 시작
    const loginPromise = auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 10 }, router);

    // 2) 응답 전 원격 logout 도착 (비로그인 상태여도 authEpoch 증가)
    await auth.applyRemoteAuth({ type: 'logout', at: 20 }, router);

    // 3) 옛 로그인 조회 응답이 뒤늦게 도착
    pendingSession.resolve({ userId: 'seaview', userName: '바다' });
    await loginPromise;

    expect(auth.user).toBeNull();
    expect(useToastStore().items).toHaveLength(0);
  });

  it('연속 원격 로그인(A→B)에서 A 먼저/B 먼저 어느 순서로 응답이 도착해도 최종 계정은 B다', async () => {
    const router = makeMockRouter({ name: 'home', fullPath: '/' });

    // 1) A 먼저 도착, B 나중에 도착
    const auth1 = useAuthStore();
    auth1.user = null;
    auth1.loaded = true;
    const reqA1 = createDeferred();
    const reqB1 = createDeferred();
    authApi.session
      .mockReturnValueOnce(reqA1.promise)
      .mockReturnValueOnce(reqB1.promise);

    const pA1 = auth1.applyRemoteAuth({ type: 'login', userId: 'userA', at: 10 }, router);
    const pB1 = auth1.applyRemoteAuth({ type: 'login', userId: 'userB', at: 20 }, router);

    reqA1.resolve({ userId: 'userA', userName: 'A' });
    await pA1;
    expect(auth1.user).toBeNull();

    reqB1.resolve({ userId: 'userB', userName: 'B' });
    await pB1;
    expect(auth1.user).toEqual({ userId: 'userB', userName: 'B' });
    expect(useToastStore().items).toHaveLength(1);

    // 2) B 먼저 도착, A 나중에 도착
    const pinia2 = createPinia();
    setActivePinia(pinia2);
    const auth2 = useAuthStore(pinia2);
    auth2.user = null;
    auth2.loaded = true;
    const reqA2 = createDeferred();
    const reqB2 = createDeferred();
    authApi.session
      .mockReturnValueOnce(reqA2.promise)
      .mockReturnValueOnce(reqB2.promise);

    const pA2 = auth2.applyRemoteAuth({ type: 'login', userId: 'userA', at: 30 }, router, { pinia: pinia2 });
    const pB2 = auth2.applyRemoteAuth({ type: 'login', userId: 'userB', at: 40 }, router, { pinia: pinia2 });

    reqB2.resolve({ userId: 'userB', userName: 'B' });
    await pB2;
    expect(auth2.user).toEqual({ userId: 'userB', userName: 'B' });

    reqA2.resolve({ userId: 'userA', userName: 'A' });
    await pA2;
    expect(auth2.user).toEqual({ userId: 'userB', userName: 'B' });
    expect(useToastStore(pinia2).items).toHaveLength(1);
  });

  it('초기 fetchMe 도중 원격 로그아웃을 받으면 loaded=true로 확정되고 이후 verifyWithServer가 정상 동작한다', async () => {
    const auth = useAuthStore();
    const router = makeMockRouter({ name: 'home', fullPath: '/' });
    const pendingInitial = createDeferred();
    authApi.session.mockReturnValueOnce(pendingInitial.promise);

    const initialPromise = auth.fetchMe();
    await auth.applyRemoteAuth({ type: 'logout', at: 10 }, router);
    expect(auth.loaded).toBe(true);

    pendingInitial.resolve({ userId: 'staleUser' });
    await initialPromise;
    expect(auth.user).toBeNull();
    expect(auth.loaded).toBe(true);

    // 이후 탭 복귀 검증이 loaded=false에 막히지 않고 새 세션을 반영한다
    authApi.session.mockResolvedValueOnce({ userId: 'freshUser' });
    await auth.verifyWithServer(router);
    expect(auth.user).toEqual({ userId: 'freshUser' });
  });

  it('탭 재확인(verifyWithServer) 진행 중 다른 계정 알림이 오면 reload는 1회만 호출된다', async () => {
    const pendingVerify = createDeferred();
    authApi.session.mockReturnValueOnce(pendingVerify.promise);

    const auth = useAuthStore();
    auth.user = { userId: 'traveler1' };
    auth.loaded = true;
    const router = makeMockRouter({ name: 'home', fullPath: '/' });
    const location = makeMockLocation();
    const storage = makeMemoryStorage();

    // 1) 탭 재확인 시작 (응답 대기)
    const verifyPromise = auth.verifyWithServer(router, { location, storage });

    // 2) 대기 중 다른 탭 로그인 알림이 먼저 도착 -> reload 1회
    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 100 }, router, { location, storage });
    expect(location.reload).toHaveBeenCalledTimes(1);

    // 3) 탭 재확인 응답도 seaview로 도착 -> 이미 reload 진행 중이므로 추가 호출 없음
    pendingVerify.resolve({ userId: 'seaview' });
    await verifyPromise;

    expect(location.reload).toHaveBeenCalledTimes(1);
    expect(location.replace).not.toHaveBeenCalled();
  });

  it('같은 계정 login 수신: 아무것도 하지 않는다', async () => {
    const auth = useAuthStore();
    auth.user = { userId: 'traveler1' };
    auth.loaded = true;
    const router = makeMockRouter();
    const reload = vi.fn();

    await auth.applyRemoteAuth({ type: 'login', userId: 'traveler1', at: 400 }, router, { reload });

    expect(reload).not.toHaveBeenCalled();
    expect(clearOfflinePlanCache).not.toHaveBeenCalled();
    expect(authApi.session).not.toHaveBeenCalled();
    expect(useToastStore().items).toHaveLength(0);
  });

  it('탭 재확인(verifyWithServer): loaded=false면 안 부르고, 불일치 시 replace/로그인/reload 규칙과 5초 간격 제한 적용', async () => {
    const auth = useAuthStore();
    const router = makeMockRouter({ name: 'plans', fullPath: '/plans', meta: { requiresAuth: true } });
    const location = makeMockLocation();
    const storage = makeMemoryStorage();

    // 첫 로딩 전에는 호출하지 않음
    auth.loaded = false;
    await auth.verifyWithServer(router, { location, storage });
    expect(authApi.session).not.toHaveBeenCalled();

    let time = 10000;
    const doc = makeMockDoc('hidden');
    const stop = installAuthSync(pinia, router, {
      sync: { notify: vi.fn(), subscribe: () => () => {}, close: () => {} },
      location,
      storage,
      doc,
      now: () => time,
      minIntervalMs: 5000,
    });

    // 1) 서버가 비로그인(null) -> 보호 화면이므로 location.replace
    auth.user = { userId: 'traveler1' };
    auth.loaded = true;
    authApi.session.mockResolvedValueOnce(null);
    doc.dispatchVisibility('visible');
    await vi.waitFor(() => expect(location.replace).toHaveBeenCalledTimes(1));
    expect(location.replace).toHaveBeenCalledWith('/members/login?redirect=%2Fplans');
    expect(router.push).not.toHaveBeenCalled();

    // 다음 시나리오를 위해 reload 플래그와 비로그인 상태 재설정
    resetAuthReloading();
    auth.user = null;

    // 5초 이내 재진입은 건너뜀
    time += 3000;
    doc.dispatchVisibility('visible');
    expect(authApi.session).toHaveBeenCalledTimes(1);

    // 2) 5초 후 서버가 seaview -> 비로그인이므로 reload 없이 로그인 반영
    time += 2500;
    authApi.session.mockResolvedValueOnce({ userId: 'seaview' });
    doc.dispatchVisibility('visible');
    await vi.waitFor(() => expect(auth.user).toEqual({ userId: 'seaview' }));
    expect(location.reload).not.toHaveBeenCalled();
    expect(authApi.session).toHaveBeenCalledTimes(2);

    // 3) 5초 후 서버가 다른 사용자(other) -> 로그인 상태이므로 reload
    time += 5000;
    authApi.session.mockResolvedValueOnce({ userId: 'other' });
    doc.dispatchVisibility('visible');
    await vi.waitFor(() => expect(location.reload).toHaveBeenCalledTimes(1));
    expect(storage.getItem(USER_RELOAD_NOTICE_KEY)).toBe(
      '다른 탭에서 다른 계정으로 로그인해서 이 탭도 바뀌었어요.',
    );

    stop();
  });

  it('clearLocalSession은 채워진 찜·알림 스토어를 모두 초기화하고, 한 스토어 오류가 다른 스토어 초기화를 막지 않는다', async () => {
    const auth = useAuthStore();
    const bookmarks = useBookmarksStore();
    const notifications = useNotificationsStore();

    auth.user = { userId: 'traveler1' };
    bookmarks.folders = [{ folderId: 1, name: '기본', isDefault: true }];
    bookmarks.items = [{ bookmarkId: 10, attractionNo: 100 }];
    bookmarks.loaded = true;
    bookmarks.pickerOpen = true;
    notifications.unreadCount = 4;
    notifications.items = [{ notificationId: 20, read: false }];
    notifications.loaded = true;

    await auth.clearLocalSession();

    expect(auth.user).toBeNull();
    expect(bookmarks.folders).toEqual([]);
    expect(bookmarks.items).toEqual([]);
    expect(bookmarks.loaded).toBe(false);
    expect(bookmarks.pickerOpen).toBe(false);
    expect(notifications.unreadCount).toBe(0);
    expect(notifications.items).toEqual([]);
    expect(notifications.loaded).toBe(false);
    expect(clearOfflinePlanCache).toHaveBeenCalledTimes(1);

    // bookmarks.reset이 예외를 던져도 notifications.reset과 오프라인 캐시 정리는 계속 수행된다
    bookmarks.reset = vi.fn(() => {
      throw new Error('boom');
    });
    notifications.unreadCount = 2;
    notifications.items = [{ notificationId: 21, read: false }];
    notifications.loaded = true;

    await auth.clearLocalSession();

    expect(notifications.unreadCount).toBe(0);
    expect(notifications.items).toEqual([]);
    expect(notifications.loaded).toBe(false);
    expect(clearOfflinePlanCache).toHaveBeenCalledTimes(2);
  });

  it('handleApiError 401(로그인 상태): 보호 화면은 replace, 공개 화면은 reload(router.push 미호출), 이후 원격 B 로그인도 제자리 반영 차단', async () => {
    // 1) 보호 화면에서 로그인 상태 401 -> clearOfflinePlanCache 후 location.replace, router.push 미호출
    const auth = useAuthStore();
    auth.user = { userId: 'traveler1' };
    auth.loaded = true;
    const protectedRouter = makeMockRouter({
      name: 'qna-new',
      fullPath: '/qna/new',
      meta: { requiresAuth: true },
    });
    const location1 = makeMockLocation();
    const storage1 = makeMemoryStorage();
    const callOrder = [];
    clearOfflinePlanCache.mockImplementationOnce(async () => {
      callOrder.push('clearCache');
    });
    location1.replace.mockImplementation(() => {
      callOrder.push(`replace:reloading=${isAuthReloading()}`);
    });

    handleApiError(
      { status: 401, message: '로그인이 필요해요.' },
      { router: protectedRouter, location: location1, storage: storage1 },
    );

    await vi.waitFor(() => expect(location1.replace).toHaveBeenCalledTimes(1));
    expect(protectedRouter.push).not.toHaveBeenCalled();
    expect(location1.reload).not.toHaveBeenCalled();
    expect(location1.replace).toHaveBeenCalledWith('/members/login?redirect=%2Fqna%2Fnew');
    expect(callOrder).toEqual(['clearCache', 'replace:reloading=true']);
    expect(storage1.getItem(USER_RELOAD_NOTICE_KEY)).toBe('로그인이 끝났어요. 다시 로그인해 주세요.');

    // 401 뒤 원격 로그아웃·다른 계정(B) 로그인이 이어져도 현재 화면에서 B를 반영하지 않는다
    await auth.applyRemoteAuth({ type: 'logout', at: 10 }, protectedRouter, { location: location1, storage: storage1 });
    await auth.applyRemoteAuth({ type: 'login', userId: 'seaview', at: 20 }, protectedRouter, { location: location1, storage: storage1 });
    expect(auth.user?.userId).toBe('traveler1');
    expect(authApi.session).not.toHaveBeenCalled();
    expect(location1.replace).toHaveBeenCalledTimes(1);
    expect(location1.reload).not.toHaveBeenCalled();

    // 2) 공개 화면에서 로그인 상태 401 -> location.reload, router.push·replace 미호출
    resetAuthReloading();
    const publicRouter = makeMockRouter({ name: 'plan-view', fullPath: '/plans/12', meta: {} });
    const location2 = makeMockLocation();
    const storage2 = makeMemoryStorage();

    handleApiError(
      { status: 401, message: '로그인이 필요해요.' },
      { router: publicRouter, location: location2, storage: storage2 },
    );

    await vi.waitFor(() => expect(location2.reload).toHaveBeenCalledTimes(1));
    expect(publicRouter.push).not.toHaveBeenCalled();
    expect(location2.replace).not.toHaveBeenCalled();
    expect(storage2.getItem(USER_RELOAD_NOTICE_KEY)).toBe('로그인이 끝났어요. 다시 로그인해 주세요.');
  });

  it('handleApiError 401(비로그인 상태): expireSession 없이 router.push(login)으로 이동한다', () => {
    const auth = useAuthStore();
    auth.user = null;
    const expireSpy = vi.spyOn(auth, 'expireSession');
    const pushSpy = vi.spyOn(appRouter, 'push').mockResolvedValue(undefined);

    handleApiError({ status: 401, message: '로그인이 필요해요.' });

    expect(expireSpy).not.toHaveBeenCalled();
    expect(pushSpy).toHaveBeenCalledWith({
      name: 'login',
      query: { redirect: appRouter.currentRoute.value.fullPath },
    });

    pushSpy.mockRestore();
  });
});

describe('U3: 관리자 adminAuth store 동기화', () => {
  let pinia;

  beforeEach(() => {
    pinia = createPinia();
    setActivePinia(pinia);
    vi.clearAllMocks();
    setAdminAuthSync(null);
    resetAuthReloading();
  });

  afterEach(() => {
    setAdminAuthSync(null);
    resetAuthReloading();
  });

  it('관리자 login/logout 시 mohaji-admin-auth 채널로 알림을 보내고 실패 시 보내지 않는다', async () => {
    const FakeBC = createFakeBroadcastChannelClass();
    const sender = createAuthSync(ADMIN_AUTH_CHANNEL, { BroadcastChannel: FakeBC, now: () => 500 });
    const listener = createAuthSync(ADMIN_AUTH_CHANNEL, { BroadcastChannel: FakeBC, now: () => 500 });
    const received = [];
    listener.subscribe((m) => received.push(m));
    setAdminAuthSync(sender);

    adminAuthApi.login.mockRejectedValueOnce(new Error('401'));
    const store = useAdminAuthStore();
    await expect(store.login('admin1', 'wrong')).rejects.toThrow('401');
    expect(received).toEqual([]);

    adminAuthApi.login.mockResolvedValueOnce({ userId: 'admin1', role: 'ADMIN' });
    adminAuthApi.logout.mockResolvedValueOnce({});
    await store.login('admin1', 'pw');
    await store.logout();

    expect(received).toEqual([
      { type: 'login', userId: 'admin1', at: 500 },
      { type: 'logout', at: 500 },
    ]);

    sender.close();
    listener.close();
  });

  it('다른 탭 logout이면 location.replace로 로그인 화면 이동(router.push 미호출), 다른 관리자 login이면 reload 한다', async () => {
    const store = useAdminAuthStore();
    store.user = { userId: 'admin1', role: 'ADMIN' };
    store.loaded = true;
    const router = makeMockRouter({ name: 'notices', fullPath: '/notices', meta: {} });
    const location = makeMockLocation();
    const storage = makeMemoryStorage();

    // 다른 탭 logout -> location.replace 호출, router.push 미호출
    await store.applyRemoteAuth({ type: 'logout', at: 100 }, router, { location, storage });
    expect(router.push).not.toHaveBeenCalled();
    expect(location.replace).toHaveBeenCalledWith('/admin/login?redirect=%2Fnotices');
    expect(isAuthReloading()).toBe(true);
    expect(storage.getItem(ADMIN_RELOAD_NOTICE_KEY)).toBe('다른 탭에서 로그아웃해서 이 탭도 로그아웃했어요.');

    // 다른 관리자 login (이미 로그인 상태)
    resetAuthReloading();
    store.user = { userId: 'admin1', role: 'ADMIN' };
    await store.applyRemoteAuth({ type: 'login', userId: 'admin2', at: 200 }, router, { location, storage });
    expect(location.reload).toHaveBeenCalledTimes(1);
    expect(storage.getItem(ADMIN_RELOAD_NOTICE_KEY)).toBe(
      '다른 탭에서 다른 계정으로 로그인해서 이 탭도 바뀌었어요.',
    );

    // 같은 관리자 login은 무시
    resetAuthReloading();
    await store.applyRemoteAuth({ type: 'login', userId: 'admin1', at: 300 }, router, { location, storage });
    expect(location.reload).toHaveBeenCalledTimes(1);
  });

  it('관리자 비로그인 탭 원격 login: 유효한 관리자면 반영·토스트·로그인 화면 redirect, 204/401/오류면 토스트 없음', async () => {
    const store = useAdminAuthStore();
    store.user = null;
    store.loaded = true;
    const router = makeMockRouter({ name: 'login', fullPath: '/login?redirect=/qna', meta: { public: true }, query: { redirect: '/qna' } });

    // 204 / null -> 무시
    adminAuthApi.me.mockResolvedValueOnce(null);
    await store.applyRemoteAuth({ type: 'login', userId: 'admin1', at: 1 }, router);
    expect(store.user).toBeNull();
    expect(useToastStore().items).toHaveLength(0);
    expect(router.replace).not.toHaveBeenCalled();

    // 401 -> 무시
    adminAuthApi.me.mockRejectedValueOnce(Object.assign(new Error('401'), { status: 401 }));
    await store.applyRemoteAuth({ type: 'login', userId: 'admin1', at: 2 }, router);
    expect(store.user).toBeNull();
    expect(useToastStore().items).toHaveLength(0);

    // 유효한 관리자 -> 반영 + 토스트 + safeRedirect 이동
    adminAuthApi.me.mockResolvedValueOnce({ userId: 'admin1', role: 'ADMIN' });
    await store.applyRemoteAuth({ type: 'login', userId: 'admin1', at: 3 }, router);
    expect(store.user).toEqual({ userId: 'admin1', role: 'ADMIN' });
    expect(useToastStore().items.at(-1)?.message).toBe('다른 탭에서 로그인했어요.');
    expect(router.replace).toHaveBeenCalledWith('/qna');

    // 오픈 리다이렉트 방어
    store.user = null;
    const evilRouter = makeMockRouter({ name: 'login', fullPath: '/login', meta: { public: true }, query: { redirect: 'https://evil.com' } });
    adminAuthApi.me.mockResolvedValueOnce({ userId: 'admin1', role: 'ADMIN' });
    await store.applyRemoteAuth({ type: 'login', userId: 'admin1', at: 4 }, evilRouter);
    expect(evilRouter.replace).toHaveBeenCalledWith('/');
  });

  it('관리자 비로그인 조회 중 원격 로그아웃이 오면 옛 응답을 버리고, 탭 재확인 중 계정 변경은 reload 1회만 실행한다', async () => {
    const store = useAdminAuthStore();
    store.user = null;
    store.loaded = true;
    const router = makeMockRouter({ name: 'login', fullPath: '/login', meta: { public: true } });

    // 1) 조회 중 로그아웃 -> 옛 응답 무시
    const pendingMe = createDeferred();
    adminAuthApi.me.mockReturnValueOnce(pendingMe.promise);
    const loginPromise = store.applyRemoteAuth({ type: 'login', userId: 'admin1', at: 10 }, router);
    await store.applyRemoteAuth({ type: 'logout', at: 20 }, router);
    pendingMe.resolve({ userId: 'admin1', role: 'ADMIN' });
    await loginPromise;
    expect(store.user).toBeNull();
    expect(useToastStore().items).toHaveLength(0);

    // 2) 탭 재확인 중 다른 관리자 알림 -> reload 1회만
    store.user = { userId: 'admin1', role: 'ADMIN' };
    const location = makeMockLocation();
    const storage = makeMemoryStorage();
    const pendingVerify = createDeferred();
    adminAuthApi.me.mockReturnValueOnce(pendingVerify.promise);

    const verifyPromise = store.verifyWithServer(router, { location, storage });
    await store.applyRemoteAuth({ type: 'login', userId: 'admin2', at: 30 }, router, { location, storage });
    expect(location.reload).toHaveBeenCalledTimes(1);

    pendingVerify.resolve({ userId: 'admin2', role: 'ADMIN' });
    await verifyPromise;
    expect(location.reload).toHaveBeenCalledTimes(1);
  });

  it('관리자 연속 원격 로그인(A→B)에서 A 먼저/B 먼저 어느 순서로 응답이 도착해도 최종 계정은 B다', async () => {
    const router = makeMockRouter({ name: 'login', fullPath: '/login', meta: { public: true } });

    // 1) A 먼저 도착, B 나중에 도착
    const store1 = useAdminAuthStore();
    store1.user = null;
    store1.loaded = true;
    const reqA1 = createDeferred();
    const reqB1 = createDeferred();
    adminAuthApi.me
      .mockReturnValueOnce(reqA1.promise)
      .mockReturnValueOnce(reqB1.promise);

    const pA1 = store1.applyRemoteAuth({ type: 'login', userId: 'adminA', at: 10 }, router);
    const pB1 = store1.applyRemoteAuth({ type: 'login', userId: 'adminB', at: 20 }, router);

    reqA1.resolve({ userId: 'adminA', role: 'ADMIN' });
    await pA1;
    expect(store1.user).toBeNull();

    reqB1.resolve({ userId: 'adminB', role: 'ADMIN' });
    await pB1;
    expect(store1.user).toEqual({ userId: 'adminB', role: 'ADMIN' });
    expect(useToastStore().items).toHaveLength(1);

    // 2) B 먼저 도착, A 나중에 도착
    const pinia2 = createPinia();
    setActivePinia(pinia2);
    const store2 = useAdminAuthStore(pinia2);
    store2.user = null;
    store2.loaded = true;
    const reqA2 = createDeferred();
    const reqB2 = createDeferred();
    adminAuthApi.me
      .mockReturnValueOnce(reqA2.promise)
      .mockReturnValueOnce(reqB2.promise);

    const pA2 = store2.applyRemoteAuth({ type: 'login', userId: 'adminA', at: 30 }, router, { pinia: pinia2 });
    const pB2 = store2.applyRemoteAuth({ type: 'login', userId: 'adminB', at: 40 }, router, { pinia: pinia2 });

    reqB2.resolve({ userId: 'adminB', role: 'ADMIN' });
    await pB2;
    expect(store2.user).toEqual({ userId: 'adminB', role: 'ADMIN' });

    reqA2.resolve({ userId: 'adminA', role: 'ADMIN' });
    await pA2;
    expect(store2.user).toEqual({ userId: 'adminB', role: 'ADMIN' });
    expect(useToastStore(pinia2).items).toHaveLength(1);
  });

  it('관리자 초기 fetchMe 도중 원격 로그아웃을 받으면 loaded=true로 확정되고 이후 verifyWithServer가 정상 동작한다', async () => {
    const store = useAdminAuthStore();
    const router = makeMockRouter({ name: 'login', fullPath: '/login', meta: { public: true } });
    const pendingInitial = createDeferred();
    adminAuthApi.me.mockReturnValueOnce(pendingInitial.promise);

    const initialPromise = store.fetchMe();
    await store.applyRemoteAuth({ type: 'logout', at: 10 }, router);
    expect(store.loaded).toBe(true);

    pendingInitial.resolve({ userId: 'staleAdmin', role: 'ADMIN' });
    await initialPromise;
    expect(store.user).toBeNull();
    expect(store.loaded).toBe(true);

    adminAuthApi.me.mockResolvedValueOnce({ userId: 'freshAdmin', role: 'ADMIN' });
    await store.verifyWithServer(router);
    expect(store.user).toEqual({ userId: 'freshAdmin', role: 'ADMIN' });
  });

  it('관리자 탭 재확인(/api/admin/auth/me): 401이면 location.replace, 다른 계정이면 reload', async () => {
    const store = useAdminAuthStore();
    store.user = { userId: 'admin1', role: 'ADMIN' };
    store.loaded = true;
    const router = makeMockRouter({ name: 'dashboard', fullPath: '/' });
    const location = makeMockLocation();
    const storage = makeMemoryStorage();
    let time = 10000;
    const doc = makeMockDoc('hidden');

    const stop = installAdminAuthSync(pinia, router, {
      sync: { notify: vi.fn(), subscribe: () => () => {}, close: () => {} },
      location,
      storage,
      doc,
      now: () => time,
      minIntervalMs: 5000,
    });

    // 401 -> location.replace (router.push 미호출)
    adminAuthApi.me.mockRejectedValueOnce(Object.assign(new Error('401'), { status: 401 }));
    doc.dispatchVisibility('visible');
    await vi.waitFor(() => expect(location.replace).toHaveBeenCalledTimes(1));
    expect(location.replace).toHaveBeenCalledWith('/admin/login?redirect=%2F');
    expect(router.push).not.toHaveBeenCalled();

    // 5초 후 다른 관리자 계정으로 바뀜
    resetAuthReloading();
    store.user = { userId: 'admin1', role: 'ADMIN' };
    time += 5000;
    adminAuthApi.me.mockResolvedValueOnce({ userId: 'admin2', role: 'ADMIN' });
    doc.dispatchVisibility('visible');
    await vi.waitFor(() => expect(location.reload).toHaveBeenCalledTimes(1));

    stop();
  });
});
