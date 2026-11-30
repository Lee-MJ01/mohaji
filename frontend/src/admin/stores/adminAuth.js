import { defineStore } from 'pinia';
import { adminAuthApi } from '../api/adminApi';

/** 관리자 로그인 상태 (메모리). 새로고침하면 /api/admin/auth/me 로 다시 확인한다 */
export const useAdminAuthStore = defineStore('adminAuth', {
  state: () => ({ user: null, loaded: false }),
  getters: {
    isLoggedIn: (s) => !!s.user,
  },
  actions: {
    /** 401 이면 비로그인. 어떤 경우에도 loaded = true */
    async fetchMe() {
      try {
        this.user = await adminAuthApi.me();
      } catch {
        this.user = null;
      } finally {
        this.loaded = true;
      }
    },
    async login(userId, userPw) {
      this.user = await adminAuthApi.login(userId, userPw);
      this.loaded = true;
      return this.user;
    },
    async logout() {
      try {
        await adminAuthApi.logout();
      } finally {
        this.user = null;
      }
    },
    /** 세션이 끊겼을 때(401) 화면 상태만 비운다 */
    clear() {
      this.user = null;
      this.loaded = true;
    },
  },
});
