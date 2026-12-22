import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { reactive, ref } from 'vue';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const routerMock = vi.hoisted(() => ({
  push: vi.fn().mockResolvedValue(undefined),
  replace: vi.fn().mockResolvedValue(undefined),
  route: { params: { id: 'room-1' }, query: {}, fullPath: '/rooms/room-1', name: 'room', meta: { requiresAuth: true } },
}));
const socketMock = vi.hoisted(() => ({
  stop: vi.fn(),
  setViewing: vi.fn(),
}));

vi.mock('vue-router', async (importOriginal) => ({
  ...(await importOriginal()),
  useRoute: () => routerMock.route,
  useRouter: () => ({
    push: routerMock.push,
    replace: routerMock.replace,
    currentRoute: { value: routerMock.route },
  }),
}));

vi.mock('@/api/auth', () => ({
  authApi: { session: vi.fn(), login: vi.fn(), logout: vi.fn() },
}));
vi.mock('@/api/members', () => ({
  membersApi: {
    me: vi.fn().mockResolvedValue({ userId: 'alice', userName: '앨리스', emailId: 'a', emailDomain: 'test.com' }),
    stats: vi.fn().mockResolvedValue({ plans: 1, hotplaces: 0, boards: 0 }),
    withdraw: vi.fn().mockResolvedValue({}),
  },
}));
vi.mock('@/api/rooms', () => ({
  roomsApi: {
    snapshot: vi.fn(),
    permissionRequests: vi.fn().mockResolvedValue([]),
    myPermissionRequest: vi.fn().mockResolvedValue({ pending: false }),
  },
}));
vi.mock('@/composables/useRoomSocket', () => ({
  useRoomSocket: () => ({
    status: ref('online'),
    stop: socketMock.stop,
    setViewing: socketMock.setViewing,
  }),
}));
vi.mock('@/utils/pwa', () => ({
  clearOfflinePlanCache: vi.fn().mockResolvedValue(undefined),
}));

import { authApi } from '@/api/auth';
import { membersApi } from '@/api/members';
import { roomsApi } from '@/api/rooms';
import { clearOfflinePlanCache } from '@/utils/pwa';
import { useAuthStore, setAuthSync } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useRoomStore } from '@/stores/room';
import { resetAuthReloading } from '@/utils/authSync';
import { GUEST_KEY } from '@/utils/guestPlan';
import { TASTE_PENDING_KEY } from '@/utils/tastePending';
import {
  AI_GUEST_CONV_KEY,
  RECENT_ENDPOINTS_KEY,
  clearPersonalBrowserStorage,
} from '@/utils/personalStorage';
import { draftStorageKey, saveSessionDraft } from '@/utils/sessionDraft';
import MyPageView from '@/views/member/MyPageView.vue';
import RoomView from '@/views/room/RoomView.vue';

function seedPersonalStorage() {
  localStorage.setItem(RECENT_ENDPOINTS_KEY, JSON.stringify([{ name: '우리 집', lat: 37.5, lng: 127.0 }]));
  localStorage.setItem(GUEST_KEY, JSON.stringify({ v: 1, title: '임시 계획', startDate: '2026-12-10', endDate: '2026-12-11', days: [[], []] }));
  localStorage.setItem('enjoytrip.plan.view', 'timeline');
  sessionStorage.setItem(AI_GUEST_CONV_KEY, 'conv-123');
  sessionStorage.setItem(TASTE_PENDING_KEY, 'ABABABABABAB');
  saveSessionDraft('board:new', 'alice', { title: '임시 글', content: '본문' });
}

function expectPersonalStorageCleared() {
  expect(localStorage.getItem(RECENT_ENDPOINTS_KEY)).toBeNull();
  expect(localStorage.getItem(GUEST_KEY)).toBeNull();
  expect(sessionStorage.getItem(AI_GUEST_CONV_KEY)).toBeNull();
  expect(sessionStorage.getItem(TASTE_PENDING_KEY)).toBeNull();
}

const mounted = [];

beforeEach(() => {
  setActivePinia(createPinia());
  vi.clearAllMocks();
  localStorage.clear();
  sessionStorage.clear();
  resetAuthReloading();
  clearOfflinePlanCache.mockResolvedValue(undefined);
  setAuthSync({ notify: vi.fn(), subscribe: () => () => {}, close: () => {} });
  routerMock.route = reactive({
    params: { id: 'room-1' },
    query: {},
    fullPath: '/rooms/room-1',
    name: 'room',
    meta: { requiresAuth: true },
  });
});

afterEach(() => {
  while (mounted.length) mounted.pop().unmount();
  resetAuthReloading();
  setAuthSync(null);
});

describe('개인정보 저장소 정리 (로그아웃·탈퇴·계정 전환)', () => {
  it('clearPersonalBrowserStorage 는 개인정보 저장소 4종만 지우고 UI 설정은 남긴다', () => {
    seedPersonalStorage();
    clearPersonalBrowserStorage();
    expectPersonalStorageCleared();
    expect(localStorage.getItem('enjoytrip.plan.view')).toBe('timeline');
  });

  it('로그아웃 시 개인정보 저장소 4종·오프라인 캐시·임시 초안·방 스토어를 비운다', async () => {
    seedPersonalStorage();
    authApi.logout.mockResolvedValueOnce({});

    const auth = useAuthStore();
    const room = useRoomStore();
    auth.user = { userId: 'alice' };
    room.snapshot = { room: { roomId: 'room-1' } };

    await auth.logout();

    expectPersonalStorageCleared();
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toBeNull();
    expect(clearOfflinePlanCache).toHaveBeenCalledTimes(1);
    expect(room.snapshot).toBeNull();
  });

  it('회원 탈퇴 시 개인정보 저장소 4종·savedUserId·임시 초안·오프라인 캐시를 비우고 다른 탭에 알린다', async () => {
    const notify = vi.fn();
    setAuthSync({ notify, subscribe: () => () => {}, close: () => {} });
    seedPersonalStorage();
    localStorage.setItem('savedUserId', 'alice');

    const auth = useAuthStore();
    auth.user = { userId: 'alice', userName: '앨리스' };
    const confirm = useConfirmStore();
    vi.spyOn(confirm, 'ask').mockResolvedValueOnce(true);

    const w = mount(MyPageView, { global: { stubs: { RouterLink: true, MascotStroll: true } } });
    mounted.push(w);
    await flushPromises();

    const withdrawBtn = w.findAll('button').find((b) => b.text().includes('탈퇴하기'));
    await withdrawBtn.trigger('click');
    await flushPromises();

    expect(membersApi.withdraw).toHaveBeenCalledTimes(1);
    expectPersonalStorageCleared();
    expect(localStorage.getItem('savedUserId')).toBeNull();
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toBeNull();
    expect(clearOfflinePlanCache).toHaveBeenCalledTimes(1);
    expect(auth.user).toBeNull();
    expect(notify).toHaveBeenCalledWith('logout');
    expect(routerMock.push).toHaveBeenCalledWith('/');
  });

  it('다른 탭에서 다른 계정으로 전환하면 개인정보 저장소·임시 초안·오프라인 캐시를 비운다', async () => {
    seedPersonalStorage();
    const auth = useAuthStore();
    auth.user = { userId: 'alice' };
    auth.loaded = true;
    const reload = vi.fn();

    await auth.applyRemoteAuth(
      { type: 'login', userId: 'bob', at: 100 },
      { currentRoute: { value: { name: 'home', fullPath: '/', meta: {} } } },
      { reload },
    );

    expectPersonalStorageCleared();
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toBeNull();
    expect(clearOfflinePlanCache).toHaveBeenCalledTimes(1);
    expect(reload).toHaveBeenCalledTimes(1);
  });

  it('세션 만료 후 다른 아이디로 로그인(계정 전환)하면 개인정보 저장소와 이전 초안을 비운다', async () => {
    const auth = useAuthStore();
    auth.user = { userId: 'alice' };
    await auth.expireSession(
      { currentRoute: { value: routerMock.route } },
      { location: { reload: vi.fn(), replace: vi.fn() } },
    );
    seedPersonalStorage();
    resetAuthReloading();
    auth.user = null;
    clearOfflinePlanCache.mockClear();

    authApi.login.mockResolvedValueOnce({ userId: 'bob', userName: '밥' });
    await auth.login('bob', 'pw');

    expectPersonalStorageCleared();
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toBeNull();
    expect(clearOfflinePlanCache).toHaveBeenCalledTimes(1);
  });

  it('비회원 상태에서 처음 로그인하면 이어서 저장용 비회원 임시 계획·취향 답·AI 대화 id 를 유지한다', async () => {
    localStorage.setItem(GUEST_KEY, JSON.stringify({ v: 1, title: '비회원 계획' }));
    sessionStorage.setItem(AI_GUEST_CONV_KEY, 'guest-conv');
    sessionStorage.setItem(TASTE_PENDING_KEY, 'ABABABABABAB');

    authApi.login.mockResolvedValueOnce({ userId: 'alice', userName: '앨리스' });
    const auth = useAuthStore();
    await auth.login('alice', 'pw');

    expect(localStorage.getItem(GUEST_KEY)).not.toBeNull();
    expect(sessionStorage.getItem(AI_GUEST_CONV_KEY)).toBe('guest-conv');
    expect(sessionStorage.getItem(TASTE_PENDING_KEY)).toBe('ABABABABABAB');
  });
});

describe('RoomView 세션 만료 공통 처리 통일', () => {
  it('방 불러오기 401 시 소켓을 멈추고 auth.expireSession 으로 위임한다', async () => {
    const auth = useAuthStore();
    auth.user = { userId: 'alice' };
    const expireSpy = vi.spyOn(auth, 'expireSession').mockResolvedValueOnce(undefined);
    roomsApi.snapshot.mockRejectedValueOnce(Object.assign(new Error('로그인이 필요해요.'), { status: 401 }));

    const stubs = {
      EmptyBox: true,
      RoomHeader: true,
      RoomStageBar: true,
      RoomOverview: true,
      DatePoll: true,
      WishBoard: true,
      ProposalBoard: true,
      TaskList: true,
      TasteBoard: true,
      ExpenseBoard: true,
      RoomChat: true,
      RouterLink: true,
    };

    const w = mount(RoomView, { global: { stubs } });
    mounted.push(w);
    await flushPromises();

    expect(socketMock.stop).toHaveBeenCalledTimes(1);
    expect(expireSpy).toHaveBeenCalledTimes(1);
    expect(routerMock.replace).not.toHaveBeenCalled();
  });
});
