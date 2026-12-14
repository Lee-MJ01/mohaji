import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';

vi.mock('@/api/attractions', () => ({
  attractionsApi: { list: vi.fn(), get: vi.fn(), reviews: vi.fn(), reviewSummary: vi.fn() },
}));
vi.mock('@/api/community', () => ({
  boardsApi: { create: vi.fn(), update: vi.fn(), get: vi.fn() },
}));
vi.mock('@/api/views', () => ({ NO_VIEW: {} }));

import { attractionsApi } from '@/api/attractions';
import { boardsApi } from '@/api/community';
import { clearReviewSummaryCache, loadReviewSummary, reviewLabel } from '@/utils/reviewSummary';
import { buildPlacePopup, fillReviewLine } from '@/utils/placePopup';
import StarRating from '@/components/common/StarRating.vue';
import PlaceTagField from '@/components/board/PlaceTagField.vue';
import PlaceReviews from '@/components/attraction/PlaceReviews.vue';
import AttractionDetailView from '@/views/attraction/AttractionDetailView.vue';
import BoardFormView from '@/views/board/BoardFormView.vue';
import PlacePeek from '@/components/plan/PlacePeek.vue';
import { useAuthStore } from '@/stores/auth';

beforeEach(() => {
  setActivePinia(createPinia());
  vi.clearAllMocks();
  clearReviewSummaryCache();
});

it.each([0, 1])('상세 제목 아래에서 후기 %s건으로 바로 이동한다', async (count) => {
  attractionsApi.get.mockResolvedValue({ no: 10, title: '해운대해수욕장' });
  attractionsApi.reviews.mockResolvedValue({ count, ratedCount: count, avgRating: count ? 4 : null, items: [] });
  const pinia = createPinia();
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/attractions/:no', name: 'attraction-detail', component: AttractionDetailView },
  ] });
  await router.push('/attractions/10');
  const w = mount(AttractionDetailView, { global: { plugins: [router, pinia], stubs: { PhotoGallery: true, NearbyTabs: true } } });
  await flushPromises();
  const button = w.find('[aria-controls=reviews]');
  expect(button.exists()).toBe(Boolean(count));
  if (count) {
    const section = w.get('#reviews').element;
    section.scrollIntoView = vi.fn();
    expect(button.text()).toBe('★ 4.0 · 후기 1개');
    await button.trigger('click');
    expect(section.scrollIntoView).toHaveBeenCalledOnce();
  }
  expect(attractionsApi.reviews).toHaveBeenCalledTimes(1);
  w.unmount();
});

describe('후기 요약 도우미', () => {
  it('없는 번호만 한 번에 부르고, 잠깐은 캐시를 쓰며, 문구를 만든다', async () => {
    attractionsApi.reviewSummary.mockResolvedValue({ 1: { count: 5, avg: 4.3 }, 2: { count: 1, avg: null } });

    const first = await loadReviewSummary([1, 2, 3, 1]);
    expect(attractionsApi.reviewSummary).toHaveBeenCalledWith([1, 2, 3]);
    expect(Object.keys(first)).toEqual(['1', '2']);

    await loadReviewSummary([1, 3]);
    expect(attractionsApi.reviewSummary).toHaveBeenCalledTimes(1);

    expect(reviewLabel({ count: 5, avg: 4.3 })).toBe('★4.3 · 후기 5개');
    expect(reviewLabel({ count: 1, avg: null })).toBe('후기 1개');
    expect(reviewLabel({ count: 0, avg: null })).toBe('');
  });

  it('조회가 실패해도 화면을 막지 않고 빈 결과를 준다', async () => {
    attractionsApi.reviewSummary.mockRejectedValue(new Error('x'));
    expect(await loadReviewSummary([9])).toEqual({});
  });

  it('팝업은 후기 한 줄을 비워 뒀다가 요약이 있을 때만 채운다', () => {
    const node = buildPlacePopup({ no: 1, title: '<b>감천</b>', image: 'https://x/y.jpg', contentTypeId: 12 }, { text: '자세히', href: '/attractions/1' });
    expect(node.querySelector('b').textContent).toBe('<b>감천</b>'); // 텍스트로만 들어간다
    expect(node.querySelector('img').getAttribute('width')).toBe('180');
    expect(node.querySelector('.pp-review').hidden).toBe(true);
    fillReviewLine(node, { count: 3, avg: 4.5 });
    expect(node.querySelector('.pp-review').textContent).toBe('★4.5 · 후기 3개');
    expect(node.querySelector('.pp-review').hidden).toBe(false);
    fillReviewLine(node, null);
    expect(node.querySelector('.pp-review').hidden).toBe(true);
  });
});

describe('StarRating', () => {
  it('눌러 고르고 같은 별을 다시 누르면 풀린다', async () => {
    const w = mount(StarRating, { props: { modelValue: null } });
    await w.findAll('button')[3].trigger('click');
    expect(w.emitted('update:modelValue')[0]).toEqual([4]);
    await w.setProps({ modelValue: 4 });
    await w.findAll('button')[3].trigger('click');
    expect(w.emitted('update:modelValue')[1]).toEqual([null]);
    expect(w.findAll('button')[3].attributes('aria-checked')).toBe('true');
  });

  it('보기 전용은 버튼 없이 점수를 읽어 준다', () => {
    const w = mount(StarRating, { props: { modelValue: 3, readonly: true } });
    expect(w.findAll('button')).toHaveLength(0);
    expect(w.get('[role="img"]').attributes('aria-label')).toBe('별점 3점');
  });
});

describe('PlaceTagField', () => {
  it('검색해 칩으로 붙이고, 붙이면 별점이 나오고, 5곳이면 입력이 잠긴다', async () => {
    vi.useFakeTimers();
    attractionsApi.list.mockResolvedValue({ items: [{ no: 10, title: '해운대해수욕장', sidoName: '부산' }] });
    const w = mount(PlaceTagField, { props: { places: [], rating: null, 'onUpdate:places': (v) => w.setProps({ places: v }), 'onUpdate:rating': (v) => w.setProps({ rating: v }) } });
    expect(w.find('.pt-rating').exists()).toBe(false);

    await w.get('input').setValue('해운대');
    await vi.advanceTimersByTimeAsync(350);
    await flushPromises();
    expect(attractionsApi.list).toHaveBeenCalledWith({ keyword: '해운대', size: 6, sort: 'popular' });

    await w.get('[role="option"] button').trigger('click');
    expect(w.get('.pt-chip').text()).toContain('해운대해수욕장');
    expect(w.find('.pt-rating').exists()).toBe(true);

    await w.findAll('.pt-rating button')[4].trigger('click');
    expect(w.emitted('update:rating').at(-1)).toEqual([5]);

    // 칩을 빼면 별점도 같이 지워진다
    await w.get('.pt-chip button').trigger('click');
    expect(w.emitted('update:places').at(-1)).toEqual([[]]);
    expect(w.emitted('update:rating').at(-1)).toEqual([null]);
    vi.useRealTimers();
  });

  it('최대 5곳이 차면 입력을 막는다', () => {
    const five = [1, 2, 3, 4, 5].map((no) => ({ no, title: `장소${no}` }));
    const w = mount(PlaceTagField, { props: { places: five, rating: null } });
    expect(w.get('input').attributes('disabled')).toBeDefined();
    expect(w.get('input').attributes('placeholder')).toContain('5곳까지');
  });
});

describe('BoardFormView 장소 태그', () => {
  async function openForm(url) {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/boards/new', name: 'board-new', component: BoardFormView },
        { path: '/boards/:id', name: 'board-detail', component: { template: '<div />' } },
        { path: '/boards', name: 'board', component: { template: '<div />' } },
      ],
    });
    await router.push(url);
    await router.isReady();
    const w = mount(BoardFormView, { global: { plugins: [router] } });
    await flushPromises();
    return w;
  }

  it('?place= 로 열면 그 장소가 미리 붙고, 등록할 때 장소 번호와 별점을 같이 보낸다', async () => {
    attractionsApi.get.mockResolvedValue({ no: 58727, title: '부산 감천문화마을' });
    boardsApi.create.mockResolvedValue({ id: 77 });
    const w = await openForm('/boards/new?place=58727');
    expect(w.get('.pt-chip').text()).toContain('부산 감천문화마을');

    await w.get('#f-title').setValue('감천 후기');
    await w.get('#f-content').setValue('골목이 예뻤어요');
    await w.findAll('.pt-rating button')[3].trigger('click'); // 4점
    await w.get('form').trigger('submit');
    await flushPromises();

    expect(boardsApi.create).toHaveBeenCalledWith({ title: '감천 후기', content: '골목이 예뻤어요', attractionNos: [58727], rating: 4 });
  });

  it('장소를 안 붙이면 빈 태그와 별점 없음으로 보낸다', async () => {
    boardsApi.create.mockResolvedValue({ id: 78 });
    const w = await openForm('/boards/new');
    await w.get('#f-title').setValue('잡담');
    await w.get('#f-content').setValue('오늘 날씨 좋네요');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(boardsApi.create).toHaveBeenCalledWith({ title: '잡담', content: '오늘 날씨 좋네요', attractionNos: [], rating: null });
  });
});

describe('PlaceReviews (관광지 상세)', () => {
  const stubs = { RouterLink: { props: ['to'], template: '<a class="rl" :href="typeof to === \'string\' ? to : to.path + \'?\' + new URLSearchParams(to.query)"><slot /></a>' } };

  it('평균·분포·글 카드·더 보기 링크를 그린다', async () => {
    attractionsApi.reviews.mockResolvedValue({
      count: 7, ratedCount: 6, avgRating: 4.3, distribution: { 1: 0, 2: 0, 3: 1, 4: 3, 5: 2 }, page: 1, size: 5, totalPages: 2,
      items: [{ boardId: 3, title: '또 가고 싶어요', excerpt: '골목이 예뻤어요', rating: 5, writerName: '바다좋아', createdAt: '2026-12-01T10:00:00', commentCount: 2, hit: 5 }],
    });
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/', component: { template: '<div />' } }, { path: '/boards', component: { template: '<div />' } }, { path: '/boards/:id', component: { template: '<div />' } }],
    });
    await router.push('/');
    const w = mount(PlaceReviews, { props: { attraction: { no: 58727 } }, global: { plugins: [router] } });
    await flushPromises();

    expect(attractionsApi.reviews).toHaveBeenCalledWith(58727, { page: 1, size: 5 });
    expect(w.text()).toContain('★ 4.3');
    expect(w.text()).toContain('후기 7개');
    expect(w.findAll('.pr-bars li')).toHaveLength(5);
    expect(w.text()).toContain('또 가고 싶어요');
    expect(w.text()).toContain('골목이 예뻤어요');
    const more = w.findAll('a').find((a) => a.text().includes('후기 더 보기'));
    expect(more.attributes('href')).toBe('/boards?attractionNo=58727');
  });

  it('후기가 없으면 안내 문구, 로그인 전 후기 쓰기는 로그인으로 보낸다', async () => {
    attractionsApi.reviews.mockResolvedValue({ count: 0, ratedCount: 0, avgRating: null, distribution: {}, items: [], page: 1, size: 5, totalPages: 0 });
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/', component: { template: '<div />' } }, { path: '/login', name: 'login', component: { template: '<div />' } }],
    });
    await router.push('/');
    const w = mount(PlaceReviews, { props: { attraction: { no: 1 } }, global: { plugins: [router] } });
    await flushPromises();
    expect(w.text()).toContain('아직 후기가 없어요');
    expect(useAuthStore().isLoggedIn).toBe(false);
  });
});

describe('PlacePeek 후기 한 줄', () => {
  const stubs = {
    PhotoGallery: { template: '<div />' }, WeatherWidget: { template: '<div />' },
    SunWidget: { template: '<div />' }, NearbyTabs: { template: '<div />' },
  };

  it('후기가 있으면 ★평균 · 후기 N개를 보여 주고, 누르면 새 탭으로 후기 칸을 연다', async () => {
    attractionsApi.get.mockResolvedValue({ no: 7, title: '경복궁', contentTypeId: 12, latitude: 37.5, longitude: 126.9 });
    attractionsApi.reviewSummary.mockResolvedValue({ 7: { count: 5, avg: 4.3 } });
    const open = vi.spyOn(window, 'open').mockImplementation(() => null);
    const w = mount(PlacePeek, { props: { attraction: { no: 7, title: '경복궁', contentTypeId: 12 } }, global: { stubs } });
    await flushPromises();

    const line = w.get('.pp-review');
    expect(line.text()).toBe('★4.3 · 후기 5개');
    await line.trigger('click');
    expect(open).toHaveBeenCalledWith('/attractions/7#reviews', '_blank', 'noopener');
    open.mockRestore();
  });

  it('후기가 없으면 줄을 그리지 않는다', async () => {
    attractionsApi.get.mockResolvedValue({ no: 8, title: '창덕궁', contentTypeId: 12 });
    attractionsApi.reviewSummary.mockResolvedValue({});
    const w = mount(PlacePeek, { props: { attraction: { no: 8, title: '창덕궁', contentTypeId: 12 } }, global: { stubs } });
    await flushPromises();
    expect(w.find('.pp-review').exists()).toBe(false);
  });
});
