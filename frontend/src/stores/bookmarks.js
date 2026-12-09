import { defineStore } from 'pinia';
import { bookmarksApi } from '@/api/bookmarks';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { handleApiError, requireLogin } from '@/utils/apiError';

function matchesTarget(item, target) {
  if (!item || !target) return false;
  if (target.attractionNo != null) return item.attractionNo === Number(target.attractionNo);
  if (target.hotplaceId != null) return item.hotplaceId === Number(target.hotplaceId);
  if (target.kakaoPlaceId) return item.kakaoPlaceId === String(target.kakaoPlaceId);
  return false;
}

/** 개인 찜 폴더·장소 상태 (F7·D8) */
export const useBookmarksStore = defineStore('bookmarks', {
  state: () => ({
    folders: [],
    items: [],
    loaded: false,
    loading: false,
    pickerOpen: false,
    pickerTarget: null,
  }),
  getters: {
    defaultFolder: (s) => s.folders.find((f) => f.isDefault) || s.folders[0] || null,
  },
  actions: {
    reset() {
      this.folders = [];
      this.items = [];
      this.loaded = false;
      this.loading = false;
      this.pickerOpen = false;
      this.pickerTarget = null;
    },

    async load(force = false) {
      const auth = useAuthStore();
      if (!auth.isLoggedIn) {
        this.reset();
        return;
      }
      if (this.loaded && !force) return;
      if (this.loading) return;
      this.loading = true;
      try {
        const [folders, items] = await Promise.all([bookmarksApi.folders(), bookmarksApi.list()]);
        this.folders = folders || [];
        this.items = items || [];
        this.loaded = true;
      } catch {
        // DB 미적용 등 일시 오류로 화면 전체가 깨지지 않게 무시
      } finally {
        this.loading = false;
      }
    },

    findMatching(target) {
      return this.items.filter((it) => matchesTarget(it, target));
    },

    isBookmarked(target) {
      return this.findMatching(target).length > 0;
    },

    async openPicker(target) {
      if (!requireLogin('내 찜 폴더에 담으려면 로그인이 필요해요. 로그인 화면으로 이동할게요.')) return;
      await this.load();
      this.pickerTarget = target;
      this.pickerOpen = true;
    },

    closePicker() {
      this.pickerOpen = false;
      this.pickerTarget = null;
    },

    /** 카드 1클릭 찜 토글 (기본 폴더에 바로 담기 / 이미 담겼으면 첫 항목 빼기) */
    async quickToggle(target) {
      if (!requireLogin('내 찜 폴더에 담으려면 로그인이 필요해요. 로그인 화면으로 이동할게요.')) return;
      await this.load();
      const existing = this.findMatching(target);
      const toast = useToastStore();
      try {
        if (existing.length) {
          await this.removeBookmark(existing[0].bookmarkId);
          toast.show('내 찜에서 뺐어요.');
        } else {
          await this.addBookmark({ ...target, folderId: this.defaultFolder?.folderId ?? null });
          toast.show('내 찜 폴더에 담았어요.', 'ok');
        }
      } catch (e) {
        handleApiError(e);
      }
    },

    async addBookmark(body) {
      const created = await bookmarksApi.add(body);
      this.items = [created, ...this.items.filter((i) => i.bookmarkId !== created.bookmarkId)];
      await this.refreshFolders();
      return created;
    },

    async updateBookmark(bookmarkId, body) {
      const updated = await bookmarksApi.update(bookmarkId, body);
      this.items = this.items.map((i) => (i.bookmarkId === bookmarkId ? updated : i));
      await this.refreshFolders();
      return updated;
    },

    async removeBookmark(bookmarkId) {
      await bookmarksApi.remove(bookmarkId);
      this.items = this.items.filter((i) => i.bookmarkId !== bookmarkId);
      await this.refreshFolders();
    },

    async createFolder(name) {
      const created = await bookmarksApi.createFolder(name);
      this.folders = [...this.folders, created];
      return created;
    },

    async renameFolder(folderId, name) {
      const updated = await bookmarksApi.renameFolder(folderId, name);
      this.folders = this.folders.map((f) => (f.folderId === folderId ? updated : f));
      this.items = this.items.map((it) => (it.folderId === folderId ? { ...it, folderName: updated.name } : it));
      return updated;
    },

    async deleteFolder(folderId) {
      await bookmarksApi.deleteFolder(folderId);
      this.folders = this.folders.filter((f) => f.folderId !== folderId);
      this.items = this.items.filter((it) => it.folderId !== folderId);
    },

    async refreshFolders() {
      try {
        this.folders = (await bookmarksApi.folders()) || this.folders;
      } catch {
        // 무시
      }
    },
  },
});
