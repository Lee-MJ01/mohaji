import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const addRoute = vi.fn();
const addMarker = vi.fn(() => ({ openTooltip: vi.fn() }));
const clear = vi.fn();
const fitTo = vi.fn();

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn() }),
  useRoute: () => ({ fullPath: '/ai', query: {} }),
}));
vi.mock('@/api/ai', () => ({
  aiApi: { saveDraftAsPlan: vi.fn(), getDraftAlternatives: vi.fn(), swapDraftItem: vi.fn() },
}));
vi.mock('@/api/http', () => ({ default: { post: vi.fn() } }));
vi.mock('@/composables/useLeafletMap', () => ({
  useLeafletMap: () => ({
    whenReady: (cb) => cb(),
    clear,
    addMarker,
    addRoute,
    fitTo,
    setView: vi.fn(),
    invalidate: vi.fn(),
  }),
}));

import DraftCard from '@/components/ai/DraftCard.vue';
import { useAuthStore } from '@/stores/auth';

function mountCard(draft) {
  const pinia = createPinia();
  setActivePinia(pinia);
  useAuthStore().user = { userId: 'u1' };
  return mount(DraftCard, {
    props: { draft },
    global: { plugins: [pinia], stubs: { 'router-link': true } },
  });
}

const multiCityDraft = {
  draftId: 'd-mc-1',
  title: '서울 → 부산 → 서울 2박 3일',
  region: { sidoCode: 1, gugunCode: null, name: '서울 → 부산 → 서울' },
  startDate: '2026-05-01',
  endDate: '2026-05-03',
  people: 2,
  dayRegions: [
    { sidoCode: 1, gugunCode: null, name: '서울' },
    { sidoCode: 6, gugunCode: null, name: '부산' },
    { sidoCode: 1, gugunCode: null, name: '서울' },
  ],
  moves: [
    {
      dayNo: 2,
      from: '서울',
      to: '부산',
      mode: 'TRAIN',
      carrier: 'KTX',
      vehicleNo: '011',
      depName: '서울역',
      arrName: '부산역',
      depTime: '08:00',
      arrTime: '10:40',
      minutes: 160,
      fare: 59800,
      estimated: false,
      reference: true,
    },
    {
      dayNo: 3,
      from: '부산',
      to: '서울',
      mode: 'EXPRESS',
      carrier: '우등고속',
      vehicleNo: null,
      depName: '부산종합버스터미널',
      arrName: '서울경부',
      depTime: '09:00',
      arrTime: '13:30',
      minutes: 270,
      fare: 36000,
      estimated: false,
      reference: false,
    },
  ],
  days: [
    {
      dayNo: 1,
      date: '2026-05-01',
      weather: null,
      items: [
        { seq: 1, attractionNo: 10, name: '경복궁', time: '10:00', stayMin: 90, lat: 37.579, lng: 126.977 },
        { seq: 2, attractionNo: 11, name: '북촌한옥마을', time: '12:00', stayMin: 60, lat: 37.582, lng: 126.985 },
      ],
    },
    {
      dayNo: 2,
      date: '2026-05-02',
      weather: null,
      items: [
        { seq: 1, attractionNo: 20, name: '해운대', time: '11:30', stayMin: 90, lat: 35.158, lng: 129.160 },
        { seq: 2, attractionNo: 21, name: '광안리', time: '14:00', stayMin: 90, lat: 35.153, lng: 129.118 },
      ],
    },
    {
      dayNo: 3,
      date: '2026-05-03',
      weather: null,
      items: [
        { seq: 1, attractionNo: 30, name: '코엑스', time: '14:30', stayMin: 90, lat: 37.512, lng: 127.059 },
      ],
    },
  ],
};

describe('DraftCard 여러 도시 일정 표시 (U7)', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('이동하는 날 첫 줄에 이동 줄과 일차 도시 이름을 표시한다', () => {
    const wrapper = mountCard(multiCityDraft);

    const cities = wrapper.findAll('.ai-day-city').map((el) => el.text());
    expect(cities).toEqual(['서울', '부산', '서울']);

    const days = wrapper.findAll('.ai-day');
    expect(days[0].find('.ai-move').exists()).toBe(false);

    const day2Move = days[1].find('.ai-move');
    expect(day2Move.exists()).toBe(true);
    expect(day2Move.text()).toContain('🚄 서울 → 부산');
    expect(day2Move.text()).toContain('08:00 → 10:40');
    expect(day2Move.text()).toContain('KTX 011');
    expect(day2Move.text()).toContain('서울역 → 부산역');
    expect(day2Move.text()).toContain('2시간 40분');
    expect(day2Move.text()).toContain('59,800원');
    expect(day2Move.text()).toContain('참고 시간표');

    const day3Move = days[2].find('.ai-move');
    expect(day3Move.exists()).toBe(true);
    expect(day3Move.text()).toContain('🚌 부산 → 서울');
    expect(day3Move.text()).toContain('09:00 → 13:30');
    expect(day3Move.text()).toContain('우등고속');
    expect(day3Move.text()).toContain('4시간 30분');
    expect(day3Move.text()).toContain('36,000원');
    expect(day3Move.find('.ai-move-badge').exists()).toBe(false);
  });

  it('어림값과 비행기·자동차 이동편을 규칙대로 표시한다', () => {
    const draft = {
      ...multiCityDraft,
      dayRegions: [
        { sidoCode: 6, gugunCode: null, name: '부산' },
        { sidoCode: 39, gugunCode: null, name: '제주' },
        { sidoCode: 1, gugunCode: null, name: '서울' },
      ],
      moves: [
        {
          dayNo: 2,
          from: '부산',
          to: '제주',
          mode: 'AIR',
          carrier: null,
          vehicleNo: null,
          depName: null,
          arrName: null,
          depTime: null,
          arrTime: null,
          minutes: 70,
          fare: null,
          estimated: true,
          reference: false,
        },
        {
          dayNo: 3,
          from: '부산',
          to: '서울',
          mode: 'CAR',
          carrier: null,
          vehicleNo: null,
          depName: null,
          arrName: null,
          depTime: '09:00',
          arrTime: '13:15',
          minutes: 255,
          fare: 22000,
          estimated: false,
          reference: false,
        },
      ],
    };
    const wrapper = mountCard(draft);
    const moves = wrapper.findAll('.ai-move');

    expect(moves[0].text()).toContain('✈️ 부산 → 제주');
    expect(moves[0].text()).toContain('어림값');
    expect(moves[0].text()).toContain('약 1시간 10분');
    expect(moves[0].text()).not.toContain('참고 시간표');

    expect(moves[1].text()).toContain('🚗 부산 → 서울');
    expect(moves[1].text()).toContain('09:00 → 13:15');
    expect(moves[1].text()).toContain('자동차');
    expect(moves[1].text()).toContain('4시간 15분');
    expect(moves[1].text()).toContain('22,000원');
  });

  it('moves와 여러 도시 정보가 없는 초안은 기존 화면과 같다', () => {
    const singleCity = {
      draftId: 'd-single',
      title: '부산 1박 2일',
      startDate: '2026-05-01',
      endDate: '2026-05-02',
      days: [
        {
          dayNo: 1,
          date: '2026-05-01',
          weather: null,
          items: [{ seq: 1, attractionNo: 20, name: '해운대', time: '10:00', stayMin: 90, lat: 35.158, lng: 129.160 }],
        },
        {
          dayNo: 2,
          date: '2026-05-02',
          weather: null,
          items: [{ seq: 1, attractionNo: 21, name: '광안리', time: '10:00', stayMin: 90, lat: 35.153, lng: 129.118 }],
        },
      ],
    };
    const wrapper = mountCard(singleCity);

    expect(wrapper.find('.ai-move').exists()).toBe(false);
    expect(wrapper.find('.ai-day-city').exists()).toBe(false);
    expect(wrapper.findAll('.ai-map-chip').map((c) => c.text())).toEqual(['전체', '1일차', '2일차']);
  });

  it('지도 미리보기는 각 일차 안에서만 동선을 잇고 도시 사이는 잇지 않는다', () => {
    const wrapper = mountCard(multiCityDraft);

    expect(wrapper.findAll('.ai-map-chip').map((c) => c.text())).toEqual(['전체', '1일차 서울', '2일차 부산', '3일차 서울']);
    // 1일차(서울 2곳), 2일차(부산 2곳) 각 1회씩만 선을 긋고, 1일차↔2일차 도시 사이는 잇지 않는다
    expect(addRoute).toHaveBeenCalledTimes(2);
    expect(addRoute.mock.calls[0][0]).toEqual([[37.579, 126.977], [37.582, 126.985]]);
    expect(addRoute.mock.calls[1][0]).toEqual([[35.158, 129.160], [35.153, 129.118]]);
  });
});
