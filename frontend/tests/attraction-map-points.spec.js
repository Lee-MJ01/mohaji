import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';

const mapMock = vi.hoisted(() => ({
  moveEnd: null,
  setPoints: vi.fn(),
  clearPoints: vi.fn(),
}));

vi.mock('@/api/attractions', () => ({
  attractionsApi: { list: vi.fn(), mapPoints: vi.fn(), reviewSummary: vi.fn(() => Promise.resolve({})) },
}));
vi.mock('@/api/regions', () => ({
  regionsApi: { sidos: vi.fn(() => Promise.resolve([])), guguns: vi.fn(() => Promise.resolve([])) },
}));
vi.mock('@/api/ai', () => ({ aiApi: { recommend: vi.fn() } }));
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
    onMoveEnd: (cb) => { mapMock.moveEnd = cb; },
    setPoints: mapMock.setPoints,
    clearPoints: mapMock.clearPoints,
  }),
  textNode: () => document.createElement('div'),
}));
vi.mock('@/composables/usePopIn', () => ({ usePopIn: () => {} }));

import { attractionsApi } from '@/api/attractions';
import AttractionListView from '@/views/attraction/AttractionListView.vue';

async function openList() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { name: 'attractions', path: '/attractions', component: AttractionListView },
      { name: 'attraction-detail', path: '/attractions/:no', component: { template: '<div />' } },
    ],
  });
  await router.push('/attractions?contentTypeId=39&keyword=%EC%B9%B4%ED%8E%98');
  await router.isReady();
  const wrapper = mount(AttractionListView, { global: { plugins: [createPinia(), router] } });
  await flushPromises();
  return wrapper;
}

describe('관광지 지도 범위 점', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.useFakeTimers();
    attractionsApi.list.mockResolvedValue({ total: 1, page: 1, totalPages: 1, items: [
      { no: 1, title: '목록 카페', contentTypeId: 39, latitude: 35.1, longitude: 129.1 },
    ] });
  });

  it('지도가 멈추면 350ms 뒤 보이는 범위·유형·검색어로 점을 불러와 찍는다', async () => {
    attractionsApi.mapPoints.mockResolvedValue({
      items: [{ no: 1, title: '목록 카페', lat: 35.1, lng: 129.1, contentTypeId: 39 }, { no: 2, title: '다른 카페', lat: 35.2, lng: 129.2, contentTypeId: 39 }],
      truncated: false, tooWide: false,
    });
    const wrapper = await openList();
    await vi.advanceTimersByTimeAsync(400);
    await flushPromises();

    expect(attractionsApi.mapPoints).toHaveBeenCalledTimes(1);
    expect(attractionsApi.mapPoints.mock.calls[0][0]).toMatchObject({
      minLat: 35.0, maxLat: 35.3, minLng: 128.9, maxLng: 129.3, contentTypeId: '39', keyword: '카페',
    });
    expect(mapMock.setPoints).toHaveBeenCalledTimes(1);
    const [points, opts] = mapMock.setPoints.mock.calls[0];
    expect(points).toHaveLength(2);
    // 목록 카드에 있는 장소(1번)는 큰 핀이 있으니 점으로 또 찍지 않는다
    expect(opts.skip(points[0])).toBe(true);
    expect(opts.skip(points[1])).toBe(false);
    expect(opts.colorOf(points[1])).toBe('#e63946');
    expect(wrapper.text()).toContain('전체 검색 결과 1곳');
    expect(wrapper.get('.map-notice').text()).toBe('현재 지도 범위 2곳');
    wrapper.unmount();
    vi.useRealTimers();
  });

  it('너무 넓으면 안내만, 500곳을 넘으면 인기 500곳 안내를 보여 준다', async () => {
    attractionsApi.mapPoints.mockResolvedValue({ items: [], truncated: false, tooWide: true });
    const wrapper = await openList();
    await vi.advanceTimersByTimeAsync(400);
    await flushPromises();
    expect(wrapper.get('.map-notice').text()).toBe('지도를 조금 더 확대하면 장소가 보여요');
    expect(mapMock.setPoints).not.toHaveBeenCalled();

    attractionsApi.mapPoints.mockResolvedValue({ items: [{ no: 9, title: 'x', lat: 35, lng: 129, contentTypeId: 12 }], truncated: true, tooWide: false, total: 612 });
    mapMock.moveEnd();
    await vi.advanceTimersByTimeAsync(400);
    await flushPromises();
    expect(wrapper.get('.map-notice').text()).toContain('현재 지도 범위 612곳');
    expect(wrapper.get('.map-notice').text()).toContain('지도 점은 인기 500곳까지 표시');
    wrapper.unmount();
    vi.useRealTimers();
  });
});
