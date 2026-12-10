import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';

vi.mock('@/api/attractions', () => ({
  attractionsApi: { list: vi.fn(), mapPoints: vi.fn(() => Promise.resolve({ items: [], truncated: false, tooWide: false })), reviewSummary: vi.fn(() => Promise.resolve({})) },
}));
vi.mock('@/api/regions', () => ({
  regionsApi: { sidos: vi.fn(), guguns: vi.fn() },
}));
vi.mock('@/api/ai', () => ({
  aiApi: { recommend: vi.fn() },
}));
vi.mock('@/composables/useLeafletMap', () => ({
  useLeafletMap: () => ({
    whenReady: (cb) => cb(),
    getMap: () => ({
      getSize: () => ({ x: 400, y: 400 }),
      getBounds: () => ({ getSouth: () => 35.0, getNorth: () => 35.3, getWest: () => 128.9, getEast: () => 129.3 }),
    }),
    clear: vi.fn(),
    addMarker: vi.fn(() => ({ setIcon: vi.fn(), setZIndexOffset: vi.fn() })),
    fitTo: vi.fn(),
    onMoveEnd: vi.fn(),
    setPoints: vi.fn(),
    clearPoints: vi.fn(),
  }),
  textNode: () => document.createElement('div'),
}));
vi.mock('@/composables/usePopIn', () => ({ usePopIn: () => {} }));

import { attractionsApi } from '@/api/attractions';
import { regionsApi } from '@/api/regions';
import { aiApi } from '@/api/ai';
import AttractionListView from '@/views/attraction/AttractionListView.vue';

async function openList() {
  const pinia = createPinia();
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { name: 'attractions', path: '/attractions', component: AttractionListView },
      { name: 'attraction-detail', path: '/attractions/:no', component: { template: '<div />' } },
    ],
  });
  await router.push('/attractions');
  await router.isReady();
  const wrapper = mount(AttractionListView, { global: { plugins: [pinia, router] } });
  await flushPromises();
  return wrapper;
}

describe('AttractionListView AI 추천 연동', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    regionsApi.sidos.mockResolvedValue([{ sidoCode: 6, sidoName: '부산광역시' }]);
    regionsApi.guguns.mockResolvedValue([]);
    attractionsApi.list.mockResolvedValue({
      total: 52340,
      page: 1,
      totalPages: 4362,
      items: [{ no: 1, title: '기본 관광지', contentTypeId: 12, sidoName: '부산', gugunName: '해운대구', latitude: 35.16, longitude: 129.16 }],
    });
  });

  it('초기 목록 결과 수 옆 안내 문구와 AI 추천 모드 전환·복귀가 동작한다', async () => {
    aiApi.recommend.mockResolvedValue({
      message: '바다 전망이 멋진 카페들을 골랐어요 ✨',
      ai: true,
      items: [
        {
          attractionNo: 501,
          name: '송정 바다 카페',
          contentType: '음식점',
          reason: '창밖으로 송정 해변이 시원하게 보여요.',
          image: 'https://example.com/cafe.jpg',
          lat: 35.18,
          lng: 129.2,
          addr: '부산 해운대구',
          contentTypeId: 39,
          areaCode: 6,
          siGunGuCode: 16,
          sidoName: '부산광역시',
          gugunName: '해운대구',
        },
      ],
    });

    const wrapper = await openList();
    expect(wrapper.text()).toContain('52,340');
    expect(wrapper.text()).toContain('너무 많나요? 위에서 하고 싶은 걸 말해 보세요');

    const chip = wrapper.findAll('.ai-chip').find((b) => b.text() === '바다 보이는 카페');
    await chip.trigger('click');
    await flushPromises();

    expect(aiApi.recommend).toHaveBeenCalledTimes(1);
    expect(aiApi.recommend.mock.calls[0][0]).toMatchObject({
      query: '바다 보이는 카페',
      page: 'attractions',
      bounds: { minLat: 35.0, maxLat: 35.3, minLng: 128.9, maxLng: 129.3 },
    });
    expect(wrapper.text()).toContain('✨ "바다 보이는 카페"에 맞는 1곳이에요');
    expect(wrapper.text()).toContain('바다 전망이 멋진 카페들을 골랐어요 ✨');
    expect(wrapper.text()).toContain('송정 바다 카페');
    expect(wrapper.text()).toContain('창밖으로 송정 해변이 시원하게 보여요.');
    expect(wrapper.text()).not.toContain('기본 관광지');

    await wrapper.get('.ai-mode-banner button').trigger('click');
    expect(wrapper.find('.ai-mode-banner').exists()).toBe(false);
    expect(wrapper.text()).toContain('기본 관광지');
  });
});
