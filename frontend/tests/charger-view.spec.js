import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';

const marker = vi.hoisted(() => ({ getLatLng: () => [37, 127], openPopup: () => {} }));
vi.mock('@/composables/useLeafletMap', () => ({
  textNode: () => null,
  useLeafletMap: () => ({
    clear: () => {}, addMarker: () => marker, fitTo: () => {}, setView: () => {}, invalidate: () => {},
    whenReady: (fn) => fn(), getMap: () => ({ flyTo: () => {} }),
  }),
}));
vi.mock('@/api/feeds', () => ({ feedsApi: { chargers: vi.fn() } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: () => Promise.resolve([{ sidoCode: 1, sidoName: '서울' }, { sidoCode: 6, sidoName: '부산' }]) } }));

import { feedsApi } from '@/api/feeds';
import ChargerView from '@/views/charger/ChargerView.vue';

const station = (name) => ({ statId: name, statNm: name, addr: '주소', lat: 37, lng: 127, total: 1, available: 1, charging: 0, state: 'ok', distanceKm: 1 });
let w;

async function open() {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: ChargerView }] });
  router.push('/');
  await router.isReady();
  w = mount(ChargerView, { global: { plugins: [createPinia(), router], stubs: { MascotStroll: true } } });
  await flushPromises();
}

describe('ChargerView', () => {
  beforeEach(() => { vi.useFakeTimers(); feedsApi.chargers.mockReset(); });
  afterEach(() => { w?.unmount(); vi.useRealTimers(); });

  it('예시 정보가 나오면 실제 정보로 스스로 바꾼다', async () => {
    feedsApi.chargers.mockResolvedValueOnce({ mock: true, stations: [station('가짜역')], notice: '받아 오는 중' })
      .mockResolvedValueOnce({ mock: false, stations: [station('진짜역')], notice: null });
    await open();
    expect(w.text()).toContain('가짜역');
    await vi.advanceTimersByTimeAsync(5000);
    await flushPromises();
    expect(w.text()).toContain('진짜역');
    expect(w.text()).not.toContain('가짜역');
    await vi.advanceTimersByTimeAsync(20000);
    expect(feedsApi.chargers).toHaveBeenCalledTimes(2);
  });

  it('늦게 온 이전 지역 응답이 새 지역 목록을 덮지 않는다', async () => {
    let slow;
    feedsApi.chargers.mockReturnValueOnce(new Promise((r) => { slow = r; }))
      .mockResolvedValueOnce({ mock: false, stations: [station('부산역')], notice: null });
    await open();
    await w.find('select').setValue('6');
    if (feedsApi.chargers.mock.calls.length < 2) await w.find('form').trigger('submit');
    await flushPromises();
    slow({ mock: false, stations: [station('서울역')], notice: null });
    await flushPromises();
    expect(w.text()).toContain('부산역');
    expect(w.text()).not.toContain('서울역');
  });

  it('지도가 화면 밖이면 목록을 눌렀을 때 지도로 올려 보낸다 (키보드 포함)', async () => {
    feedsApi.chargers.mockResolvedValue({ mock: false, stations: [station('역')], notice: null });
    await open();
    const map = w.find('.map').element;
    map.scrollIntoView = vi.fn();
    map.getBoundingClientRect = () => ({ top: -400, bottom: -100 });
    await w.find('.panel[role=button]').trigger('keydown', { key: 'Enter' });
    expect(map.scrollIntoView).toHaveBeenCalledTimes(1);
  });
});
