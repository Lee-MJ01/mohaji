import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { attractionsApi } from '@/api/attractions';
import { placesApi } from '@/api/places';
import { regionsApi } from '@/api/regions';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import WishBoard from '@/components/room/WishBoard.vue';

vi.mock('@/api/rooms', () => ({ roomsApi: { addWish: vi.fn() } }));
vi.mock('@/api/attractions', () => ({ attractionsApi: { list: vi.fn() } }));
vi.mock('@/api/places', () => ({ placesApi: { status: vi.fn(), search: vi.fn() } }));
vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn() } }));

function makeItems(page, count = 10, prefix = '관광지') {
  const start = (page - 1) * 10 + 1;
  return Array.from({ length: count }, (_, i) => ({
    no: start + i,
    contentId: 1000 + start + i,
    title: `${prefix} ${start + i}`,
    addr1: `부산 주소 ${start + i}`,
  }));
}

function makeKakaoPlaces(count, prefix = '카카오장소') {
  return Array.from({ length: count }, (_, i) => ({
    kakaoId: `k${prefix}-${i + 1}`,
    name: `${prefix} ${i + 1}`,
    addr: `부산 해운대구 ${i + 1}`,
    category: '카페',
    lat: 35.16 + i * 0.001,
    lng: 129.16 + i * 0.001,
    sidoCode: 6,
    gugunCode: 16,
    kind: 'PLACE',
  }));
}

function deferred() {
  let resolve;
  let reject;
  const promise = new Promise((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

async function mountBoard({ kakaoAvailable = false } = {}) {
  const pinia = createPinia();
  useRoomStore(pinia).snapshot = {
    room: { roomId: 'r1', title: '부산 여행' },
    me: { userId: 'u1' },
    members: [],
    wishes: [],
    messages: [],
  };
  regionsApi.sidos.mockResolvedValue([
    { sidoCode: 1, sidoName: '서울' },
    { sidoCode: 6, sidoName: '부산' },
  ]);
  placesApi.status.mockResolvedValue({ available: kakaoAvailable });

  const wrapper = mount(WishBoard, {
    global: { plugins: [pinia], stubs: { RouterLink: true } },
  });
  await flushPromises();
  return { wrapper, toast: useToastStore(pinia) };
}

describe('WishBoard 장소 찾기 페이지네이션', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('(a) 검색 시 attractionsApi.list가 page:1, size:10으로 불리고 결과 요약과 1쪽만 있을 때 페이저 숨김을 처리한다', async () => {
    attractionsApi.list.mockResolvedValue({
      items: makeItems(1, 5),
      page: 1,
      totalPages: 1,
      total: 5,
    });

    const { wrapper } = await mountBoard();
    await wrapper.get('#wish-sido').setValue('6');
    await wrapper.get('#wish-type').setValue('12');
    await wrapper.get('#wish-keyword').setValue('해운대');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    expect(attractionsApi.list).toHaveBeenCalledExactlyOnceWith({
      sidoCode: '6',
      contentTypeId: '12',
      keyword: '해운대',
      sort: 'popular',
      page: 1,
      size: 10,
    });
    expect(wrapper.get('.result-meta').text()).toBe('관광지 5곳 · 1/1쪽');
    expect(wrapper.find('.pager').exists()).toBe(false);
    wrapper.unmount();
  });

  it('(b) totalPages>1이면 페이저가 보이고 2쪽을 누르면 같은 조건+page:2로 재조회하며 카카오 검색은 다시 부르지 않는다', async () => {
    const page2Deferred = deferred();
    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10), page: 1, totalPages: 3, total: 25 })
      .mockReturnValueOnce(page2Deferred.promise);
    placesApi.search.mockResolvedValue({ live: true, places: makeKakaoPlaces(2) });

    const { wrapper } = await mountBoard({ kakaoAvailable: true });
    await wrapper.get('#wish-sido').setValue('6');
    await wrapper.get('#wish-keyword').setValue('바다');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    expect(placesApi.search).toHaveBeenCalledTimes(1);
    expect(wrapper.get('.result-meta').text()).toBe('관광지 25곳 · 1/3쪽');
    expect(wrapper.findAll('ul.results')[0].findAll('li')).toHaveLength(10);

    // 입력 필드를 바꿔도 페이지 이동은 마지막 검색 조건(lastQuery)을 유지해야 함
    await wrapper.get('#wish-keyword').setValue('다른검색어');

    const scrollSpy = vi.fn();
    wrapper.findAll('ul.results')[0].element.scrollIntoView = scrollSpy;

    const pagerButtons = wrapper.find('.pager').findAll('button');
    const page2Btn = pagerButtons.find((b) => b.text() === '2');
    expect(page2Btn).toBeTruthy();
    await page2Btn.trigger('click');

    // 이동 중에는 기존 1쪽 목록을 유지하고 searching 상태만 표시
    expect(wrapper.get('form.wish-search button[type=submit]').text()).toBe('찾는 중…');
    expect(wrapper.findAll('ul.results')[0].text()).toContain('관광지 1');
    expect(attractionsApi.list).toHaveBeenNthCalledWith(2, {
      sidoCode: '6',
      contentTypeId: undefined,
      keyword: '바다',
      sort: 'popular',
      page: 2,
      size: 10,
    });
    expect(placesApi.search).toHaveBeenCalledTimes(1);

    page2Deferred.resolve({ items: makeItems(2, 10), page: 2, totalPages: 3, total: 25 });
    await flushPromises();

    expect(wrapper.get('.result-meta').text()).toBe('관광지 25곳 · 2/3쪽');
    expect(wrapper.findAll('ul.results')[0].text()).toContain('관광지 11');
    expect(wrapper.findAll('ul.results')[0].text()).not.toContain('관광지 1\n');
    expect(scrollSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' });
    wrapper.unmount();
  });

  it('(c) 조건을 바꾸고 다시 검색하면 1페이지부터 새로 조회한다', async () => {
    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10, '부산명소'), page: 1, totalPages: 2, total: 15 })
      .mockResolvedValueOnce({ items: makeItems(2, 5, '부산명소'), page: 2, totalPages: 2, total: 15 })
      .mockResolvedValueOnce({ items: makeItems(1, 8, '서울명소'), page: 1, totalPages: 1, total: 8 });

    const { wrapper } = await mountBoard();
    await wrapper.get('#wish-sido').setValue('6');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    await wrapper.find('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();
    expect(wrapper.get('.result-meta').text()).toBe('관광지 15곳 · 2/2쪽');

    await wrapper.get('#wish-sido').setValue('1');
    await wrapper.get('#wish-type').setValue('39');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    expect(attractionsApi.list).toHaveBeenNthCalledWith(3, {
      sidoCode: '1',
      contentTypeId: '39',
      keyword: undefined,
      sort: 'popular',
      page: 1,
      size: 10,
    });
    expect(wrapper.get('.result-meta').text()).toBe('관광지 8곳 · 1/1쪽');
    expect(wrapper.text()).toContain('서울명소 1');
    wrapper.unmount();
  });

  it('(d) 늦게 온 1쪽 응답이 2쪽 결과를 덮지 않는다', async () => {
    const slowPage1 = deferred();
    const fastPage2 = deferred();

    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10, '초기'), page: 1, totalPages: 3, total: 25 })
      .mockResolvedValueOnce({ items: makeItems(2, 10, '이동2'), page: 2, totalPages: 3, total: 25 })
      .mockReturnValueOnce(slowPage1.promise)
      .mockReturnValueOnce(fastPage2.promise);

    const { wrapper } = await mountBoard();
    await wrapper.get('#wish-keyword').setValue('해변');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    // 2쪽으로 이동 완료
    await wrapper.find('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('이동2 11');

    // 1쪽 클릭(느린 응답) 직후 다시 2쪽 클릭(빠른 응답)
    await wrapper.find('.pager').findAll('button').find((b) => b.text() === '1').trigger('click');
    await wrapper.find('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');

    fastPage2.resolve({ items: makeItems(2, 10, '최신2쪽'), page: 2, totalPages: 3, total: 25 });
    await flushPromises();
    expect(wrapper.text()).toContain('최신2쪽 11');
    expect(wrapper.get('.result-meta').text()).toBe('관광지 25곳 · 2/3쪽');

    // 뒤늦게 도착한 1쪽 응답은 무시되어야 한다
    slowPage1.resolve({ items: makeItems(1, 10, '늦은1쪽'), page: 1, totalPages: 3, total: 25 });
    await flushPromises();

    expect(wrapper.text()).toContain('최신2쪽 11');
    expect(wrapper.text()).not.toContain('늦은1쪽 1');
    expect(wrapper.get('.result-meta').text()).toBe('관광지 25곳 · 2/3쪽');
    wrapper.unmount();
  });

  it('(e) 카카오 결과 12개면 10개와 페이저를 보여 주고, 2쪽에서 나머지 2개를 표시하며 새 검색 시 1쪽으로 초기화된다', async () => {
    attractionsApi.list.mockResolvedValue({ items: [], page: 1, totalPages: 0, total: 0 });
    placesApi.search
      .mockResolvedValueOnce({ live: true, places: makeKakaoPlaces(12) })
      .mockResolvedValueOnce({ live: true, places: makeKakaoPlaces(12) });

    const { wrapper } = await mountBoard({ kakaoAvailable: true });
    await wrapper.get('#wish-keyword').setValue('카페');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    const kakaoBox = wrapper.get('.kakao-box');
    expect(kakaoBox.findAll('ul.results li')).toHaveLength(10);
    expect(kakaoBox.text()).toContain('카카오장소 1');
    expect(kakaoBox.text()).toContain('카카오장소 10');
    expect(kakaoBox.text()).not.toContain('카카오장소 11');

    const kakaoPager = kakaoBox.find('.pager');
    expect(kakaoPager.exists()).toBe(true);
    await kakaoPager.findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();

    expect(kakaoBox.findAll('ul.results li')).toHaveLength(2);
    expect(kakaoBox.text()).toContain('카카오장소 11');
    expect(kakaoBox.text()).toContain('카카오장소 12');
    expect(placesApi.search).toHaveBeenCalledTimes(1);

    // 새 검색 시 1쪽으로 복귀
    await wrapper.get('#wish-keyword').setValue('베이커리');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    expect(wrapper.get('.kakao-box').findAll('ul.results li')).toHaveLength(10);
    expect(wrapper.get('.kakao-box').find('.pager button.on').text()).toBe('1');
    wrapper.unmount();
  });

  it('근처 관광지 검색도 10개씩 페이징하고 total 기준 토스트를 띄우며 2쪽 이동 시 같은 좌표 조건을 유지한다', async () => {
    attractionsApi.list
      .mockResolvedValueOnce({ items: [], page: 1, totalPages: 0, total: 0 })
      .mockResolvedValueOnce({ items: makeItems(1, 10, '근처'), page: 1, totalPages: 3, total: 23 })
      .mockResolvedValueOnce({ items: makeItems(2, 10, '근처'), page: 2, totalPages: 3, total: 23 });
    placesApi.search.mockResolvedValue({ live: true, places: makeKakaoPlaces(1) });

    const { wrapper, toast } = await mountBoard({ kakaoAvailable: true });
    const toastSpy = vi.spyOn(toast, 'show');

    await wrapper.get('#wish-keyword').setValue('카페');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    const nearbyBtn = wrapper.get('.kakao-box').findAll('button').find((b) => b.text() === '근처 관광지');
    await nearbyBtn.trigger('click');
    await flushPromises();

    expect(attractionsApi.list).toHaveBeenNthCalledWith(2, {
      nearLat: 35.16,
      nearLng: 129.16,
      sort: 'distance',
      page: 1,
      size: 10,
    });
    expect(toastSpy).toHaveBeenCalledWith("'카카오장소 1' 근처 관광지 23곳을 찾았어요");
    expect(wrapper.get('.result-meta').text()).toBe('관광지 23곳 · 1/3쪽');

    await wrapper.find('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();

    expect(attractionsApi.list).toHaveBeenNthCalledWith(3, {
      nearLat: 35.16,
      nearLng: 129.16,
      sort: 'distance',
      page: 2,
      size: 10,
    });
    expect(wrapper.get('.result-meta').text()).toBe('관광지 23곳 · 2/3쪽');
    expect(wrapper.text()).toContain('근처 11');
    wrapper.unmount();
  });

  it('응답에 total이 없으면 요약 줄을 생략한다', async () => {
    attractionsApi.list.mockResolvedValue({ items: makeItems(1, 2) });

    const { wrapper } = await mountBoard();
    await wrapper.get('#wish-keyword').setValue('광안리');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    expect(wrapper.find('.result-meta').exists()).toBe(false);
    expect(wrapper.find('.pager').exists()).toBe(false);
    wrapper.unmount();
  });

  it('새 검색 1쪽 응답 대기 중에는 이전 결과 페이저 클릭을 무시하고 새 검색 1쪽 응답을 유지한다', async () => {
    const searchB = deferred();
    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10, '검색A'), page: 1, totalPages: 3, total: 25 })
      .mockReturnValueOnce(searchB.promise)
      .mockResolvedValueOnce({ items: makeItems(2, 2, '검색B'), page: 2, totalPages: 2, total: 12 });

    const { wrapper } = await mountBoard();
    await wrapper.get('#wish-sido').setValue('6');
    await wrapper.get('#wish-keyword').setValue('해변');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    // 새 검색 B 제출 직후 응답 대기 중에 이전 결과(A)의 2쪽 버튼 클릭
    await wrapper.get('#wish-keyword').setValue('산');
    await wrapper.get('form.wish-search').trigger('submit');

    const pager = wrapper.get('.pager');
    expect(pager.classes()).toContain('disabled');
    expect(pager.attributes('aria-disabled')).toBe('true');

    await pager.findAll('button').find((b) => b.text() === '2').trigger('click');
    expect(attractionsApi.list).toHaveBeenCalledTimes(2);

    // B의 1쪽 응답이 무효화되지 않고 정상 반영됨
    searchB.resolve({ items: makeItems(1, 10, '검색B'), page: 1, totalPages: 2, total: 12 });
    await flushPromises();

    expect(wrapper.get('.result-meta').text()).toBe('관광지 12곳 · 1/2쪽');
    expect(wrapper.text()).toContain('검색B 1');
    expect(wrapper.get('.pager').classes()).not.toContain('disabled');

    // 이후 2쪽 클릭은 B의 조건으로 전송됨
    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();
    expect(attractionsApi.list).toHaveBeenNthCalledWith(3, {
      sidoCode: '6',
      contentTypeId: undefined,
      keyword: '산',
      sort: 'popular',
      page: 2,
      size: 10,
    });
    expect(wrapper.text()).toContain('검색B 11');
    wrapper.unmount();
  });

  it('새 검색 1쪽 요청이 실패하면 이전 목록과 이전 검색 조건을 그대로 유지한다', async () => {
    const failedB = deferred();
    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10, '검색A'), page: 1, totalPages: 3, total: 25 })
      .mockReturnValueOnce(failedB.promise)
      .mockResolvedValueOnce({ items: makeItems(2, 10, '검색A'), page: 2, totalPages: 3, total: 25 });

    const { wrapper, toast } = await mountBoard();
    const toastSpy = vi.spyOn(toast, 'show');

    await wrapper.get('#wish-sido').setValue('6');
    await wrapper.get('#wish-keyword').setValue('해변');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    await wrapper.get('#wish-keyword').setValue('산');
    await wrapper.get('form.wish-search').trigger('submit');

    failedB.reject(new Error('검색 실패'));
    await flushPromises();

    expect(toastSpy).toHaveBeenCalledWith('검색 실패', 'err');
    expect(wrapper.get('.result-meta').text()).toBe('관광지 25곳 · 1/3쪽');
    expect(wrapper.text()).toContain('검색A 1');

    // 실패 후 2쪽을 누르면 B가 아니라 이전 성공 조건 A로 조회
    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();

    expect(attractionsApi.list).toHaveBeenNthCalledWith(3, {
      sidoCode: '6',
      contentTypeId: undefined,
      keyword: '해변',
      sort: 'popular',
      page: 2,
      size: 10,
    });
    expect(wrapper.get('.result-meta').text()).toBe('관광지 25곳 · 2/3쪽');
    expect(wrapper.text()).toContain('검색A 11');
    wrapper.unmount();
  });

  it('근처 관광지 검색도 1쪽 대기 중 이전 페이저 클릭을 막고, 실패 시 이전 조건을 유지한다', async () => {
    const nearbyFail = deferred();
    const nearbyOk = deferred();
    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10, '검색A'), page: 1, totalPages: 3, total: 25 })
      .mockReturnValueOnce(nearbyFail.promise)
      .mockResolvedValueOnce({ items: makeItems(2, 10, '검색A'), page: 2, totalPages: 3, total: 25 })
      .mockReturnValueOnce(nearbyOk.promise)
      .mockResolvedValueOnce({ items: makeItems(2, 4, '근처'), page: 2, totalPages: 2, total: 14 });
    placesApi.search.mockResolvedValue({ live: true, places: makeKakaoPlaces(1) });

    const { wrapper, toast } = await mountBoard({ kakaoAvailable: true });
    const toastSpy = vi.spyOn(toast, 'show');

    await wrapper.get('#wish-sido').setValue('6');
    await wrapper.get('#wish-keyword').setValue('카페');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    const nearbyBtn = wrapper.get('.kakao-box').findAll('button').find((b) => b.text() === '근처 관광지');
    await nearbyBtn.trigger('click');

    // 대기 중 이전 페이저 클릭 무시
    expect(wrapper.get('.pager').classes()).toContain('disabled');
    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    expect(attractionsApi.list).toHaveBeenCalledTimes(2);

    // 근처 검색 1쪽 실패 -> 이전 목록·조건 유지
    nearbyFail.reject(new Error('근처 검색 오류'));
    await flushPromises();

    expect(toastSpy).toHaveBeenCalledWith('근처 검색 오류', 'err');
    expect(wrapper.text()).toContain('검색A 1');

    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();
    expect(attractionsApi.list).toHaveBeenNthCalledWith(3, {
      sidoCode: '6',
      contentTypeId: undefined,
      keyword: '카페',
      sort: 'popular',
      page: 2,
      size: 10,
    });

    // 다시 근처 관광지 클릭 후 대기 중 이전 페이저 클릭 무시 -> 1쪽 응답 정상 반영
    await nearbyBtn.trigger('click');
    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '1').trigger('click');
    expect(attractionsApi.list).toHaveBeenCalledTimes(4);

    nearbyOk.resolve({ items: makeItems(1, 10, '근처'), page: 1, totalPages: 2, total: 14 });
    await flushPromises();

    expect(wrapper.get('.result-meta').text()).toBe('관광지 14곳 · 1/2쪽');
    expect(wrapper.text()).toContain('근처 1');
    expect(toastSpy).toHaveBeenCalledWith("'카카오장소 1' 근처 관광지 14곳을 찾았어요");

    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();
    expect(attractionsApi.list).toHaveBeenNthCalledWith(5, {
      nearLat: 35.16,
      nearLng: 129.16,
      sort: 'distance',
      page: 2,
      size: 10,
    });
    expect(wrapper.text()).toContain('근처 11');
    wrapper.unmount();
  });

  it('결과 수가 줄어 요청 쪽이 totalPages를 초과하면 같은 조건으로 마지막 유효 쪽을 한 번 다시 조회한다', async () => {
    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10, '초기'), page: 1, totalPages: 3, total: 25 })
      .mockResolvedValueOnce({ items: [], page: 3, totalPages: 2, total: 15 })
      .mockResolvedValueOnce({ items: makeItems(2, 5, '축소'), page: 2, totalPages: 2, total: 15 });

    const { wrapper } = await mountBoard();
    await wrapper.get('#wish-sido').setValue('6');
    await wrapper.get('#wish-keyword').setValue('야경');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '3').trigger('click');
    await flushPromises();

    expect(attractionsApi.list).toHaveBeenNthCalledWith(2, {
      sidoCode: '6',
      contentTypeId: undefined,
      keyword: '야경',
      sort: 'popular',
      page: 3,
      size: 10,
    });
    expect(attractionsApi.list).toHaveBeenNthCalledWith(3, {
      sidoCode: '6',
      contentTypeId: undefined,
      keyword: '야경',
      sort: 'popular',
      page: 2,
      size: 10,
    });
    expect(wrapper.get('.result-meta').text()).toBe('관광지 15곳 · 2/2쪽');
    expect(wrapper.findAll('ul.results')[0].findAll('li')).toHaveLength(5);
    expect(wrapper.text()).toContain('축소 11');
    expect(wrapper.get('.pager button.on').text()).toBe('2');
    wrapper.unmount();
  });

  it('카카오 검색에서 이전 요청이 먼저 끝나도 최신 로딩 상태를 유지하고, 나중에 끝나거나 실패해도 최신 목록과 현재 쪽을 유지한다', async () => {
    const kakao1 = deferred();
    const kakao2 = deferred();
    const kakao3 = deferred();
    const kakao4 = deferred();
    const kakao5 = deferred();
    const kakao6 = deferred();

    attractionsApi.list.mockResolvedValue({ items: [], page: 1, totalPages: 0, total: 0 });
    placesApi.search
      .mockReturnValueOnce(kakao1.promise)
      .mockReturnValueOnce(kakao2.promise)
      .mockReturnValueOnce(kakao3.promise)
      .mockReturnValueOnce(kakao4.promise)
      .mockReturnValueOnce(kakao5.promise)
      .mockReturnValueOnce(kakao6.promise);

    const { wrapper } = await mountBoard({ kakaoAvailable: true });

    // 케이스 1: 이전 요청(kakao1)이 먼저 끝나도 최신 요청(kakao2)의 로딩 표시가 유지됨
    await wrapper.get('#wish-keyword').setValue('카페');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    await wrapper.get('#wish-keyword').setValue('베이커리');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    kakao1.resolve({ live: true, places: makeKakaoPlaces(3, '이전카페') });
    await flushPromises();

    expect(wrapper.get('.kakao-box').text()).toContain('카카오 장소를 찾는 중…');
    expect(wrapper.get('.kakao-box').text()).not.toContain('이전카페 1');

    kakao2.resolve({ live: true, places: makeKakaoPlaces(2, '최신빵집') });
    await flushPromises();

    expect(wrapper.get('.kakao-box').text()).not.toContain('카카오 장소를 찾는 중…');
    expect(wrapper.get('.kakao-box').text()).toContain('최신빵집 1');
    expect(wrapper.get('.kakao-box').text()).not.toContain('이전카페 1');

    // 케이스 2: 이전 요청(kakao3)이 나중에 성공해도 최신 목록(kakao4)과 2쪽 상태가 유지됨
    await wrapper.get('#wish-keyword').setValue('라멘');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    await wrapper.get('#wish-keyword').setValue('국밥');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    kakao4.resolve({ live: true, places: makeKakaoPlaces(12, '최신국밥') });
    await flushPromises();

    await wrapper.get('.kakao-box .pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();
    expect(wrapper.get('.kakao-box').text()).toContain('최신국밥 11');
    expect(wrapper.get('.kakao-box .pager button.on').text()).toBe('2');

    kakao3.resolve({ live: true, places: makeKakaoPlaces(4, '늦은라멘') });
    await flushPromises();

    expect(wrapper.get('.kakao-box').text()).toContain('최신국밥 11');
    expect(wrapper.get('.kakao-box').text()).not.toContain('늦은라멘 1');
    expect(wrapper.get('.kakao-box .pager button.on').text()).toBe('2');

    // 케이스 3: 이전 요청(kakao5)이 나중에 실패해도 최신 목록(kakao6)과 2쪽 상태가 유지됨
    await wrapper.get('#wish-keyword').setValue('분식');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    await wrapper.get('#wish-keyword').setValue('파스타');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    kakao6.resolve({ live: true, places: makeKakaoPlaces(12, '최신파스타') });
    await flushPromises();

    await wrapper.get('.kakao-box .pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();

    kakao5.reject(new Error('지연 실패'));
    await flushPromises();

    expect(wrapper.get('.kakao-box').text()).toContain('최신파스타 11');
    expect(wrapper.get('.kakao-box .pager button.on').text()).toBe('2');
    wrapper.unmount();
  });

  it('2쪽 항목을 찜하면 해당 ID로 저장하고 1쪽을 거쳐 2쪽으로 돌아와도 담았어요가 유지된다', async () => {
    attractionsApi.list
      .mockResolvedValueOnce({ items: makeItems(1, 10), page: 1, totalPages: 2, total: 15 })
      .mockResolvedValueOnce({ items: makeItems(2, 5), page: 2, totalPages: 2, total: 15 })
      .mockResolvedValueOnce({ items: makeItems(1, 10), page: 1, totalPages: 2, total: 15 })
      .mockResolvedValueOnce({ items: makeItems(2, 5), page: 2, totalPages: 2, total: 15 });
    roomsApi.addWish.mockResolvedValue({
      wishId: 77,
      roomId: 'r1',
      attractionNo: 12,
      contentId: 1012,
      title: '관광지 12',
      addr1: '부산 주소 12',
      likeCount: 0,
      addedByName: '민수',
    });

    const { wrapper } = await mountBoard();
    await wrapper.get('#wish-keyword').setValue('부산');
    await wrapper.get('form.wish-search').trigger('submit');
    await flushPromises();

    // 2쪽 이동 후 두 번째 항목(no: 12) 찜
    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();

    const page2Rows = wrapper.findAll('ul.results')[0].findAll('li');
    expect(page2Rows[1].text()).toContain('관광지 12');
    await page2Rows[1].get('button').trigger('click');
    await flushPromises();

    expect(roomsApi.addWish).toHaveBeenCalledExactlyOnceWith('r1', 12);
    expect(wrapper.findAll('ul.results')[0].findAll('li')[1].get('button').text()).toBe('담았어요');
    expect(wrapper.findAll('ul.results')[0].findAll('li')[1].get('button').element.disabled).toBe(true);

    // 1쪽 이동 후 다시 2쪽 복귀
    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '1').trigger('click');
    await flushPromises();
    expect(wrapper.findAll('ul.results')[0].text()).toContain('관광지 1');

    await wrapper.get('.pager').findAll('button').find((b) => b.text() === '2').trigger('click');
    await flushPromises();

    const returnedRows = wrapper.findAll('ul.results')[0].findAll('li');
    expect(returnedRows[0].get('button').text()).toBe('찜');
    expect(returnedRows[1].get('button').text()).toBe('담았어요');
    expect(returnedRows[1].get('button').element.disabled).toBe(true);
    wrapper.unmount();
  });
});
