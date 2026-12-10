import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const push = vi.hoisted(() => vi.fn());
const httpGet = vi.hoisted(() => vi.fn());
vi.mock('@/router', () => ({ default: { push, currentRoute: { value: { fullPath: '/hotplaces/2' } } } }));
vi.mock('@/api/http', () => ({ default: { get: httpGet } }));
vi.mock('@/api/plans', () => ({ plansApi: { mine: vi.fn(), addItem: vi.fn() } }));
vi.mock('@/api/attractions', () => ({ attractionsApi: { nearby: vi.fn() } }));
vi.mock('@/api/feeds', () => ({ feedsApi: { chargers: vi.fn(), news: vi.fn() } }));
vi.mock('@/api/friends', () => ({ friendsApi: { list: vi.fn().mockResolvedValue([]) } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(), guguns: vi.fn().mockResolvedValue([]) } }));
vi.mock('@/api/rooms', () => ({ roomsApi: { taste: vi.fn(), tasteRecommendations: vi.fn().mockResolvedValue({ items: [] }) } }));

import { plansApi } from '@/api/plans';
import { attractionsApi } from '@/api/attractions';
import { regionsApi } from '@/api/regions';
import { roomsApi } from '@/api/rooms';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { usePlanPickerStore } from '@/stores/planPicker';
import { useRoomStore } from '@/stores/room';
import { requireLogin } from '@/utils/apiError';
import { newsSummary } from '@/utils/news';
import StepPanel from '@/components/ai/StepPanel.vue';
import NearbyTabs from '@/components/attraction/NearbyTabs.vue';
import RegionBlock from '@/components/plan/RegionBlock.vue';
import RoomHeader from '@/components/room/RoomHeader.vue';
import RoomOverview from '@/components/room/RoomOverview.vue';
import TasteBoard from '@/components/room/TasteBoard.vue';

describe('B8 비로그인은 서버를 부르지 않고 로그인 안내', () => {
  beforeEach(() => { setActivePinia(createPinia()); vi.clearAllMocks(); });

  it('requireLogin : 비로그인이면 안내 토스트 + 로그인 화면(redirect)으로', () => {
    expect(requireLogin()).toBe(false);
    expect(push).toHaveBeenCalledWith({ name: 'login', query: { redirect: '/hotplaces/2' } });
    expect(useToastStore().items).toHaveLength(1);
  });

  it('requireLogin : 로그인 중이면 true, 이동 없음', () => {
    useAuthStore().user = { userId: 'u' };
    expect(requireLogin()).toBe(true);
    expect(push).not.toHaveBeenCalled();
  });

  it('계획 담기 모달은 비로그인일 때 내 계획 API(401)를 부르지 않는다', async () => {
    await usePlanPickerStore().show(10);
    expect(plansApi.mine).not.toHaveBeenCalled();
    expect(push).toHaveBeenCalled();
  });
});

describe('B10 뉴스 요약 중복', () => {
  it('제목 - 언론사를 되풀이한 요약은 숨긴다', () => {
    expect(newsSummary({ title: '부산 바다 축제 열려 - 부산일보', source: '부산일보', summary: '부산 바다 축제 열려 부산일보' })).toBe('');
    expect(newsSummary({ title: '부산 바다 축제 열려 - 부산일보', source: '부산일보', summary: '부산 바다 축제 열려' })).toBe('');
    expect(newsSummary({ title: '제목', source: '', summary: '제목' })).toBe('');
  });
  it('실제 내용이 더 있으면 그대로 보여 준다', () => {
    const s = '올해 축제는 열흘 동안 해운대와 광안리에서 열리며 불꽃 공연이 이어집니다.';
    expect(newsSummary({ title: '부산 바다 축제', source: '일보', summary: s })).toBe(s);
    expect(newsSummary({ title: 'a', source: '', summary: '' })).toBe('');
  });
});

describe('B15 근처 관광지 탭 : 늦게 온 옛 응답이 끼어들지 않는다', () => {
  it('핫플 탭 응답이 근처 관광지 탭보다 늦게 와도 근처 관광지 탭은 로딩 → 결과 순서', async () => {
    let resolveHot;
    attractionsApi.nearby.mockImplementation((_no, { type }) => (type === 'hotplace'
      ? new Promise((r) => { resolveHot = r; })
      : Promise.resolve([{ no: 1, title: '가까운 곳', addr1: '', latitude: 1, longitude: 1, contentTypeId: 12 }])));
    const w = mount(NearbyTabs, {
      props: { attraction: { no: 5, title: 'x', latitude: 35, longitude: 129, overview: '' }, initial: 'info' },
      global: { plugins: [createPinia()], stubs: { PostcardCard: true, RouterLink: true } },
    });
    await flushPromises();
    const tabs = w.findAll('.tabs button');
    await tabs.find((b) => b.text().includes('핫플')).trigger('click'); // 응답 대기 중
    await tabs.find((b) => b.text().includes('근처 관광지')).trigger('click');
    expect(w.find('.panel').text()).not.toContain('가까운 관광지가 없어요'); // 빈 상태가 먼저 깜빡이지 않음
    resolveHot([]); // 옛 응답 (빈 목록) 이 뒤늦게 도착
    await flushPromises();
    expect(w.text()).not.toContain('가까운 관광지가 없어요');
    expect(w.find('.pc-grid').exists()).toBe(true);
  });
});

describe('B19 버튼 안에 버튼을 넣지 않는다', () => {
  it('교통편 연결 카드의 구간 선택은 바깥 div 의 형제 버튼이다', () => {
    setActivePinia(createPinia());
    const mkBlock = (uid, name) => ({ uid, name, sidoCode: 1, items: [{ uid: `${uid}-i`, title: name, latitude: 37, longitude: 127 }] });
    const w = mount(RegionBlock, {
      props: {
        d: 0, b: 1, block: mkBlock('b2', '부산'), link: { prev: mkBlock('b1', '서울'), same: false },
        transit: { mode: 'TRAIN', fromName: '서울역', toName: '부산역', minutes: 150, fare: 59800, depTime: '2026-12-20T09:00' },
        access: { in: { leg: { from: {}, to: {}, km: 1 }, res: { mode: 'TRANSIT', minutes: 10, estimated: false } } },
      },
      global: { plugins: [createPinia()], stubs: { RouterLink: true, RouteOptionsPanel: true, StopParking: true } },
    });
    const link = w.find('.region-link');
    expect(link.exists()).toBe(true);
    expect(link.element.tagName).toBe('DIV');
    expect(link.findAll('button button')).toHaveLength(0);
    expect(link.findAll('.region-link-main')).toHaveLength(1);
  });
});

describe('B11 AI 진행 제목', () => {
  it('진행 중에는 AI가 일하는 중, 끝나면 다 만들었어요', async () => {
    const w = mount(StepPanel, { props: { steps: ['일정을 점검했어요'], running: true } });
    expect(w.find('.ai-steps-head').text()).toBe('AI가 일하는 중');
    await w.setProps({ running: false });
    expect(w.find('.ai-steps-head').text()).toBe('다 만들었어요');
  });
});

describe('B12 방 관리 메뉴 Esc·재클릭으로 닫기', () => {
  it('버튼 재클릭과 Esc 키로 드롭다운이 닫힌다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useRoomStore().snapshot = {
      room: { roomId: 'r1', title: '부산방', status: 'PLANNING', ownerId: 'u1', inviteToken: 'tok' },
      me: { userId: 'u1', role: 'OWNER' },
      members: [{ userId: 'u1', userName: '방장', role: 'OWNER', online: true }],
    };
    const w = mount(RoomHeader, {
      props: { offline: false },
      global: { plugins: [pinia], provide: { roomFlash: { flashes: {} } }, stubs: { RouterLink: true } },
    });
    const btn = w.findAll('button').find((b) => b.text().includes('방 관리'));
    await btn.trigger('click');
    expect(w.find('.menu-panel').exists()).toBe(true);
    await btn.trigger('click'); // 재클릭
    expect(w.find('.menu-panel').exists()).toBe(false);
    await btn.trigger('click');
    expect(w.find('.menu-panel').exists()).toBe(true);
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    await flushPromises();
    expect(w.find('.menu-panel').exists()).toBe(false);
    w.unmount();
  });
});

describe('B13 확정 후 한눈에 카드', () => {
  it('확정된 방이면 확정된 계획안 제목과 표 수를 보여 준다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useRoomStore().snapshot = {
      room: { roomId: 'r1', title: '부산방', status: 'CONFIRMED', confirmedProposalId: 9, ownerId: 'u1' },
      me: { userId: 'u1', role: 'OWNER' },
      members: [{ userId: 'u1', userName: '방장', role: 'OWNER' }],
      wishes: [],
      tasks: [],
    };
    httpGet.mockResolvedValueOnce({ data: { proposals: [{ proposalId: 9, title: '바다 위주 A안', votes: 2 }] } });
    const w = mount(RoomOverview, {
      global: { plugins: [pinia], provide: { roomFlash: { flashes: {} } } },
    });
    await flushPromises();
    expect(w.text()).toContain('확정된 계획안');
    expect(w.text()).toContain('바다 위주 A안');
    expect(w.text()).toContain('2표를 받아 확정됐어요');
    expect(w.text()).not.toContain('표 2표');
  });
});

describe('B16 여행방 취향 탭 문구·전국 기본 선택', () => {
  it('갈려요·반반 중복 없이 표시되고 기본 지역은 전국이다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useRoomStore().snapshot = {
      room: { roomId: 'r1', title: '부산방', status: 'PLANNING', ownerId: 'u1' },
      me: { userId: 'u1', role: 'OWNER' },
      members: [],
      wishes: [{ wishId: 1 }],
    };
    regionsApi.sidos.mockResolvedValueOnce([{ sidoCode: 1, sidoName: '서울' }, { sidoCode: 6, sidoName: '부산' }]);
    roomsApi.taste.mockResolvedValueOnce({
      defaultSido: 6,
      members: [
        { userId: 'u1', userName: '민지', done: true, typeName: '여유', scores: { pace: -100, food: 0 } },
        { userId: 'u2', userName: '수진', done: true, typeName: '빡빡', scores: { pace: 100, food: 0 } },
      ],
      group: {
        count: 2,
        typeName: '취향이 달라서 더 재밌는 팀',
        tags: [],
        axes: [
          { key: 'pace', left: '여유', right: '빡빡', mean: 0, state: 'SPLIT', text: '여유 vs 빡빡' },
          { key: 'food', left: '구경', right: '먹방', mean: 0, state: 'MIXED', text: '반반' },
        ],
        tips: [],
        perDay: '하루 4~5곳이 알맞아요.',
      },
    });
    const w = mount(TasteBoard, {
      global: { plugins: [pinia], stubs: { RouterLink: true } },
    });
    await flushPromises();
    const states = w.findAll('.axis-head .state').map((el) => el.text());
    expect(states).toEqual(['갈려요 · 여유 vs 빡빡', '반반']);
    // 전국 추천으로 바뀌어 찜 지역(6)이 아니라 '전국'이 기본이다
    expect(w.find('select[aria-label="시도"]').element.value).toBe('ALL');
  });
});
