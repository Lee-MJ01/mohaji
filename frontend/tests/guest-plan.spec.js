import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h, reactive } from 'vue';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const routerMock = vi.hoisted(() => ({ push: vi.fn(), replace: vi.fn(), route: { params: {}, query: {} } }));
vi.mock('vue-router', async (importOriginal) => ({
  ...(await importOriginal()),
  useRoute: () => routerMock.route,
  useRouter: () => ({ push: routerMock.push, replace: routerMock.replace }),
  onBeforeRouteLeave: () => {},
}));
vi.mock('@/api/plans', () => ({ plansApi: { create: vi.fn(), update: vi.fn(), get: vi.fn() } }));
vi.mock('@/api/attractions', () => ({ attractionsApi: { get: vi.fn() } }));
vi.mock('@/api/feeds', () => ({ feedsApi: { chargers: vi.fn() } }));
vi.mock('@/api/routes', () => ({ routesApi: { legs: vi.fn(), options: vi.fn(), optimize: vi.fn() } }));
vi.mock('@/api/transit', () => ({ transitApi: { stations: vi.fn(), timetable: vi.fn(), locate: vi.fn() } }));
vi.mock('@/api/auth', () => ({ authApi: { me: vi.fn(), login: vi.fn(), logout: vi.fn() } }));
vi.mock('@/composables/useLeafletMap', () => ({
  textNode: () => document.createElement('div'),
  useLeafletMap: () => ({
    whenReady: () => {}, getMap: () => ({}), clear() {}, addMarker() {}, addRoute() {}, fitTo() {}, invalidate() {}, onMoveEnd() {},
  }),
}));

import { plansApi } from '@/api/plans';
import { routesApi } from '@/api/routes';
import { transitApi } from '@/api/transit';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { useRouteLegs } from '@/composables/useRouteLegs';
import PlanEditorView from '@/views/plan/PlanEditorView.vue';
import PlanGuide from '@/components/plan/PlanGuide.vue';
import RouteOptionsPanel from '@/components/plan/RouteOptionsPanel.vue';
import TransitPicker from '@/components/plan/TransitPicker.vue';
import { GUEST_KEY, GUIDE_KEY, clearSnapshot, makeSnapshot, parsePrefill, readSnapshot, restoreSnapshot, writeSnapshot } from '@/utils/guestPlan';
import { newBlock } from '@/utils/plan';

const SEOUL = { areaCode: 1, siGunGuCode: 3, sidoName: '서울', gugunName: '강남구' };
const stop = (no, lat) => ({ uid: no, attractionNo: no, title: `장소${no}`, latitude: lat, longitude: 127 + no / 100, ...SEOUL });
const sampleState = () => {
  const b = { ...newBlock(SEOUL), items: [stop(1, 37.5), stop(2, 37.6)] };
  return {
    title: '서울 여행', startDate: '2026-12-10', endDate: '2026-12-11', budget: 50000, memo: '메모', isPublic: false,
    defaultMode: 'TRANSIT', autoWalk: true, dayStart: '09:00', curDay: 0, days: [[b], []], transits: {},
  };
};

const stubs = {
  PlanDayColumn: true, AttractionSearchPanel: true, SearchDock: { template: '<div><slot /></div>' },
  TransitPicker: true, EmptyBox: true, RouterLink: true, PlanGuide: true,
};
const mounted = [];
const mountEditor = async () => {
  const w = mount(PlanEditorView, { global: { stubs }, attachTo: document.body });
  mounted.push(w);
  await flushPromises();
  return w;
};

// 편집기의 디바운스 타이머가 다음 테스트로 새지 않게 매번 내린다
afterEach(() => { while (mounted.length) mounted.pop().unmount(); });

beforeEach(() => {
  setActivePinia(createPinia());
  vi.clearAllMocks();
  localStorage.clear();
  routerMock.route = reactive({ params: {}, query: {} });
});

describe('guestPlan 유틸', () => {
  it('스냅샷 저장 → 읽기 → 되살리기 (블록 uid 새로, 교통편 키도 같이)', () => {
    const s = sampleState();
    const b0 = s.days[0][0];
    s.transits = { [b0.uid]: { mode: 'TRAIN' }, nope: { mode: 'BUS' } };
    expect(writeSnapshot(s)).toBe(true);
    const snap = readSnapshot();
    expect(snap.title).toBe('서울 여행');
    const r = restoreSnapshot(snap, (it) => ({ ...it, uid: 99 }));
    expect(r.days[0][0].uid).not.toBe(b0.uid);
    expect(r.days[0][0].items).toHaveLength(2);
    expect(r.days[0][0].items[0].uid).toBe(99);
    expect(r.transits[r.days[0][0].uid]).toEqual({ mode: 'TRAIN' });
    expect(Object.keys(r.transits)).toHaveLength(1);
    expect(r.budget).toBe(50000);
    clearSnapshot();
    expect(readSnapshot()).toBeNull();
  });

  it('깨진 값·저장소 오류는 조용히 무시', () => {
    localStorage.setItem(GUEST_KEY, '{oops');
    expect(readSnapshot()).toBeNull();
    const spy = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked'); });
    expect(readSnapshot()).toBeNull();
    spy.mockRestore();
    const set = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('quota'); });
    expect(writeSnapshot(sampleState())).toBe(false);
    set.mockRestore();
    expect(makeSnapshot(sampleState()).v).toBe(1);
  });

  it('주소 미리 채우기 : 날짜 검증, 끝<시작이면 다음 날, sido 는 숫자만', () => {
    expect(parsePrefill({ start: '2026-12-10', end: '2026-12-13', sido: '6' })).toEqual({ startDate: '2026-12-10', endDate: '2026-12-13', sido: 6 });
    expect(parsePrefill({ start: '2026-12-10', end: '2026-12-01' }).endDate).toBe('2026-12-11');
    expect(parsePrefill({ start: '2026-02-31' }).startDate).toBeNull();
    expect(parsePrefill({ start: 'abc', sido: 'x' })).toEqual({ startDate: null, endDate: null, sido: null });
  });
});

describe('새 계획 편집 (비로그인)', () => {
  it('저장하면 스냅샷을 남기고 resume 주소로 로그인에 보낸다 (서버 저장 없음)', async () => {
    useAuthStore().user = null;
    const w = await mountEditor();
    await w.find('.title-input').setValue('내 여행');
    const saveButton = w.findAll('.planner-foot button').find((button) => button.text() === '저장');
    await saveButton.trigger('click');
    await flushPromises();
    expect(plansApi.create).not.toHaveBeenCalled();
    expect(readSnapshot().title).toBe('내 여행');
    expect(routerMock.push).toHaveBeenCalledWith({ name: 'login', query: { redirect: '/plans/new?resume=1' } });
    expect(useToastStore().items.some((t) => t.message.includes("저장하려면 로그인해 주세요"))).toBe(true);
  });

  it('열 때 보관된 계획을 되살리고, 비로그인은 길찾기·교통 서버를 부르지 않는다', async () => {
    useAuthStore().user = null;
    writeSnapshot(sampleState());
    const w = await mountEditor();
    expect(w.find('.title-input').element.value).toBe('서울 여행');
    expect(routesApi.legs).not.toHaveBeenCalled();
    expect(routesApi.optimize).not.toHaveBeenCalled();
    expect(transitApi.locate).not.toHaveBeenCalled();
  });

  it('주소의 start·end 로 날짜를 미리 채운다 (보관본이 없을 때)', async () => {
    useAuthStore().user = null;
    routerMock.route.query = { start: '2026-12-20', end: '2026-12-22' };
    const w = await mountEditor();
    const dates = w.findAll('.dates input[type=date]');
    expect(dates[0].element.value).toBe('2026-12-20');
    expect(dates[1].element.value).toBe('2026-12-22');
  });
});

describe('로그인 뒤 이어서 저장', () => {
  it('resume=1 이면 보관본을 자동 저장하고 비운다', async () => {
    useAuthStore().user = { userId: 'u' };
    writeSnapshot(sampleState());
    routerMock.route.query = { resume: '1' };
    plansApi.create.mockResolvedValue({ planId: 7 });
    await mountEditor();
    expect(plansApi.create).toHaveBeenCalledTimes(1);
    expect(plansApi.create.mock.calls[0][0].title).toBe('서울 여행');
    expect(plansApi.create.mock.calls[0][0].items).toHaveLength(2);
    expect(localStorage.getItem(GUEST_KEY)).toBeNull();
    expect(routerMock.replace).toHaveBeenCalledWith('/plans/7/edit');
  });

  it('resume 없이 열면 되살리기만 하고 자동 저장은 안 한다', async () => {
    useAuthStore().user = { userId: 'u' };
    writeSnapshot(sampleState());
    const w = await mountEditor();
    expect(w.find('.title-input').element.value).toBe('서울 여행');
    expect(plansApi.create).not.toHaveBeenCalled();
    expect(localStorage.getItem(GUEST_KEY)).not.toBeNull();
  });

  it('자동 저장이 실패하면 보관본은 남긴다', async () => {
    useAuthStore().user = { userId: 'u' };
    writeSnapshot(sampleState());
    routerMock.route.query = { resume: '1' };
    plansApi.create.mockRejectedValue(Object.assign(new Error('boom'), { status: 500 }));
    await mountEditor();
    expect(localStorage.getItem(GUEST_KEY)).not.toBeNull();
  });
});

describe('비로그인은 서버 길찾기·교통을 부르지 않는다', () => {
  it('useRouteLegs(enabled=false)', async () => {
    let legs;
    mount(defineComponent({ setup() { legs = useRouteLegs({ enabled: () => false }); return () => h('div'); } }));
    legs.refresh([{ key: 'k', from: {}, to: {}, mode: 'CAR', km: 1 }], true);
    await flushPromises();
    expect(routesApi.legs).not.toHaveBeenCalled();
    expect(legs.live.value).toBe(false);
  });

  it('이동 방법 패널·교통편 고르기', async () => {
    useAuthStore().user = null;
    const leg = { key: 'k', from: { latitude: 1, longitude: 1 }, to: { latitude: 2, longitude: 2 }, mode: 'TRANSIT', km: 3 };
    const p = mount(RouteOptionsPanel, { props: { leg }, global: { stubs: { Teleport: true } } });
    await flushPromises();
    expect(p.text()).toContain('로그인하면 볼 수 있어요');
    const blk = { ...newBlock(SEOUL), items: [stop(1, 37.5)] };
    const t = mount(TransitPicker, { props: { fromBlock: blk, toBlock: blk, date: '2026-12-10' } });
    await flushPromises();
    expect(t.text()).toContain('지금은 시간표를 불러올 수 없어요. 직접 입력해 주시면 일정에 반영돼요.');
    // 비로그인도 역 이름을 직접 적어 편 없이 저장할 수 있다 (역 위치 찾기 없이)
    const names = t.findAll('input.input');
    await names[0].setValue('서울역');
    await names[1].setValue('부산역');
    await t.findAll('button').find((b) => b.text().includes('편 없이')).trigger('click');
    await flushPromises();
    expect(t.emitted('save')[0][0]).toMatchObject({ fromName: '서울역', toName: '부산역', fromLat: null });
    expect(transitApi.locate).not.toHaveBeenCalled();
    expect(routesApi.options).not.toHaveBeenCalled();
    expect(routesApi.legs).not.toHaveBeenCalled();
    expect(transitApi.stations).not.toHaveBeenCalled();
    expect(transitApi.timetable).not.toHaveBeenCalled();
  });
});

describe('처음 오는 사람 안내', () => {
  it('3단계를 차례로 보이고 끝내면 다시 안 보인다', async () => {
    const w = mount(PlanGuide);
    expect(w.text()).toContain('여행지를 찾아요');
    await w.find('.pg-next').trigger('click');
    expect(w.text()).toContain('+ 를 눌러 담아요');
    await w.find('.pg-next').trigger('click');
    expect(w.text()).toContain('날짜 칸에 놓고 순서를 바꿔요');
    await w.find('.pg-next').trigger('click');
    expect(w.find('.plan-guide').exists()).toBe(false);
    expect(localStorage.getItem(GUIDE_KEY)).toBe('1');
    expect(mount(PlanGuide).find('.plan-guide').exists()).toBe(false);
  });

  it('닫기로도 영영 끝, 저장소를 못 써도 동작', async () => {
    const w = mount(PlanGuide);
    await w.find('.pg-close').trigger('click');
    expect(localStorage.getItem(GUIDE_KEY)).toBe('1');
    localStorage.clear();
    const set = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('x'); });
    const w2 = mount(PlanGuide);
    await w2.find('.pg-close').trigger('click');
    expect(w2.find('.plan-guide').exists()).toBe(false);
    set.mockRestore();
  });
});
