import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter, RouterView } from 'vue-router';
import { Evented, latLng, latLngBounds } from 'leaflet';
import Sortable from 'sortablejs';
import PlanEditorView from '@/views/plan/PlanEditorView.vue';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';
import MascotDog from '@/components/common/MascotDog.vue';
import { attractionsApi } from '@/api/attractions';
import { plansApi } from '@/api/plans';
import { useAuthStore } from '@/stores/auth';

const leaflet = vi.hoisted(() => ({ engine: null }));
vi.mock('@/composables/useLeafletMap', () => ({
  textNode: vi.fn(),
  useLeafletMap: () => ({
    whenReady: (fn) => fn(),
    getMap: () => leaflet.engine,
    invalidate: vi.fn(),
    clear: vi.fn(),
    fitTo: vi.fn(),
    addMarker: vi.fn(),
  }),
}));
vi.mock('@/api/attractions', () => ({ attractionsApi: { list: vi.fn().mockResolvedValue({ items: [], total: 0 }) } }));
vi.mock('@/api/places', () => ({ placesApi: { status: vi.fn().mockResolvedValue({ available: false }) } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn().mockResolvedValue([]) } }));

const roomSnapshot = {
  startDate: '2026-12-23',
  plan: { title: '함께 만드는 계획안', budget: 0, defaultMode: 'TRANSIT', dayStart: '09:00' },
  days: [[]], dayStarts: [null], transits: {},
};

let wrapper;
beforeEach(() => {
  localStorage.clear();
  vi.clearAllMocks();
  const map = new Evented();
  let point = latLng(36.35, 127.8);
  Object.assign(map, {
    addLayer: vi.fn(),
    getCenter: () => point,
    getBounds: () => latLngBounds([point.lat - .2, point.lng - .1], [point.lat + .2, point.lng + .1]),
    setView: vi.fn((center) => {
      point = latLng(center);
      map.fire('zoomstart').fire('moveend');
    }),
  });
  leaflet.engine = map;
});
afterEach(() => wrapper?.unmount());

async function open(path) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/plans/new', component: PlanEditorView },
      { path: '/plans/:id/edit', component: PlanEditorView },
      { path: '/room-editor', component: PlanEditorView, props: { roomSnapshot } },
    ],
  });
  await router.push(path);
  wrapper = mount(RouterView, { attachTo: document.body, global: { plugins: [createPinia(), router] } });
  await flushPromises();
  return wrapper.getComponent(PlanEditorView);
}

describe('계획 편집기 머리와 지도', () => {
  async function openPlanWithOneBlock() {
    const editor = await open('/plans/new?sido=6');
    editor.getComponent(AttractionSearchPanel).vm.$emit('add', {
      no: 1, title: '해운대수목원', areaCode: 6, siGunGuCode: 1, contentTypeId: 12,
      sidoName: '부산', gugunName: '해운대구', latitude: 35.2, longitude: 129.1,
    });
    await flushPromises();
    return editor;
  }

  it('블록 드래그 중 비어 있는 Day도 강조하고 드롭하면 장소가 이동한다', async () => {
    const editor = await openPlanWithOneBlock();
    const [from, to] = editor.findAll('.blocks').map((list) => list.element);
    const item = from.querySelector('.region-block');
    const { onStart, onEnd } = Sortable.get(from).options;
    onStart({ from, item });
    await flushPromises();
    expect(to.classList.contains('drop-ready')).toBe(true);
    to.append(item);
    onEnd({ from, to, item, oldDraggableIndex: 0, newDraggableIndex: 0 });
    await flushPromises();
    expect(to.querySelector('.region-block').textContent).toContain('해운대수목원');
    expect(from.querySelector('.region-block')).toBeNull();
    expect(to.classList.contains('drop-ready')).toBe(false);
  });

  it('블록 메뉴에서 고른 빈 Day로 장소를 옮긴다', async () => {
    const editor = await openPlanWithOneBlock();
    await editor.get('select[aria-label="다른 날로 이동"]').setValue('1');
    expect(editor.get('[data-day-block="1"] .region-block').text()).toContain('해운대수목원');
    expect(editor.find('[data-day-block="0"] .region-block').exists()).toBe(false);
  });

  it('편집기 장소명 검색과 다음 페이지에 계획 지역 정렬 조건을 전달한다', async () => {
    const editor = await open('/plans/new?sido=6');
    const panel = editor.getComponent(AttractionSearchPanel);
    await panel.get('[name="search-keyword"]').setValue('해운대');
    await panel.get('form').trigger('submit');
    expect(attractionsApi.list).toHaveBeenLastCalledWith(expect.objectContaining({
      keyword: '해운대', sort: 'relevance', preferredSidoCode: 6,
    }));
  });
  it('새 계획은 설정을 접고 공개와 날짜를 표시하며 설정 선택을 기억한다', async () => {
    const editor = await open('/plans/new');
    const toggle = editor.get('.plan-settings-toggle');
    expect(toggle.attributes('aria-expanded')).toBe('false');
    expect(editor.get('[name="plan-public"]').isVisible()).toBe(true);
    expect(editor.get('.plan-duration').text()).toBe('1박 2일');
    await toggle.trigger('click');
    await editor.get('[name="plan-budget"]').setValue(200000);
    expect(toggle.text()).toContain('₩200,000');
    expect(localStorage.getItem('enjoytrip.planSettingsOpen')).toBe('true');
  });

  it('부산으로 시작하고 실제 지도 이동 뒤 새 범위를 전달하고 결과를 접는다', async () => {
    const editor = await open('/plans/new?sido=6');
    const panel = editor.getComponent(AttractionSearchPanel);
    expect(leaflet.engine.getCenter()).toMatchObject({ lat: 35.1796, lng: 129.0756 });
    await panel.get('[name="search-keyword"]').trigger('focus');
    expect(attractionsApi.list).toHaveBeenCalledWith(expect.objectContaining({ nearLat: 35.1796, sidoCode: undefined }));
    leaflet.engine.fire('dragstart');
    leaflet.engine.setView([35.3, 129.1]);
    await flushPromises();
    expect(panel.get('.search-results').isVisible()).toBe(false);
    await vi.waitFor(() => expect(panel.get('.search-again').isVisible()).toBe(true));
    await panel.get('.search-again').trigger('click');
    expect(attractionsApi.list).toHaveBeenLastCalledWith(expect.objectContaining({ nearLat: 35.3, nearLng: 129.1 }));
  });

  it('제목 줄 뭉치는 저장 중 생각하고 저장되면 잠깐 뛴 뒤 다시 걷는다', async () => {
    const editor = await open('/plans/new?sido=6');
    const pose = () => editor.getComponent('.title-dog .mascot-dog').props('pose');
    useAuthStore().user = { userId: 'tester' };
    await editor.get('[name="plan-title"]').setValue('부산 여행');
    expect(pose()).toBe('walk');
    let done;
    vi.spyOn(plansApi, 'create').mockReturnValue(new Promise((resolve) => { done = resolve; }));
    vi.useFakeTimers();
    try {
      const saveBtn = editor.findAll('.planner-foot button').find((b) => b.text().includes('저장'));
      await saveBtn.trigger('click');
      expect(pose()).toBe('think');
      done({ planId: 1 });
      await vi.advanceTimersByTimeAsync(50);
      expect(pose()).toBe('jump');
      await vi.advanceTimersByTimeAsync(2100);
      expect(pose()).toBe('walk');
    } finally {
      vi.useRealTimers();
    }
  });

  it('여행방도 실제 편집기를 쓰며 날짜 대신 하루를 추가하고 삭제하는 op를 보낸다', async () => {
    const editor = await open('/room-editor');
    const head = editor.get('.planner-head');
    expect(head.get('[name="plan-title"]').element.value).toBe('함께 만드는 계획안');
    expect(head.find('[name="plan-public"]').exists()).toBe(false);
    expect(head.find('[name="plan-start-date"]').exists()).toBe(false);
    expect(head.findComponent(MascotDog).exists()).toBe(false);
    await head.findAll('.dates button')[0].trigger('click');
    expect(editor.findAll('.day-tab-list button')).toHaveLength(2);
    await head.findAll('.dates button')[1].trigger('click');
    expect(editor.findAll('.day-tab-list button')).toHaveLength(1);
    expect(editor.emitted('op')).toEqual([[{ type: 'ADD_DAY' }], [{ type: 'REMOVE_DAY', dayNo: 1 }]]);
  });
});
