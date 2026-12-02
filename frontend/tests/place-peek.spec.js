import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createRouter, createMemoryHistory } from 'vue-router';

vi.mock('@/api/attractions', () => ({ attractionsApi: { get: vi.fn(), list: vi.fn(), photos: vi.fn(), nearby: vi.fn() } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(() => Promise.resolve([])) } }));
vi.mock('@/composables/useLeafletMap', () => ({
  textNode: () => document.createElement('div'),
  useLeafletMap: () => ({
    whenReady: () => {}, getMap: () => ({ flyTo: vi.fn(), closePopup: vi.fn() }),
    clear: () => {}, fitTo: () => {}, invalidate: () => {}, onMoveEnd: () => {}, addMarker: () => {}, addRoute: () => {},
  }),
}));

import { attractionsApi } from '@/api/attractions';
import PlacePeek from '@/components/plan/PlacePeek.vue';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';
import PlanEditorView from '@/views/plan/PlanEditorView.vue';

const summary = { no: 7, title: '경복궁', contentTypeId: 12, addr1: '서울 종로구', latitude: 37.5, longitude: 126.9 };
const detail = { ...summary, overview: '조선의 법궁이에요.', firstImage1: '' };
const stubs = {
  PhotoGallery: { template: '<div class="stub-photo" />' },
  WeatherWidget: { template: '<div class="stub-weather" />' },
  SunWidget: { template: '<div class="stub-sun" />' },
  NearbyTabs: { template: '<div class="stub-nearby" />' },
};

beforeEach(() => {
  setActivePinia(createPinia());
  vi.clearAllMocks();
  attractionsApi.get.mockResolvedValue(detail);
});

describe('PlacePeek', () => {
  it('제목을 바로 보여 주고 상세 API 를 불러 위젯을 그린다', async () => {
    const w = mount(PlacePeek, { props: { attraction: summary }, global: { stubs } });
    expect(w.text()).toContain('경복궁');
    await flushPromises();
    expect(attractionsApi.get).toHaveBeenCalledWith(7);
    expect(w.text()).toContain('조선의 법궁이에요.');
    expect(w.find('.stub-weather').exists()).toBe(true);
    expect(w.find('.stub-nearby').exists()).toBe(true);
    const link = w.find('a[target="_blank"]');
    expect(link.attributes('href')).toBe('/attractions/7');
    expect(link.attributes('rel')).toBe('noopener');
  });

  it('＋ 담기는 받은 장소 객체 그대로 add 로 내보낸다', async () => {
    const w = mount(PlacePeek, { props: { attraction: summary }, global: { stubs } });
    await flushPromises();
    await w.find('.pp-foot button').trigger('click');
    expect(w.emitted('add')[0][0]).toBe(summary);
  });

  it('× 와 Esc 는 close 를 내보낸다', async () => {
    const w = mount(PlacePeek, { props: { attraction: summary }, global: { stubs } });
    await w.find('.pp-close').trigger('click');
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    expect(w.emitted('close')).toHaveLength(2);
    w.unmount();
  });

  it('불러오기 실패하면 안내와 다시 시도를 보여 준다', async () => {
    attractionsApi.get.mockRejectedValueOnce(new Error('x'));
    const w = mount(PlacePeek, { props: { attraction: summary }, global: { stubs } });
    await flushPromises();
    expect(w.text()).toContain('정보를 불러오지 못했어요');
    await w.find('.pp-error button').trigger('click');
    await flushPromises();
    expect(attractionsApi.get).toHaveBeenCalledTimes(2);
    expect(w.text()).toContain('조선의 법궁이에요.');
  });

  it('긴 소개는 더 보기로 펼친다', async () => {
    attractionsApi.get.mockResolvedValue({ ...detail, overview: '가'.repeat(200) });
    const w = mount(PlacePeek, { props: { attraction: summary }, global: { stubs } });
    await flushPromises();
    expect(w.find('.pp-overview p').classes()).toContain('clamp');
    await w.find('.pp-overview button').trigger('click');
    expect(w.find('.pp-overview p').classes()).not.toContain('clamp');
  });
});

describe('PlanEditorView 장소 정보 패널', () => {
  async function mountEditor() {
    const stub = { template: '<div />' };
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/plans/new', name: 'plan-new', component: stub }, { path: '/', component: stub }] });
    router.push('/plans/new');
    await router.isReady();
    const w = mount(PlanEditorView, {
      global: {
        plugins: [router],
        stubs: {
          ...stubs, PlanDayColumn: true, TransitPicker: true, PlanGuide: true, SearchDock: { template: '<div><slot /></div>' },
          AttractionSearchPanel: { emits: ['focus', 'add'], template: '<div class="sp" />' },
        },
      },
    });
    await flushPromises();
    return w;
  }

  it('검색 결과를 누르면 패널이 열리고, 같은 장소를 다시 누르면 닫히고, 다른 장소면 바뀐다', async () => {
    const w = await mountEditor();
    const sp = w.findComponent(AttractionSearchPanel);
    expect(w.findComponent(PlacePeek).exists()).toBe(false);
    sp.vm.$emit('focus', summary);
    await flushPromises();
    expect(w.findComponent(PlacePeek).props('attraction')).toEqual(summary);
    sp.vm.$emit('focus', { ...summary, no: 8, title: '창덕궁' });
    await flushPromises();
    expect(w.findComponent(PlacePeek).props('attraction').no).toBe(8);
    sp.vm.$emit('focus', { ...summary, no: 8 });
    await flushPromises();
    expect(w.findComponent(PlacePeek).exists()).toBe(false);
    w.unmount();
  });

  it('패널의 close 로 닫힌다', async () => {
    const w = await mountEditor();
    w.findComponent(AttractionSearchPanel).vm.$emit('focus', summary);
    await flushPromises();
    w.findComponent(PlacePeek).vm.$emit('close');
    await flushPromises();
    expect(w.findComponent(PlacePeek).exists()).toBe(false);
    w.unmount();
  });
});
