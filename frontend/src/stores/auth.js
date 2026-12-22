import { defineStore, getActivePinia, getStores } from 'pinia';
import { authApi } from '@/api/auth';
import { useToastStore } from '@/stores/toast';
import { clearOfflinePlanCache } from '@/utils/pwa';
import {
  clearLastUserId,
  clearPersonalBrowserStorage,
  getLastUserId,
  setLastUserId,
} from '@/utils/personalStorage';
import {
  captureActiveDrafts,
  clearAllSessionDrafts,
  clearOtherUserDrafts,
} from '@/utils/sessionDraft';
import {
  USER_AUTH_CHANNEL,
  USER_RELOAD_NOTICE_KEY,
  consumeReloadNotice,
  createAuthSync,
  isAuthReloading,
  markAuthReloading,
  resolveLoginUrl,
  safeRedirect,
  saveReloadNotice,
  watchVisibility,
} from '@/utils/authSync';

const USER_SESSION_STORE_IDS = ['bookmarks', 'notifications', 'room'];

function isValidUser(u) {
  return Boolean(u && typeof u === 'object' && u.userId);
}

/** 로그인 상태에서 세션 종료(원격 로그아웃·401 만료) 시 작성 중 초안을 보관하고 캐시를 비운 뒤 페이지를 강제 전환한다 */
export async function forceLogoutTransition(router, noticeMessage, options = {}) {
  const loc = options.location ?? (typeof window !== 'undefined' ? window.location : null);
  const reload = options.reload ?? (() => loc?.reload?.());
  const replace = options.replace ?? ((url) => loc?.replace?.(url));
  const sessionStore = options.sessionStorage ?? options.storage;
  if (options.userId) {
    setLastUserId(options.userId, sessionStore);
    if (options.preserveDraft !== false) {
      captureActiveDrafts(options.userId, { storage: sessionStore, now: options.now });
    }
  }
  markAuthReloading();
  saveReloadNotice(USER_RELOAD_NOTICE_KEY, noticeMessage, options.storage);
  try {
    await clearOfflinePlanCache();
  } catch {
    // 캐시 삭제 실패가 페이지 전환을 막지 않게 한다
  }
  const cur = router?.currentRoute?.value;
  if (cur?.meta?.requiresAuth && cur.name !== 'login') {
    replace(resolveLoginUrl(router, cur.fullPath || '/', '/members/login'));
  } else {
    reload();
  }
}

let authSync = null;
export function getAuthSync() {
  if (!authSync) authSync = createAuthSync(USER_AUTH_CHANNEL);
  return authSync;
}
export function setAuthSync(sync) {
  authSync = sync;
}

/** 로그인 상태는 메모리(Pinia)에만 둔다. 새로고침하면 /api/auth/session으로 다시 확인한다. */
export const useAuthStore = defineStore('auth', {
  state: () => ({ user: null, loaded: false, authEpoch: 0 }),
  getters: {
    isLoggedIn: (s) => !!s.user,
  },
  actions: {
    /** 비로그인 또는 조회 실패면 null. 응답 도착 전 authEpoch가 바뀌었으면 결과를 버린다. */
    async fetchMe(options = {}) {
      const epoch = this.authEpoch;
      try {
        const res = await authApi.session();
        if (this.authEpoch !== epoch) return null;
        const nextUser = isValidUser(res) ? res : null;
        if (nextUser) {
          const sessionStore = options.sessionStorage ?? options.storage;
          const prevUserId = getLastUserId(sessionStore);
          if (prevUserId && String(prevUserId) !== String(nextUser.userId)) {
            clearPersonalBrowserStorage({ localStorage: options.localStorage, sessionStorage: sessionStore });
            clearAllSessionDrafts({ storage: sessionStore });
            try {
              await clearOfflinePlanCache();
            } catch {
              // 캐시 삭제 실패가 세션 확인을 막지 않게 한다
            }
            if (this.authEpoch !== epoch) return null;
          } else {
            clearOtherUserDrafts(nextUser.userId, { storage: sessionStore, now: options.now });
          }
          setLastUserId(nextUser.userId, sessionStore);
        }
        this.user = nextUser;
        this.loaded = true;
        return this.user;
      } catch {
        if (this.authEpoch !== epoch) return null;
        this.user = null;
        this.loaded = true;
        return null;
      }
    },
    async login(userId, userPw, options = {}) {
      const sessionStore = options.sessionStorage ?? options.storage;
      const prevUserId = this.user?.userId ?? getLastUserId(sessionStore);
      const res = await authApi.login(userId, userPw);
      const nextUserId = res?.userId ?? null;
      if (prevUserId && nextUserId && String(prevUserId) !== String(nextUserId)) {
        clearPersonalBrowserStorage({ localStorage: options.localStorage, sessionStorage: sessionStore });
        clearAllSessionDrafts({ storage: sessionStore });
        try {
          await clearOfflinePlanCache();
        } catch {
          // 캐시 삭제 실패가 로그인을 막지 않게 한다
        }
      } else if (nextUserId) {
        clearOtherUserDrafts(nextUserId, { storage: sessionStore, now: options.now });
      }
      if (nextUserId) setLastUserId(nextUserId, sessionStore);
      this.authEpoch += 1;
      this.user = res;
      this.loaded = true;
      getAuthSync().notify('login', this.user?.userId);
      return this.user;
    },
    /** 로컬 로그인 상태와 사용자별 스토어·개인정보 저장소·오프라인 캐시를 비운다 */
    async clearLocalSession(options = {}) {
      const sessionStore = options.sessionStorage ?? options.storage;
      this.authEpoch += 1;
      this.user = null;
      const pinia = getActivePinia();
      if (pinia) {
        let stores = [];
        try {
          stores = [...getStores(pinia)];
        } catch {
          stores = [];
        }
        for (const store of stores) {
          if (!USER_SESSION_STORE_IDS.includes(store.$id)) continue;
          try {
            if (typeof store.reset === 'function') store.reset();
            else if (typeof store.$reset === 'function') store.$reset();
          } catch {
            // 개별 스토어 초기화 오류가 다른 스토어·캐시 정리를 막지 않게 분리
          }
        }
      }
      clearPersonalBrowserStorage({ localStorage: options.localStorage, sessionStorage: sessionStore });
      if (options.clearDrafts) {
        clearAllSessionDrafts({ storage: sessionStore });
      }
      clearLastUserId(sessionStore);
      await clearOfflinePlanCache();
    },
    async logout(options = {}) {
      try {
        await authApi.logout();
      } finally {
        await this.clearLocalSession({ ...options, clearDrafts: true });
      }
      getAuthSync().notify('logout');
    },
    /** 회원 탈퇴 완료 뒤 로컬 세션·개인정보 저장소·임시 초안을 비우고 다른 탭에 알린다 */
    async completeWithdraw(options = {}) {
      await this.clearLocalSession({ ...options, clearDrafts: true });
      getAuthSync().notify('logout');
    },
    /** 정보 수정 후 최신 회원 정보 다시 읽기 */
    refresh() {
      return this.fetchMe();
    },
    /** 로그인 상태에서 세션 만료(401)가 발생하면 원격 로그아웃과 동일하게 강제 전환한다 */
    async expireSession(router, options = {}) {
      if (isAuthReloading() || !this.isLoggedIn) return;
      const userId = this.user?.userId ?? null;
      this.authEpoch += 1;
      await forceLogoutTransition(
        router,
        '로그인이 끝났어요. 다시 로그인해 주세요.',
        { ...options, userId },
      );
    },
    /** 다른 탭 알림(또는 탭 재확인 불일치)을 이 탭에 반영한다. 다시 notify 하지 않는다. */
    async applyRemoteAuth(msg, router, options = {}) {
      if (isAuthReloading()) return;
      if (!msg || (msg.type !== 'login' && msg.type !== 'logout')) return;
      const toast = useToastStore(options.pinia);
      const loc = options.location ?? (typeof window !== 'undefined' ? window.location : null);
      const reload = options.reload ?? (() => loc?.reload?.());
      const resolveRedirect = options.safeRedirect ?? safeRedirect;
      const currentUserId = this.user?.userId ?? null;
      const sessionStore = options.sessionStorage ?? options.storage;

      if (msg.type === 'logout') {
        // 비로그인 상태여도 epoch를 올려 진행 중인 조회를 무효화하고, 첫 조회가 버려져도 loaded를 확정한다
        this.authEpoch += 1;
        if (!this.isLoggedIn) {
          this.loaded = true;
          return;
        }
        await forceLogoutTransition(
          router,
          '다른 탭에서 로그아웃해서 이 탭도 로그아웃했어요.',
          { ...options, userId: currentUserId },
        );
        return;
      }

      const nextUserId = msg.userId ?? null;
      if (currentUserId && nextUserId && currentUserId === nextUserId) return;

      if (this.isLoggedIn) {
        this.authEpoch += 1;
        clearPersonalBrowserStorage({ localStorage: options.localStorage, sessionStorage: sessionStore });
        clearAllSessionDrafts({ storage: sessionStore });
        if (nextUserId) setLastUserId(nextUserId, sessionStore);
        markAuthReloading();
        saveReloadNotice(
          USER_RELOAD_NOTICE_KEY,
          '다른 탭에서 다른 계정으로 로그인해서 이 탭도 바뀌었어요.',
          options.storage,
        );
        try {
          await clearOfflinePlanCache();
        } catch {
          // 캐시 삭제 실패가 새로고침을 막지 않게 한다
        }
        reload();
        return;
      }

      let epoch;
      let resolved = null;
      if ('resolvedUser' in options) {
        epoch = options.epoch ?? this.authEpoch;
        resolved = isValidUser(options.resolvedUser) ? options.resolvedUser : null;
      } else {
        epoch = ++this.authEpoch;
        try {
          const res = await authApi.session();
          resolved = isValidUser(res) ? res : null;
        } catch {
          return;
        }
      }
      if (isAuthReloading() || this.authEpoch !== epoch || this.isLoggedIn) return;
      if (!resolved) return;

      const prevUserId = getLastUserId(sessionStore);
      if (prevUserId && String(prevUserId) !== String(resolved.userId)) {
        clearPersonalBrowserStorage({ localStorage: options.localStorage, sessionStorage: sessionStore });
        clearAllSessionDrafts({ storage: sessionStore });
        try {
          await clearOfflinePlanCache();
        } catch {
          // 캐시 삭제 실패가 세션 반영을 막지 않게 한다
        }
        if (isAuthReloading() || this.authEpoch !== epoch || this.isLoggedIn) return;
      } else {
        clearOtherUserDrafts(resolved.userId, { storage: sessionStore, now: options.now });
      }
      setLastUserId(resolved.userId, sessionStore);

      this.user = resolved;
      this.loaded = true;
      toast.show('다른 탭에서 로그인했어요.');

      const cur = router?.currentRoute?.value;
      if (router && cur?.name === 'login' && typeof router.replace === 'function') {
        const rawRedirect = Array.isArray(cur.query?.redirect) ? cur.query.redirect[0] : cur.query?.redirect;
        const target = resolveRedirect(rawRedirect);
        await router.replace(target.startsWith('/members/login') ? '/' : target);
      }
    },
    /** 탭이 다시 보일 때 서버 세션과 이 탭 상태를 비교해 불일치하면 맞춘다 */
    async verifyWithServer(router, options = {}) {
      if (!this.loaded || isAuthReloading()) return;
      const epoch = this.authEpoch;
      let serverUser;
      try {
        const res = await authApi.session();
        serverUser = isValidUser(res) ? res : null;
      } catch (e) {
        if (e && e.status === 401) {
          serverUser = null;
        } else {
          return;
        }
      }
      if (isAuthReloading() || this.authEpoch !== epoch) return;
      const localId = this.user?.userId ?? null;
      const serverId = serverUser?.userId ?? null;
      if (localId === serverId) return;
      if (localId && !serverId) {
        await this.applyRemoteAuth({ type: 'logout' }, router, options);
      } else if (serverId) {
        await this.applyRemoteAuth(
          { type: 'login', userId: serverId },
          router,
          { ...options, resolvedUser: serverUser, epoch },
        );
      }
    },
  },
});

/** 사용자 앱 마운트 뒤 탭 간 로그인 동기화·탭 재확인·새로고침 안내 토스트를 연결한다 */
export function installAuthSync(pinia, router, options = {}) {
  const applyOptions = { ...options, pinia };
  const notice = consumeReloadNotice(USER_RELOAD_NOTICE_KEY, options.storage);
  if (notice) {
    useToastStore(pinia).show(notice);
  }
  const sync = options.sync || getAuthSync();
  const auth = useAuthStore(pinia);
  const unsub = sync.subscribe((msg) => {
    auth.applyRemoteAuth(msg, router, applyOptions);
  });
  const unwatch = watchVisibility(
    () => auth.verifyWithServer(router, applyOptions),
    { minIntervalMs: options.minIntervalMs ?? 5000, doc: options.doc, now: options.now },
  );
  return () => {
    unsub();
    unwatch();
  };
}
