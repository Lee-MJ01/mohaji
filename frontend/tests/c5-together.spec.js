import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';

vi.mock('@/api/rooms', () => ({
  roomsApi: {
    receiptImageUrl: (id, path) => (path ? `/api/rooms/${id}/expenses/receipt-image?path=${encodeURIComponent(path)}` : ''),
    expenses: vi.fn(),
    addExpense: vi.fn(),
    updateExpense: vi.fn(),
    removeExpense: vi.fn(),
    addWish: vi.fn(),
    updateWish: vi.fn(),
    removeWish: vi.fn(),
    like: vi.fn(),
    unlike: vi.fn(),
  },
}));
vi.mock('@/api/attractions', () => ({ attractionsApi: { list: vi.fn() } }));
vi.mock('@/api/places', () => ({ placesApi: { status: vi.fn(), search: vi.fn() } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn() } }));
vi.mock('@/api/bookmarks', () => ({
  bookmarksApi: {
    folders: vi.fn(),
    createFolder: vi.fn(),
    renameFolder: vi.fn(),
    deleteFolder: vi.fn(),
    list: vi.fn(),
    add: vi.fn(),
    update: vi.fn(),
    remove: vi.fn(),
  },
}));
vi.mock('@/api/notifications', () => ({
  notificationsApi: {
    unreadCount: vi.fn(),
    list: vi.fn(),
    markRead: vi.fn(),
    markAllRead: vi.fn(),
    remove: vi.fn(),
  },
}));

import { roomsApi } from '@/api/rooms';
import { attractionsApi } from '@/api/attractions';
import { placesApi } from '@/api/places';
import { regionsApi } from '@/api/regions';
import { bookmarksApi } from '@/api/bookmarks';
import { notificationsApi } from '@/api/notifications';
import { useAuthStore } from '@/stores/auth';
import { useRoomStore } from '@/stores/room';
import { useBookmarksStore } from '@/stores/bookmarks';
import ExpenseBoard from '@/components/room/ExpenseBoard.vue';
import WishBoard from '@/components/room/WishBoard.vue';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';
import NotificationBell from '@/components/layout/NotificationBell.vue';
import BookmarkPickerModal from '@/components/common/BookmarkPickerModal.vue';

const stub = { template: '<div />' };
function makeRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: stub },
      { path: '/friends', component: stub },
      { path: '/bookmarks', component: stub },
      { path: '/attractions/:no', component: stub },
      { path: '/rooms/:id', component: stub },
    ],
  });
}

describe('C5 — 함께 쓰는 기능 (F2·D8·F7·F8)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    regionsApi.sidos.mockResolvedValue([{ sidoCode: 6, sidoName: '부산' }]);
    placesApi.status.mockResolvedValue({ available: true });
    attractionsApi.list.mockResolvedValue({ items: [], total: 0 });
  });

  it('F2 ExpenseBoard: 지출 요약·정산 송금 목록을 보여 주고 새 지출을 등록한다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    const room = useRoomStore();
    room.snapshot = {
      room: { roomId: 'r1', title: '부산 여행', budgetPerPerson: 200000, tripStart: '2026-12-20' },
      me: { userId: 'u1', role: 'OWNER' },
      members: [
        { userId: 'u1', userName: '민수' },
        { userId: 'u2', userName: '지영' },
      ],
      wishes: [],
      tasks: [],
      messages: [],
      availability: {},
    };
    roomsApi.expenses.mockResolvedValue({
      totalAmount: 100000,
      count: 1,
      perPersonAvg: 50000,
      budgetPerPerson: 200000,
      expenses: [
        {
          expenseId: 1, title: '광안리 숙소', category: 'LODGING', amount: 100000,
          payerId: 'u1', payerName: '민수', spentDate: '2026-12-20',
          shares: [
            { userId: 'u1', userName: '민수', shareAmount: 50000 },
            { userId: 'u2', userName: '지영', shareAmount: 50000 },
          ],
        },
      ],
      balances: [
        { userId: 'u1', userName: '민수', paid: 100000, share: 50000, balance: 50000 },
        { userId: 'u2', userName: '지영', paid: 0, share: 50000, balance: -50000 },
      ],
      transfers: [
        { fromUserId: 'u2', fromUserName: '지영', toUserId: 'u1', toUserName: '민수', amount: 50000 },
      ],
    });
    roomsApi.addExpense.mockResolvedValue({ expenseId: 2 });

    const w = mount(ExpenseBoard, { global: { plugins: [pinia] } });
    await flushPromises();

    expect(w.text()).toContain('100,000원');
    expect(w.text()).toContain('지영');
    expect(w.text()).toContain('민수');
    expect(w.text()).toContain('50,000원');

    await w.get('.summary-box button').trigger('click');
    await w.get('#exp-title').setValue('해운대 횟집');
    await w.get('#exp-amount').setValue('60000');
    await w.get('form.exp-form').trigger('submit');
    await flushPromises();

    expect(roomsApi.addExpense).toHaveBeenCalledWith('r1', expect.objectContaining({
      title: '해운대 횟집',
      amount: 60000,
      payerId: 'u1',
      participantIds: ['u1', 'u2'],
    }));
  });

  it('D8 WishBoard: 카카오 장소 검색 결과에서 찜 버튼으로 바로 저장한다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    const router = makeRouter();
    await router.push('/');
    await router.isReady();
    const room = useRoomStore();
    room.snapshot = {
      room: { roomId: 'r1', title: '부산 여행' },
      me: { userId: 'u1', role: 'OWNER' },
      members: [{ userId: 'u1', userName: '민수' }],
      wishes: [],
      tasks: [],
      messages: [],
      availability: {},
    };
    placesApi.search.mockResolvedValue({
      live: true,
      places: [{ kakaoId: 'k77', name: '해운대 암소갈비', addr: '부산 해운대구', lat: 35.16, lng: 129.16, sidoCode: 6, gugunCode: 16, kind: 'PLACE' }],
    });
    roomsApi.addWish.mockResolvedValue({
      wishId: 50, roomId: 'r1', attractionNo: null, kakaoPlaceId: 'k77',
      title: '해운대 암소갈비', addr1: '부산 해운대구', latitude: 35.16, longitude: 129.16,
      placeKind: 'PLACE', addedBy: 'u1', addedByName: '민수', likeCount: 0, likedByMe: false,
    });

    const w = mount(WishBoard, { global: { plugins: [pinia, router] } });
    await flushPromises();

    await w.get('#wish-keyword').setValue('암소갈비');
    await w.get('form.wish-search').trigger('submit');
    await flushPromises();

    const kakaoWishBtn = w.get('.kakao-box button.btn-yellow');
    expect(kakaoWishBtn.text()).toBe('찜');
    await kakaoWishBtn.trigger('click');
    await flushPromises();

    expect(roomsApi.addWish).toHaveBeenCalledWith('r1', expect.objectContaining({
      kakaoPlaceId: 'k77',
      placeName: '해운대 암소갈비',
    }));
    expect(w.text()).toContain('카카오');
    expect(w.text()).toContain('해운대 암소갈비');
  });

  it('F7 AttractionSearchPanel: 내 찜 탭에서 폴더별 장소를 불러와 일정에 담는다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    const router = makeRouter();
    await router.push('/');
    await router.isReady();
    const auth = useAuthStore();
    auth.user = { userId: 'u1', userName: '민수' };
    bookmarksApi.folders.mockResolvedValue([
      { folderId: 1, name: '기본 찜', isDefault: true, itemCount: 1 },
      { folderId: 2, name: '부산 맛집', isDefault: false, itemCount: 1 },
    ]);
    bookmarksApi.list.mockResolvedValue([
      { bookmarkId: 11, folderId: 1, folderName: '기본 찜', targetType: 'ATTRACTION', attractionNo: 58618, title: '해운대해수욕장', addr: '부산 해운대구' },
      { bookmarkId: 12, folderId: 2, folderName: '부산 맛집', targetType: 'HOTPLACE', hotplaceId: 5, title: '광안리 브런치', addr: '부산 수영구', lat: 35.15, lng: 129.11, sidoCode: 6 },
    ]);

    const w = mount(AttractionSearchPanel, {
      props: { modelValue: false },
      global: { plugins: [pinia, router] },
    });
    await flushPromises();

    await w.get('button[aria-label="내 찜 폴더에서 불러오기"]').trigger('click');
    await flushPromises();
    expect(w.text()).toContain('해운대해수욕장');
    expect(w.text()).toContain('광안리 브런치');

    await w.get('#editor-bm-folder').setValue('2');
    expect(w.text()).not.toContain('해운대해수욕장');
    expect(w.text()).toContain('광안리 브런치');

    await w.get('button[aria-label="광안리 브런치 일정에 담기"]').trigger('click');
    expect(w.emitted('add-bookmark')?.[0]?.[0]?.bookmarkId).toBe(12);
  });

  it('F7 BookmarkPickerModal: 새 폴더를 만들고 선택한 폴더에 장소를 담는다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    const router = makeRouter();
    await router.push('/');
    await router.isReady();
    const auth = useAuthStore();
    auth.user = { userId: 'u1', userName: '민수' };
    bookmarksApi.folders.mockResolvedValue([{ folderId: 1, name: '기본 찜', isDefault: true, itemCount: 0 }]);
    bookmarksApi.list.mockResolvedValue([]);
    bookmarksApi.createFolder.mockResolvedValue({ folderId: 2, name: '제주 카페', isDefault: false, itemCount: 0 });
    bookmarksApi.add.mockResolvedValue({ bookmarkId: 9, folderId: 2, targetType: 'ATTRACTION', attractionNo: 100, title: '협재해변' });

    const store = useBookmarksStore();
    await store.openPicker({ targetType: 'ATTRACTION', attractionNo: 100, title: '협재해변' });

    const w = mount(BookmarkPickerModal, { global: { plugins: [pinia, router] } });
    await flushPromises();

    await w.get('#bm-new-folder-name').setValue('제주 카페');
    await w.get('form.bm-new-folder').trigger('submit');
    await flushPromises();
    expect(bookmarksApi.createFolder).toHaveBeenCalledWith('제주 카페');

    await w.get('.form-actions .btn-coral').trigger('click');
    await flushPromises();
    expect(bookmarksApi.add).toHaveBeenCalledWith(expect.objectContaining({ folderId: 2, attractionNo: 100 }));
  });

  it('F8 NotificationBell: 헤더 배지에 안 읽은 개수를 표시하고 클릭 시 읽음 처리·이동한다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    const router = makeRouter();
    await router.push('/');
    await router.isReady();
    const pushSpy = vi.spyOn(router, 'push');

    const auth = useAuthStore();
    auth.user = { userId: 'u1', userName: '민수' };
    notificationsApi.unreadCount.mockResolvedValueOnce({ count: 2 }).mockResolvedValue({ count: 1 });
    notificationsApi.list.mockResolvedValue({
      unreadCount: 2,
      items: [
        { notificationId: 101, type: 'FRIEND_REQUEST', title: '새 친구 요청이 왔어요', body: '지영님이 요청했어요.', link: '/friends', read: false, createdAt: new Date().toISOString() },
      ],
    });
    notificationsApi.markRead.mockResolvedValue({ unreadCount: 1 });
    notificationsApi.markAllRead.mockResolvedValue({ unreadCount: 0 });

    const w = mount(NotificationBell, { global: { plugins: [pinia, router] } });
    await flushPromises();

    expect(w.get('.notif-badge').text()).toBe('2');

    await w.get('.notif-btn').trigger('click');
    await flushPromises();
    expect(w.text()).toContain('새 친구 요청이 왔어요');

    await w.get('.notif-go').trigger('click');
    await flushPromises();
    expect(notificationsApi.markRead).toHaveBeenCalledWith(101);
    expect(pushSpy).toHaveBeenCalledWith('/friends');
    expect(w.get('.notif-badge').text()).toBe('1');
  });
});
