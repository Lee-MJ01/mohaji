import { defineStore } from 'pinia';
import { authApi } from '@/api/auth';
import { clearOfflinePlanCache } from '@/utils/pwa';

/** 로그인 상태는 메모리(Pinia)에만 둔다. 새로고침하면 /api/auth/session으로 다시 확인한다. */
export const useAuthStore = defineStore('auth', {
  state: () => ({ user: null, loaded: false }),
  getters: {
    isLoggedIn: (s) => !!s.user,
  },
  actions: {
    /** 비로그인 또는 조회 실패면 null. 어떤 경우에도 loaded = true */
    async fetchMe() {
      try {
        this.user = await authApi.session();
      } catch {
        this.user = null;
      } finally {
        this.loaded = true;
      }
    },
    async login(userId, userPw) {
      this.user = await authApi.login(userId, userPw);
      this.loaded = true;
      return this.user;
    },
    /** 로컬 로그인 상태와 사용자별 캐시를 비운다 (로그아웃·세션 만료 401 공용) */
    async clearLocalSession() {
      this.user = null;
      try {
        const [{ useBookmarksStore }, { useNotificationsStore }] = await Promise.all([
          import('@/stores/bookmarks'),
          import('@/stores/notifications'),
        ]);
        useBookmarksStore().reset();
        useNotificationsStore().reset();
      } catch {
        // 무시
      }
      await clearOfflinePlanCache();
    },
    async logout() {
      try {
        await authApi.logout();
      } finally {
        await this.clearLocalSession();
      }
    },
    /** 정보 수정 후 최신 회원 정보 다시 읽기 */
    refresh() {
      return this.fetchMe();
    },
  },
});
