import { defineStore } from 'pinia';
import { notificationsApi } from '@/api/notifications';
import { useAuthStore } from '@/stores/auth';

/** 인앱 알림 센터 상태 (F8·D7: 페이지 이동 + 60초마다 안 읽은 개수 조회) */
export const useNotificationsStore = defineStore('notifications', {
  state: () => ({
    unreadCount: 0,
    items: [],
    loading: false,
    loaded: false,
    unreadOnly: false,
  }),
  actions: {
    reset() {
      this.unreadCount = 0;
      this.items = [];
      this.loading = false;
      this.loaded = false;
      this.unreadOnly = false;
    },

    async fetchUnreadCount() {
      const auth = useAuthStore();
      if (!auth.isLoggedIn) {
        this.unreadCount = 0;
        return 0;
      }
      try {
        const res = await notificationsApi.unreadCount();
        this.unreadCount = Number(res?.count ?? 0);
        return this.unreadCount;
      } catch {
        return this.unreadCount;
      }
    },

    async fetchList(unreadOnly = this.unreadOnly) {
      const auth = useAuthStore();
      if (!auth.isLoggedIn) {
        this.reset();
        return;
      }
      this.unreadOnly = unreadOnly;
      this.loading = true;
      try {
        const res = await notificationsApi.list({ unreadOnly, limit: 30 });
        this.items = res?.items || [];
        this.unreadCount = Number(res?.unreadCount ?? 0);
        this.loaded = true;
      } catch {
        // 알림 테이블 미적용 등 일시 오류 무시
      } finally {
        this.loading = false;
      }
    },

    async markRead(id) {
      try {
        const res = await notificationsApi.markRead(id);
        this.items = this.items.map((n) => (n.notificationId === id ? { ...n, read: true } : n));
        if (this.unreadOnly) {
          this.items = this.items.filter((n) => !n.read);
        }
        this.unreadCount = Number(res?.unreadCount ?? Math.max(0, this.unreadCount - 1));
      } catch {
        // 무시
      }
    },

    async markAllRead() {
      try {
        await notificationsApi.markAllRead();
        this.items = this.unreadOnly ? [] : this.items.map((n) => ({ ...n, read: true }));
        this.unreadCount = 0;
      } catch {
        // 무시
      }
    },

    async remove(id) {
      try {
        const res = await notificationsApi.remove(id);
        this.items = this.items.filter((n) => n.notificationId !== id);
        this.unreadCount = Number(res?.unreadCount ?? this.unreadCount);
      } catch {
        // 무시
      }
    },
  },
});
