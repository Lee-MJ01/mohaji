import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createRouter, createMemoryHistory } from 'vue-router';

vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(), popular: vi.fn() } }));
vi.mock('@/api/plans', () => ({ plansApi: { publicList: vi.fn(), showcase: vi.fn() } }));

import { regionsApi } from '@/api/regions';
import { plansApi } from '@/api/plans';
import { useAuthStore } from '@/stores/auth';
import AppHeader from '@/components/layout/AppHeader.vue';
import HomeView from '@/views/HomeView.vue';

const stub = { template: '<div />' };
function makeRouter() {
  const routes = ['/', '/plans', '/rooms', '/attractions', '/ai', '/taste', '/hotplaces', '/news', '/chargers', '/notices', '/boards', '/qna', '/plans/:id']
    .map((path) => ({ path, component: stub }));
  routes.push(
    { path: '/plans/new', name: 'plan-new', component: stub },
    { path: '/members/login', name: 'login', component: stub },
    { path: '/members/join', name: 'join', component: stub },
  );
  return createRouter({ history: createMemoryHistory(), routes });
}

async function mountWith(comp, { loggedIn = false } = {}) {
  const pinia = createPinia();
  setActivePinia(pinia);
  const auth = useAuthStore();
  if (loggedIn) { auth.user = { userId: 'u', userName: '테스터', role: 'USER' }; }
  const router = makeRouter();
  router.push('/');
  await router.isReady();
  const w = mount(comp, { global: { plugins: [pinia, router] } });
  await flushPromises();
  return { w, router };
}

describe('AppHeader', () => {
  it('주 메뉴 3개와 더보기 8개 항목을 보여 준다 (비로그인은 여행 계획→/plans/new, 더보기에 여행방 안내)', async () => {
    const { w } = await mountWith(AppHeader);
    const main = w.findAll('.menu > a').map((a) => a.text());
    expect(main).toEqual(['여행 계획', '여행지 찾기', 'AI 도우미']);
    expect(w.get('.menu > a').attributes('href')).toBe('/plans/new');
    expect(w.findAll('.dd-panel a').map((a) => a.text())).toEqual(['함께 짜는 여행방', '여행 취향 테스트', '핫플레이스', '여행 뉴스', '충전소', '공지사항', '자유게시판', 'QnA']);
  });

  it('로그인하면 여행방이 여행 계획 바로 뒤에 나오고 여행 계획은 /plans 로 간다', async () => {
    const { w } = await mountWith(AppHeader, { loggedIn: true });
    expect(w.findAll('.menu > a').map((a) => a.text())).toEqual(['여행 계획', '여행방', '여행지 찾기', 'AI 도우미']);
    expect(w.get('.menu > a').attributes('href')).toBe('/plans');
    expect(w.findAll('.dd-panel a').map((a) => a.text())).toEqual(['여행 취향 테스트', '핫플레이스', '여행 뉴스', '충전소', '공지사항', '자유게시판', 'QnA']);
  });

  it('데스크톱과 모바일의 로그인·가입 링크가 이전 화면 주소를 이어 준다', async () => {
    const { w, router } = await mountWith(AppHeader);
    await router.push('/ai?q=부산');
    const expected = { redirect: router.currentRoute.value.fullPath };
    const checkLinks = () => {
      for (const area of ['.user', '.drawer']) {
        expect(w.get(area + ' a[href^="/members/login"]').attributes('href'))
          .toBe(router.resolve({ name: 'login', query: expected }).href);
        expect(w.get(area + ' a[href^="/members/join"]').attributes('href'))
          .toBe(router.resolve({ name: 'join', query: expected }).href);
      }
    };
    checkLinks();
    await router.push({ name: 'login', query: expected });
    checkLinks();
  });
});

describe('HomeView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    regionsApi.sidos.mockResolvedValue([{ sidoCode: 1, sidoName: '서울' }, { sidoCode: 39, sidoName: '제주' }]);
    regionsApi.popular.mockRejectedValue(new Error('지역 서버 응답 실패'));
    plansApi.showcase.mockResolvedValue({ featured: [], popular: [] });
    plansApi.publicList.mockResolvedValue({ items: [] });
  });

  it('계획 시작을 누르면 지역·날짜를 query로 plan-new에 간다', async () => {
    const { w, router } = await mountWith(HomeView);
    const push = vi.spyOn(router, 'push');
    await w.find('select').setValue('39');
    const [s, e] = w.findAll('input[type=date]');
    await s.setValue('2026-12-10');
    await e.setValue('2026-12-12');
    await w.find('form').trigger('submit');
    expect(push).toHaveBeenCalledWith({ name: 'plan-new', query: { sido: 39, start: '2026-12-10', end: '2026-12-12' } });
  });

  it('지역을 안 고르면 sido는 빼고, 날짜가 거꾸로면 이동하지 않는다', async () => {
    const { w, router } = await mountWith(HomeView);
    const push = vi.spyOn(router, 'push');
    await w.find('form').trigger('submit');
    expect(push.mock.calls[0][0].query).not.toHaveProperty('sido');
    push.mockClear();
    const [s, e] = w.findAll('input[type=date]');
    await s.setValue('2026-12-12');
    await e.setValue('2026-12-10');
    await w.find('form').trigger('submit');
    expect(push).not.toHaveBeenCalled();
  });

  it('공개 계획이 없으면 안내와 AI 도우미 링크를 보여 준다', async () => {
    const { w } = await mountWith(HomeView);
    expect(w.text()).toContain('아직 공개된 계획이 없어요');
    expect(w.find('a[href="/ai"]').exists()).toBe(true);
  });

  it('불러오기 실패도 같은 안내로 처리하고, 인기 지역은 6곳', async () => {
    plansApi.publicList.mockRejectedValue(new Error('x'));
    const { w } = await mountWith(HomeView);
    expect(w.text()).toContain('아직 공개된 계획이 없어요');
    expect(w.findAll('.pass')).toHaveLength(6);
  });

  it('예시 계획 카드는 계획 상세로 연결된다', async () => {
    plansApi.publicList.mockResolvedValue({ items: [{ planId: 7, title: '제주 2박', startDate: '2026-12-10', endDate: '2026-12-12', itemCount: 5 }] });
    const { w } = await mountWith(HomeView);
    expect(w.find('a.ticket').attributes('href')).toBe('/plans/7');
    expect(w.text()).toContain('3일');
  });

  it('추천이 비어 있으면 좋아요 목록을 먼저 보여 준다', async () => {
    plansApi.showcase.mockResolvedValue({ featured: [], popular: [
      { planId: 7, title: '제주 2박', startDate: '2026-12-10', endDate: '2026-12-12', likeCount: 5, sidoName: '제주' },
    ] });
    const { w } = await mountWith(HomeView);
    expect(w.get('[role="tab"][aria-selected="true"]').text()).toContain('좋아요 많은 계획');
    expect(w.get('.ticket .tag').text()).toBe('❤️ 5');
    expect(plansApi.publicList).not.toHaveBeenCalled();
  });

  it('인기 지역의 실제 점수는 막대로, 보충 지역은 안내만 보여 준다', async () => {
    regionsApi.popular.mockResolvedValue([
      { sidoCode: 6, name: '부산', rank: 1, score: 100, counts: { plan: 0, ai: 2, search: 3, view: 4 }, sample: false },
      { sidoCode: 1, name: '서울', rank: 2, score: 0, sample: true },
    ]);
    const { w } = await mountWith(HomeView);
    expect(w.get('[role="meter"]').attributes('aria-valuenow')).toBe('100');
    expect(w.get('.pass').text()).toContain('AI 문의 2 · 찾아봄 7');
    expect(w.findAll('[role="meter"]')).toHaveLength(1);
    expect(w.findAll('.pass')[1].text()).toContain('데이터가 모이는 중이에요');
  });
});
