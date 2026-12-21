import { defineStore } from 'pinia';
import { adminAuthApi } from '../api/adminApi';
import { useToastStore } from '@/stores/toast';
import {
  ADMIN_AUTH_CHANNEL,
  ADMIN_RELOAD_NOTICE_KEY,
  consumeReloadNotice,
  createAuthSync,
  isAuthReloading,
  markAuthReloading,
  resolveLoginUrl,
  safeRedirect,
  saveReloadNotice,
  watchVisibility,
} from '@/utils/authSync';

function isValidUser(u) {
  return Boolean(u && typeof u === 'object' && u.userId);
}

let adminAuthSync = null;
export function getAdminAuthSync() {
  if (!adminAuthSync) adminAuthSync = createAuthSync(ADMIN_AUTH_CHANNEL);
  return adminAuthSync;
}
export function setAdminAuthSync(sync) {
  adminAuthSync = sync;
}

/** 관리자 로그인 상태 (메모리). 새로고침하면 /api/admin/auth/me 로 다시 확인한다 */
export const useAdminAuthStore = defineStore('adminAuth', {
  state: () => ({ user: null, loaded: false, authEpoch: 0 }),
  getters: {
    isLoggedIn: (s) => !!s.user,
  },
  actions: {
    /** 401 이면 비로그인. 응답 도착 전 authEpoch가 바뀌었으면 결과를 버린다. */
    async fetchMe() {
      const epoch = this.authEpoch;
      try {
        const res = await adminAuthApi.me();
        if (this.authEpoch !== epoch) return null;
        this.user = isValidUser(res) ? res : null;
        this.loaded = true;
        return this.user;
      } catch {
        if (this.authEpoch !== epoch) return null;
        this.user = null;
        this.loaded = true;
        return null;
      }
    },
    async login(userId, userPw) {
      const res = await adminAuthApi.login(userId, userPw);
      this.authEpoch += 1;
      this.user = res;
      this.loaded = true;
      getAdminAuthSync().notify('login', this.user?.userId);
      return this.user;
    },
    async logout() {
      try {
        await adminAuthApi.logout();
      } finally {
        this.authEpoch += 1;
        this.user = null;
      }
      getAdminAuthSync().notify('logout');
    },
    /** 세션이 끊겼을 때(401) 화면 상태만 비운다 */
    clear() {
      this.authEpoch += 1;
      this.user = null;
      this.loaded = true;
    },
    /** 다른 탭 알림(또는 탭 재확인 불일치)을 이 탭에 반영한다. 다시 notify 하지 않는다. */
    async applyRemoteAuth(msg, router, options = {}) {
      if (isAuthReloading()) return;
      if (!msg || (msg.type !== 'login' && msg.type !== 'logout')) return;
      const toast = useToastStore(options.pinia);
      const loc = options.location ?? (typeof window !== 'undefined' ? window.location : null);
      const reload = options.reload ?? (() => loc?.reload?.());
      const replace = options.replace ?? ((url) => loc?.replace?.(url));
      const resolveRedirect = options.safeRedirect ?? safeRedirect;
      const currentUserId = this.user?.userId ?? null;

      if (msg.type === 'logout') {
        // 비로그인 상태여도 epoch를 올려 진행 중인 조회를 무효화하고, 첫 조회가 버려져도 loaded를 확정한다
        this.authEpoch += 1;
        if (!this.isLoggedIn) {
          this.loaded = true;
          return;
        }
        markAuthReloading();
        saveReloadNotice(
          ADMIN_RELOAD_NOTICE_KEY,
          '다른 탭에서 로그아웃해서 이 탭도 로그아웃했어요.',
          options.storage,
        );
        const cur = router?.currentRoute?.value;
        if (cur?.name !== 'login' && !cur?.meta?.public) {
          const redirectPath = cur?.fullPath && cur.fullPath !== '/login' ? cur.fullPath : null;
          replace(resolveLoginUrl(router, redirectPath, '/admin/login'));
        } else {
          reload();
        }
        return;
      }

      const nextUserId = msg.userId ?? null;
      if (currentUserId && nextUserId && currentUserId === nextUserId) return;

      if (this.isLoggedIn) {
        this.authEpoch += 1;
        markAuthReloading();
        saveReloadNotice(
          ADMIN_RELOAD_NOTICE_KEY,
          '다른 탭에서 다른 계정으로 로그인해서 이 탭도 바뀌었어요.',
          options.storage,
        );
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
          const res = await adminAuthApi.me();
          resolved = isValidUser(res) ? res : null;
        } catch {
          return;
        }
      }
      if (isAuthReloading() || this.authEpoch !== epoch || this.isLoggedIn) return;
      if (!resolved) return;

      this.user = resolved;
      this.loaded = true;
      toast.show('다른 탭에서 로그인했어요.');

      const cur = router?.currentRoute?.value;
      if (router && cur?.name === 'login' && typeof router.replace === 'function') {
        const rawRedirect = Array.isArray(cur.query?.redirect) ? cur.query.redirect[0] : cur.query?.redirect;
        await router.replace(resolveRedirect(rawRedirect));
      }
    },
    /** 탭이 다시 보일 때 /api/admin/auth/me 로 서버 세션과 비교해 불일치하면 맞춘다 */
    async verifyWithServer(router, options = {}) {
      if (!this.loaded || isAuthReloading()) return;
      const epoch = this.authEpoch;
      let serverUser;
      try {
        const res = await adminAuthApi.me();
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

/** 관리자 앱 마운트 뒤 탭 간 로그인 동기화·탭 재확인·새로고침 안내 토스트를 연결한다 */
export function installAdminAuthSync(pinia, router, options = {}) {
  const applyOptions = { ...options, pinia };
  const notice = consumeReloadNotice(ADMIN_RELOAD_NOTICE_KEY, options.storage);
  if (notice) {
    useToastStore(pinia).show(notice);
  }
  const sync = options.sync || getAdminAuthSync();
  const auth = useAdminAuthStore(pinia);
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
