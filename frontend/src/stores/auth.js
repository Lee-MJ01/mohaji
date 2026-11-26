import { defineStore } from 'pinia';
import { authApi } from '@/api/auth';

/** 로그인 상태는 메모리(Pinia)에만 둔다. 새로고침하면 /api/auth/me 로 다시 확인한다 */
export const useAuthStore = defineStore('auth', {
  state: () => ({ user: null, loaded: false }),
  getters: {
    isLoggedIn: (s) => !!s.user,
    isAdmin: (s) => s.user?.role === 'ADMIN',
  },
  actions: {
    /** 401 이면 비로그인. 어떤 경우에도 loaded = true */
    async fetchMe() {
      try {
        this.user = await authApi.me();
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
    async logout() {
      try {
        await authApi.logout();
      } finally {
        this.user = null;
      }
    },
    /** 정보 수정 후 최신 회원 정보 다시 읽기 */
    refresh() {
      return this.fetchMe();
    },
  },
});
