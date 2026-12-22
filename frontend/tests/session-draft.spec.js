import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { reactive } from 'vue';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const routerMock = vi.hoisted(() => ({
  push: vi.fn().mockResolvedValue(undefined),
  replace: vi.fn().mockResolvedValue(undefined),
  route: { params: {}, query: {}, fullPath: '/qna/new', name: 'qna-new', meta: { requiresAuth: true } },
}));

vi.mock('vue-router', async (importOriginal) => ({
  ...(await importOriginal()),
  useRoute: () => routerMock.route,
  useRouter: () => ({
    push: routerMock.push,
    replace: routerMock.replace,
    currentRoute: { value: routerMock.route },
  }),
  onBeforeRouteLeave: () => {},
}));

vi.mock('@/api/auth', () => ({
  authApi: { session: vi.fn(), login: vi.fn(), logout: vi.fn() },
}));
vi.mock('@/api/qna', () => ({
  qnaApi: { get: vi.fn(), create: vi.fn(), update: vi.fn() },
}));
vi.mock('@/api/community', () => ({
  boardsApi: { get: vi.fn(), create: vi.fn(), update: vi.fn() },
}));
vi.mock('@/api/hotplaces', () => ({
  hotplacesApi: { get: vi.fn(), create: vi.fn(), update: vi.fn() },
}));
vi.mock('@/api/places', () => ({
  placesApi: { status: vi.fn().mockResolvedValue({ available: false }), search: vi.fn(), reverse: vi.fn() },
}));
vi.mock('@/api/attractions', () => ({
  attractionsApi: { get: vi.fn(), list: vi.fn() },
}));
vi.mock('@/api/plans', () => ({
  plansApi: { get: vi.fn(), create: vi.fn(), update: vi.fn() },
}));
vi.mock('@/api/feeds', () => ({ feedsApi: { chargers: vi.fn() } }));
vi.mock('@/api/routes', () => ({ routesApi: { legs: vi.fn(), options: vi.fn(), optimize: vi.fn() } }));
vi.mock('@/api/transit', () => ({ transitApi: { stations: vi.fn(), timetable: vi.fn(), locate: vi.fn() } }));
vi.mock('@/utils/pwa', () => ({
  clearOfflinePlanCache: vi.fn().mockResolvedValue(undefined),
}));
vi.mock('@/composables/useLeafletMap', () => ({
  textNode: () => document.createElement('div'),
  useLeafletMap: () => ({
    whenReady: () => {},
    getMap: () => ({ on() {}, off() {} }),
    clear() {},
    addMarker() {},
    addRoute() {},
    fitTo() {},
    setView() {},
    invalidate() {},
    onMoveEnd() {},
  }),
}));

import { authApi } from '@/api/auth';
import { useAuthStore, setAuthSync } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { resetAuthReloading } from '@/utils/authSync';
import {
  DRAFT_TTL_MS,
  clearAllSessionDrafts,
  clearDraftCapturers,
  draftStorageKey,
  readSessionDraft,
  saveSessionDraft,
} from '@/utils/sessionDraft';
import QnaFormView from '@/views/qna/QnaFormView.vue';
import BoardFormView from '@/views/board/BoardFormView.vue';
import HotplaceFormView from '@/views/hotplace/HotplaceFormView.vue';
import PlanEditorView from '@/views/plan/PlanEditorView.vue';

const mounted = [];

function trackMount(component, options = {}) {
  const w = mount(component, options);
  mounted.push(w);
  return w;
}

function unmountNow(w) {
  const idx = mounted.indexOf(w);
  if (idx >= 0) mounted.splice(idx, 1);
  w.unmount();
}

function makeMockLocation() {
  return { reload: vi.fn(), replace: vi.fn() };
}

beforeEach(() => {
  setActivePinia(createPinia());
  vi.clearAllMocks();
  localStorage.clear();
  sessionStorage.clear();
  clearDraftCapturers();
  resetAuthReloading();
  setAuthSync({ notify: vi.fn(), subscribe: () => () => {}, close: () => {} });
  routerMock.route = reactive({
    params: {},
    query: {},
    fullPath: '/qna/new',
    name: 'qna-new',
    meta: { requiresAuth: true },
  });
});

afterEach(() => {
  while (mounted.length) mounted.pop().unmount();
  clearDraftCapturers();
  resetAuthReloading();
  setAuthSync(null);
});

describe('utils/sessionDraft.js', () => {
  it('같은 아이디는 1시간 안에 읽고, 다른 아이디·1시간 초과는 불러오지 않고 지운다', () => {
    const t0 = 1_000_000;
    expect(saveSessionDraft('qna:new', 'alice', { title: '질문', content: '본문' }, { now: () => t0 })).toBe(true);

    // 비로그인 상태에서는 복원하지 않되 저장본은 유지한다 (다시 로그인한 뒤 복원 가능)
    expect(readSessionDraft('qna:new', null, { now: () => t0 + 1000 })).toBeNull();
    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).not.toBeNull();

    // 같은 아이디는 1시간 안에 복원 가능
    expect(readSessionDraft('qna:new', 'alice', { now: () => t0 + DRAFT_TTL_MS })).toEqual({
      title: '질문',
      content: '본문',
    });

    // 다른 아이디로 읽으면 null 반환하고 지운다
    expect(readSessionDraft('qna:new', 'bob', { now: () => t0 + 1000 })).toBeNull();
    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).toBeNull();

    // 1시간 초과하면 버린다
    saveSessionDraft('board:new', 'alice', { title: '오래된 글' }, { now: () => t0 });
    expect(readSessionDraft('board:new', 'alice', { now: () => t0 + DRAFT_TTL_MS + 1 })).toBeNull();
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toBeNull();
  });

  it('직접 로그아웃하면 저장된 임시 초안을 모두 지운다', async () => {
    saveSessionDraft('qna:new', 'alice', { title: '질문' });
    saveSessionDraft('board:new', 'alice', { title: '글' });
    authApi.logout.mockResolvedValueOnce({});

    const auth = useAuthStore();
    auth.user = { userId: 'alice' };
    await auth.logout();

    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).toBeNull();
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toBeNull();
  });

  it('다른 아이디로 로그인하면 이전 아이디의 임시 초안을 지운다', async () => {
    saveSessionDraft('qna:new', 'alice', { title: '질문' });
    authApi.login.mockResolvedValueOnce({ userId: 'bob', userName: '밥' });

    const auth = useAuthStore();
    await auth.login('bob', 'pw');

    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).toBeNull();
  });

  it('같은 아이디로 다시 로그인하면 임시 초안을 유지한다', async () => {
    saveSessionDraft('qna:new', 'alice', { title: '질문' });
    authApi.login.mockResolvedValueOnce({ userId: 'alice', userName: '앨리스' });

    const auth = useAuthStore();
    await auth.login('alice', 'pw');

    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).not.toBeNull();
    clearAllSessionDrafts();
    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).toBeNull();
  });
});

describe('작성 화면 세션 만료 임시 보관 및 복원', () => {
  it('QnA 글: 세션 만료 시 보관하고 같은 아이디로 돌아오면 "쓰던 내용을 불러올까요?"로 되살린다', async () => {
    const auth = useAuthStore();
    auth.user = { userId: 'alice' };

    const w1 = trackMount(QnaFormView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();
    await w1.find('#f-title').setValue('부산 코스 질문');
    await w1.find('#f-content').setValue('해운대 근처 숙소 추천해 주세요');
    await w1.find('input[type="checkbox"]').setValue(true);

    const loc = makeMockLocation();
    await auth.expireSession({ currentRoute: { value: routerMock.route } }, { location: loc });
    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).toContain('부산 코스 질문');

    unmountNow(w1);
    resetAuthReloading();

    // 같은 아이디로 재진입 -> 확인하면 복원되고 임시 저장본은 삭제된다
    const confirm = useConfirmStore();
    const askSpy = vi.spyOn(confirm, 'ask').mockResolvedValueOnce(true);

    const w2 = trackMount(QnaFormView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();

    expect(askSpy).toHaveBeenCalledWith(expect.objectContaining({ title: '쓰던 내용을 불러올까요?' }));
    expect(w2.find('#f-title').element.value).toBe('부산 코스 질문');
    expect(w2.find('#f-content').element.value).toBe('해운대 근처 숙소 추천해 주세요');
    expect(w2.find('input[type="checkbox"]').element.checked).toBe(true);
    expect(sessionStorage.getItem(draftStorageKey('qna:new'))).toBeNull();
  });

  it('게시글: 세션 만료 시 보관하고 같은 아이디로 복원, 다른 아이디면 묻지 않고 지운다', async () => {
    routerMock.route = reactive({
      params: {},
      query: {},
      fullPath: '/boards/new',
      name: 'board-new',
      meta: { requiresAuth: true },
    });
    const auth = useAuthStore();
    auth.user = { userId: 'alice' };

    const stubs = { PlaceTagField: true, RouterLink: true };
    const w1 = trackMount(BoardFormView, { global: { stubs } });
    await flushPromises();
    await w1.find('#f-title').setValue('강릉 당일치기 후기');
    await w1.find('#f-content').setValue('바다가 정말 예뻤어요');

    await auth.expireSession({ currentRoute: { value: routerMock.route } }, { location: makeMockLocation() });
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toContain('강릉 당일치기 후기');

    unmountNow(w1);
    resetAuthReloading();

    // 다른 아이디로 들어오면 묻지 않고 지운다
    auth.user = { userId: 'bob' };
    const confirm = useConfirmStore();
    const askSpy = vi.spyOn(confirm, 'ask').mockResolvedValue(true);

    const wBob = trackMount(BoardFormView, { global: { stubs } });
    await flushPromises();
    expect(askSpy).not.toHaveBeenCalled();
    expect(wBob.find('#f-title').element.value).toBe('');
    expect(sessionStorage.getItem(draftStorageKey('board:new'))).toBeNull();
    unmountNow(wBob);

    // 다시 alice 로 보관 후 alice 로 복원
    saveSessionDraft('board:new', 'alice', { title: '강릉 당일치기 후기', content: '바다가 정말 예뻤어요', places: [], rating: null });
    auth.user = { userId: 'alice' };

    const wAlice = trackMount(BoardFormView, { global: { stubs } });
    await flushPromises();
    expect(askSpy).toHaveBeenCalledWith(expect.objectContaining({ title: '쓰던 내용을 불러올까요?' }));
    expect(wAlice.find('#f-title').element.value).toBe('강릉 당일치기 후기');
    expect(wAlice.find('#f-content').element.value).toBe('바다가 정말 예뻤어요');
  });

  it('핫플: 세션 만료 시 보관하고 같은 아이디로 돌아오면 되살린다', async () => {
    routerMock.route = reactive({
      params: {},
      query: {},
      fullPath: '/hotplaces/new',
      name: 'hotplace-new',
      meta: { requiresAuth: true },
    });
    const auth = useAuthStore();
    auth.user = { userId: 'alice' };

    const w1 = trackMount(HotplaceFormView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();
    await w1.find('#f-title').setValue('순천만 노을');
    await w1.find('#f-desc').setValue('해 질 녘이 최고예요');

    await auth.expireSession({ currentRoute: { value: routerMock.route } }, { location: makeMockLocation() });
    expect(sessionStorage.getItem(draftStorageKey('hotplace:new'))).toContain('순천만 노을');

    unmountNow(w1);
    resetAuthReloading();

    const confirm = useConfirmStore();
    const askSpy = vi.spyOn(confirm, 'ask').mockResolvedValueOnce(true);

    const w2 = trackMount(HotplaceFormView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();
    expect(askSpy).toHaveBeenCalledWith(expect.objectContaining({ title: '쓰던 내용을 불러올까요?' }));
    expect(w2.find('#f-title').element.value).toBe('순천만 노을');
    expect(w2.find('#f-desc').element.value).toBe('해 질 녘이 최고예요');
  });

  it('새 계획: 세션 만료 시 보관하고 같은 아이디로 돌아오면 되살린다', async () => {
    routerMock.route = reactive({
      params: {},
      query: {},
      fullPath: '/plans/new',
      name: 'plan-new',
      meta: {},
    });
    const auth = useAuthStore();
    auth.user = { userId: 'alice' };

    const stubs = {
      PlanDayColumn: true,
      AttractionSearchPanel: true,
      SearchDock: { template: '<div><slot /></div>' },
      TransitPicker: true,
      EmptyBox: true,
      RouterLink: true,
      PlanGuide: true,
      AiAssistPanel: true,
      MascotDog: true,
    };

    const w1 = trackMount(PlanEditorView, { global: { stubs } });
    await flushPromises();
    await w1.find('.title-input').setValue('제주 2박 3일');

    await auth.expireSession({ currentRoute: { value: routerMock.route } }, { location: makeMockLocation() });
    expect(sessionStorage.getItem(draftStorageKey('plan:new'))).toContain('제주 2박 3일');

    unmountNow(w1);
    resetAuthReloading();

    const confirm = useConfirmStore();
    const askSpy = vi.spyOn(confirm, 'ask').mockResolvedValueOnce(true);

    const w2 = trackMount(PlanEditorView, { global: { stubs } });
    await flushPromises();
    expect(askSpy).toHaveBeenCalledWith(expect.objectContaining({ title: '쓰던 내용을 불러올까요?' }));
    expect(w2.find('.title-input').element.value).toBe('제주 2박 3일');
    expect(sessionStorage.getItem(draftStorageKey('plan:new'))).toBeNull();
  });
});
