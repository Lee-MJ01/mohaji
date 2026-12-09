import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const push = vi.fn();
const route = { fullPath: '/ai', query: {} };
vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
  useRoute: () => route,
}));
vi.mock('@/api/ai', () => ({
  aiApi: {
    saveDraftAsPlan: vi.fn(),
    getDraftAlternatives: vi.fn(),
    swapDraftItem: vi.fn(),
  },
}));
vi.mock('@/api/http', () => ({ default: { post: vi.fn() } }));
vi.mock('@/composables/useLeafletMap', () => ({
  useLeafletMap: () => ({
    whenReady: (cb) => cb(),
    clear: vi.fn(),
    addMarker: vi.fn(() => ({ openTooltip: vi.fn() })),
    addRoute: vi.fn(),
    fitTo: vi.fn(),
    setView: vi.fn(),
    invalidate: vi.fn(),
  }),
}));

import DraftCard from '@/components/ai/DraftCard.vue';
import RegionBlock from '@/components/plan/RegionBlock.vue';
import { aiApi } from '@/api/ai';
import { useAuthStore } from '@/stores/auth';
import { checkHoursWarning, parseBreakRange, weekdayCode } from '@/utils/hours';

const draftWithCoords = {
  draftId: 'd-smart-1',
  title: '부산 1박 2일',
  startDate: '2026-12-21',
  endDate: '2026-12-22',
  days: [
    {
      dayNo: 1,
      date: '2026-12-21',
      weather: null,
      items: [
        { seq: 1, attractionNo: 10, name: '국제시장', contentType: '관광지', time: '10:00', stayMin: 90, reason: '시장 구경', lat: 35.101, lng: 129.028 },
        { seq: 2, attractionNo: 20, name: '해운대 팥빙수', contentType: '음식점', time: '18:00', stayMin: 60, reason: '저녁', lat: 35.158, lng: 129.160 },
      ],
    },
    {
      dayNo: 2,
      date: '2026-12-22',
      weather: null,
      items: [
        { seq: 1, attractionNo: 30, name: '광안리해수욕장', contentType: '관광지', time: '10:00', stayMin: 90, reason: '바다', lat: 35.153, lng: 129.118 },
      ],
    },
  ],
};

describe('C6 F3: AI 초안 지도 미리보기 & 1클릭 장소 교체', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    route.query = {};
  });

  it('좌표가 있는 초안은 지도 미리보기와 일차별 필터를 표시하고 접기/펼치기가 된다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useAuthStore().user = { userId: 'u1' };

    const wrapper = mount(DraftCard, {
      props: { draft: draftWithCoords },
      global: { plugins: [pinia], stubs: { 'router-link': true } },
    });

    expect(wrapper.find('.ai-map-wrap').exists()).toBe(true);
    const chips = wrapper.findAll('.ai-map-chip').map((c) => c.text());
    expect(chips).toEqual(['전체', '1일차', '2일차']);

    const toggle = wrapper.find('.ai-map-toggle');
    expect(toggle.text()).toContain('지도 접기');
    await toggle.trigger('click');
    expect(toggle.text()).toContain('지도 보기');
  });

  it('장소 바꾸기를 누르면 근처 같은 종류 후보를 불러오고 1클릭으로 초안을 교체한다', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useAuthStore().user = { userId: 'u1' };

    aiApi.getDraftAlternatives.mockResolvedValue({
      items: [
        { attractionNo: 21, name: '해운대 돼지국밥', contentType: '음식점', addr: '부산 해운대구', image: null, lat: 35.16, lng: 129.162, distanceKm: 0.4 },
        { attractionNo: 22, name: '동백 해물탕', contentType: '음식점', addr: '부산 해운대구', image: null, lat: 35.161, lng: 129.163, distanceKm: 0.7 },
      ],
    });
    const swappedDraft = {
      ...draftWithCoords,
      days: [
        {
          ...draftWithCoords.days[0],
          items: [
            draftWithCoords.days[0].items[0],
            { seq: 2, attractionNo: 21, name: '해운대 돼지국밥', contentType: '음식점', time: '18:00', stayMin: 60, reason: '근처 비슷한 곳으로 바꿨어요', lat: 35.16, lng: 129.162 },
          ],
        },
        draftWithCoords.days[1],
      ],
    };
    aiApi.swapDraftItem.mockResolvedValue(swappedDraft);

    const wrapper = mount(DraftCard, {
      props: { draft: draftWithCoords },
      global: { plugins: [pinia], stubs: { 'router-link': true } },
    });

    const swapButtons = wrapper.findAll('.ai-swap-btn');
    expect(swapButtons).toHaveLength(3);
    await swapButtons[1].trigger('click');
    await flushPromises();

    expect(aiApi.getDraftAlternatives).toHaveBeenCalledWith('d-smart-1', { dayNo: 1, seq: 2 });
    expect(wrapper.text()).toContain('해운대 돼지국밥');
    expect(wrapper.text()).toContain('동백 해물탕');

    await wrapper.find('.ai-swap-cand button').trigger('click');
    await flushPromises();

    expect(aiApi.swapDraftItem).toHaveBeenCalledWith('d-smart-1', { dayNo: 1, seq: 2, attractionNo: 21 });
    expect(wrapper.text()).toContain('해운대 돼지국밥');
    expect(wrapper.text()).not.toContain('해운대 팥빙수');
    expect(wrapper.emitted('update:draft')?.[0]?.[0]).toEqual(swappedDraft);
  });
});

describe('C6 F4: 영업시간·휴무일·브레이크타임 경고', () => {
  it('요일·브레이크타임 겹침을 정확히 판별하고 정보 없으면 조용히 비운다', () => {
    expect(weekdayCode('2026-12-21')).toBe('MON');
    expect(parseBreakRange('15:00~17:00')).toEqual({ start: 900, end: 1020 });

    const museum = { available: true, openHours: '09:00 ~ 18:00', restDate: '매주 월요일', closedDays: ['MON'], breakTime: null };
    expect(checkHoursWarning(museum, '2026-12-21', { arrive: 600, stay: 90 }).closedWarning).toBe('이 날 쉬는 날일 수 있어요');
    expect(checkHoursWarning(museum, '2026-12-22', { arrive: 600, stay: 90 }).hasWarning).toBe(false);

    const diner = { available: true, openHours: '11:00 ~ 21:00', restDate: '연중무휴', closedDays: [], breakTime: '15:00~17:00' };
    expect(checkHoursWarning(diner, '2026-12-22', { arrive: 930, stay: 60 }).breakWarning).toContain('브레이크타임(15:00~17:00)');
    expect(checkHoursWarning(diner, '2026-12-22', { arrive: 720, stay: 60 }).breakWarning).toBe('');

    expect(checkHoursWarning({ available: false }, '2026-12-21', { arrive: 600, stay: 60 }).hasWarning).toBe(false);
    expect(checkHoursWarning(null, '2026-12-21', { arrive: 600, stay: 60 }).hasWarning).toBe(false);
  });

  it('편집기 RegionBlock 에 휴무일과 브레이크타임 경고를 표시한다', () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useAuthStore().user = { userId: 'u1' };

    const wrapper = mount(RegionBlock, {
      props: {
        d: 0,
        b: 0,
        date: '2026-12-21', // 월요일
        block: {
          uid: 'blk-1',
          sidoCode: 6,
          name: '부산',
          items: [
            { uid: 'it-1', attractionNo: 101, title: '부산시립박물관', contentTypeId: 14 },
            { uid: 'it-2', attractionNo: 102, title: '해운대 식당', contentTypeId: 39 },
          ],
        },
        link: { prev: null, same: false },
        times: {
          'it-1': { arrive: 600, depart: 690, stay: 90 },
          'it-2': { arrive: 915, depart: 975, stay: 60 },
        },
        hoursByNo: {
          101: { attractionNo: 101, available: true, openHours: '09:00 ~ 18:00', restDate: '매주 월요일', closedDays: ['MON'], breakTime: null },
          102: { attractionNo: 102, available: true, openHours: '11:00 ~ 21:00', restDate: null, closedDays: [], breakTime: '15:00~17:00' },
        },
      },
      global: { plugins: [pinia] },
    });

    expect(wrapper.text()).toContain('이 날 쉬는 날일 수 있어요');
    expect(wrapper.text()).toContain('브레이크타임(15:00~17:00)과 겹칠 수 있어요');
  });
});
