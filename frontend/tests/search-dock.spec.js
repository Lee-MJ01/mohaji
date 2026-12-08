import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { attractionsApi } from '@/api/attractions';
import { placesApi } from '@/api/places';
import { regionsApi } from '@/api/regions';
import { useAuthStore } from '@/stores/auth';
import AttractionSearchPanel from '@/components/plan/AttractionSearchPanel.vue';
import SearchDock from '@/components/plan/SearchDock.vue';

vi.mock('@/api/attractions', () => ({ attractionsApi: { list: vi.fn() } }));
vi.mock('@/api/places', () => ({ placesApi: { status: vi.fn(), search: vi.fn() } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn() } }));

const bounds = { minLat: 35, maxLat: 35.4, minLng: 128.9, maxLng: 129.2 };
const viewport = { bounds, center: { lat: 35.2, lng: 129 }, revision: 0 };
let wrapper;
function make({ available = false, loggedIn = false } = {}) {
  placesApi.status.mockResolvedValue({ available });
  const pinia = createPinia();
  if (loggedIn) useAuthStore(pinia).user = { memberId: 1 };
  wrapper = mount(AttractionSearchPanel, {
    attachTo: document.body,
    props: { viewport, modelValue: false, 'onUpdate:modelValue': (value) => wrapper.setProps({ modelValue: value }) },
    global: { plugins: [pinia] },
  });
  return wrapper;
}
const input = () => wrapper.get('input[name="search-keyword"]');
const results = () => wrapper.get('.search-results');

beforeEach(() => {
  vi.resetAllMocks();
  attractionsApi.list.mockResolvedValue({ items: [], total: 0 });
  regionsApi.sidos.mockResolvedValue([{ sidoCode: 6, sidoName: '부산' }]);
});
afterEach(() => wrapper?.unmount());

describe('지도 위 검색 알약', () => {
  it('알약만 보이다가 입력란에 초점을 주면 현재 지도에서 검색하고 닫을 수 있다', async () => {
    make();
    expect(results().isVisible()).toBe(false);
    expect(attractionsApi.list).not.toHaveBeenCalled();
    await input().trigger('focus');
    await flushPromises();
    expect(results().isVisible()).toBe(true);
    expect(attractionsApi.list).toHaveBeenCalledWith({
      ...bounds, nearLat: 35.2, nearLng: 129, size: 20, page: 1,
      sidoCode: undefined, keyword: undefined, contentTypeId: undefined,
    });
    await wrapper.get('[aria-label="검색 결과 닫기"]').trigger('click');
    expect(results().isVisible()).toBe(false);
    expect(input().isVisible()).toBe(true);
  });

  it('지도 이동으로 닫힌 결과는 다시 찾기를 눌러야 새 범위를 조회한다', async () => {
    make();
    await input().trigger('focus');
    await flushPromises();
    await wrapper.setProps({ modelValue: false, moving: true });
    const nextBounds = { ...bounds, minLat: 35.1 };
    await wrapper.setProps({ viewport: { ...viewport, bounds: nextBounds, revision: 1 }, moving: false });
    expect(results().isVisible()).toBe(false);
    expect(attractionsApi.list).toHaveBeenCalledTimes(1);
    await wrapper.get('.search-again').trigger('click');
    expect(attractionsApi.list).toHaveBeenLastCalledWith(expect.objectContaining(nextBounds));
    expect(wrapper.find('.search-again').exists()).toBe(false);
  });

  it('지역을 직접 고르고 유형만 검색할 수 있으며 키보드로 결과를 닫을 수 있다', async () => {
    make();
    await flushPromises();
    await wrapper.get('.search-filter-button').trigger('click');
    await wrapper.get('select[name="search-region"]').setValue('6');
    await wrapper.get('select[name="search-type"]').setValue('39');
    expect(wrapper.find('.filter-dot').exists()).toBe(true);
    expect(attractionsApi.list).toHaveBeenLastCalledWith(expect.objectContaining({ sidoCode: '6', contentTypeId: '39', keyword: undefined }));
    expect(attractionsApi.list.mock.lastCall[0]).not.toHaveProperty('minLat');
    await input().trigger('keydown', { key: 'Escape' });
    expect(results().isVisible()).toBe(false);
    expect(wrapper.get('.search-filter-button').attributes('aria-expanded')).toBe('false');
  });

  it('장소 정보가 열리면 검색을 가리고 정보가 닫히면 기존 검색으로 돌아간다', async () => {
    wrapper = mount(SearchDock, {
      attachTo: document.body, slots: { default: '<div class="search-pill">검색</div>', peek: '<aside>장소 정보</aside>' },
    });
    expect(wrapper.get('.search-pill').isVisible()).toBe(true);
    await wrapper.setProps({ peeking: true });
    expect(wrapper.get('.search-pill').isVisible()).toBe(false);
    expect(wrapper.get('aside').isVisible()).toBe(true);
    await wrapper.setProps({ peeking: false });
    expect(wrapper.get('.search-pill').isVisible()).toBe(true);
  });
});

describe('관광지와 함께 보는 카카오 검색', () => {
  it.each([
    { available: false, loggedIn: false },
    { available: false, loggedIn: true },
    { available: true, loggedIn: false },
  ])('연결 $available · 로그인 $loggedIn에 맞게 안내를 표시한다', async ({ available, loggedIn }) => {
    make({ available, loggedIn });
    await input().setValue('카페');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(placesApi.status).toHaveBeenCalledTimes(1);
    expect(placesApi.search).not.toHaveBeenCalled();
    expect(wrapper.find('.kakao-find').exists()).toBe(available);
    expect(results().text().includes('로그인하면 숙소·식당도 같이 찾아 드려요')).toBe(available);
  });

  it('연결된 로그인 사용자는 관광지 응답 전에 같은 지도 범위로 카카오도 찾고 담을 수 있다', async () => {
    const place = { kakaoId: '1', kind: 'PLACE', name: '테스트 카페', sidoCode: 6 };
    placesApi.search.mockResolvedValue({ live: true, places: [place] });
    let finishTourism;
    attractionsApi.list.mockReturnValue(new Promise((resolve) => { finishTourism = resolve; }));
    make({ available: true, loggedIn: true });
    await input().setValue('카페');
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(placesApi.search).toHaveBeenCalledWith({ q: '카페', lat: 35.2, lng: 129, rect: '128.9,35,129.2,35.4' });
    expect(wrapper.get('.kakao-find').text()).toContain('숙소·식당 등 (카카오) 1');
    await wrapper.get('[aria-label="테스트 카페 담기"]').trigger('click');
    expect(wrapper.emitted('add-place')).toEqual([[place, 'PLACE']]);
    finishTourism({ items: [], total: 0 });
    await flushPromises();
    expect(results().text()).toContain('관광지 0');
  });
});
