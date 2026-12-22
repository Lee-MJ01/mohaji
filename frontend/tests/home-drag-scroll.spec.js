import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, nextTick, ref } from 'vue';
import { mount, flushPromises } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createRouter, createMemoryHistory } from 'vue-router';

vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(), popular: vi.fn() } }));
vi.mock('@/api/plans', () => ({ plansApi: { publicList: vi.fn(), showcase: vi.fn() } }));

import { regionsApi } from '@/api/regions';
import { plansApi } from '@/api/plans';
import { useDragScroll } from '@/composables/useDragScroll';
import HomeView from '@/views/HomeView.vue';

function mockMetrics(el, { clientWidth, scrollWidth, scrollLeft = 0 }) {
  Object.defineProperty(el, 'clientWidth', { configurable: true, get: () => clientWidth });
  Object.defineProperty(el, 'scrollWidth', { configurable: true, get: () => scrollWidth });
  el.scrollLeft = scrollLeft;
}

function firePointer(target, type, init = {}) {
  const evt = new MouseEvent(type, { bubbles: true, cancelable: true, clientX: init.clientX ?? 0, button: init.button ?? 0, buttons: init.buttons ?? (type === 'pointerup' ? 0 : 1) });
  Object.defineProperty(evt, 'pointerId', { value: init.pointerId ?? 1 });
  Object.defineProperty(evt, 'pointerType', { value: init.pointerType ?? 'mouse' });
  target.dispatchEvent(evt);
  return evt;
}

function makePlans(count, startId = 1) {
  return Array.from({ length: count }, (_, i) => ({
    planId: startId + i,
    title: `여행 계획 ${startId + i}`,
    startDate: '2026-12-10',
    endDate: '2026-12-12',
    likeCount: 20 - i,
    sidoName: '제주',
    featuredNote: `추천 문구 ${startId + i}`,
  }));
}

const stub = { template: '<div />' };
function makeRouter() {
  const routes = ['/', '/taste', '/ai', '/rooms', '/attractions', '/plans/:id']
    .map((path) => ({ path, component: stub }));
  routes.push({ path: '/plans/new', name: 'plan-new', component: stub });
  return createRouter({ history: createMemoryHistory(), routes });
}

async function mountHome() {
  const pinia = createPinia();
  setActivePinia(pinia);
  const router = makeRouter();
  await router.push('/');
  await router.isReady();
  const w = mount(HomeView, { global: { plugins: [pinia, router] } });
  await flushPromises();
  return { w, router };
}

describe('useDragScroll', () => {
  const originalMatchMedia = window.matchMedia;

  afterEach(() => {
    window.matchMedia = originalMatchMedia;
    vi.restoreAllMocks();
  });

  function mountHarness() {
    let api;
    const onLinkClick = vi.fn();
    const Comp = defineComponent({
      setup() {
        const rail = ref(null);
        api = useDragScroll(rail);
        return { rail, ...api, onLinkClick };
      },
      template: `
        <div ref="rail" class="rail">
          <a class="ticket" href="#1" @click.prevent="onLinkClick">카드 1</a>
          <a class="ticket" href="#2" @click.prevent="onLinkClick">카드 2</a>
        </div>
      `,
    });
    const w = mount(Comp, { attachTo: document.body });
    return { w, api, onLinkClick, railEl: w.get('.rail').element };
  }

  it('넘침 여부에 따라 canScroll·canPrev·canNext를 판정한다', () => {
    const { w, api, railEl } = mountHarness();

    mockMetrics(railEl, { clientWidth: 900, scrollWidth: 900, scrollLeft: 0 });
    api.update();
    expect(api.canScroll.value).toBe(false);
    expect(api.canPrev.value).toBe(false);
    expect(api.canNext.value).toBe(false);

    mockMetrics(railEl, { clientWidth: 900, scrollWidth: 2000, scrollLeft: 0 });
    api.update();
    expect(api.canScroll.value).toBe(true);
    expect(api.canPrev.value).toBe(false);
    expect(api.canNext.value).toBe(true);

    railEl.scrollLeft = 400;
    railEl.dispatchEvent(new Event('scroll'));
    expect(api.canPrev.value).toBe(true);
    expect(api.canNext.value).toBe(true);

    railEl.scrollLeft = 1100;
    railEl.dispatchEvent(new Event('scroll'));
    expect(api.canPrev.value).toBe(true);
    expect(api.canNext.value).toBe(false);

    w.unmount();
  });

  it('6px 넘게 끌면 드래그로 스크롤하고 뒤따르는 click을 막는다', () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: true });
    const { w, api, onLinkClick, railEl } = mountHarness();
    const link = w.get('a.ticket').element;

    mockMetrics(railEl, { clientWidth: 900, scrollWidth: 2000, scrollLeft: 0 });
    api.update();

    firePointer(link, 'pointerdown', { clientX: 500 });
    firePointer(window, 'pointermove', { clientX: 460 });
    expect(api.isDragging.value).toBe(true);
    expect(railEl.scrollLeft).toBe(40);

    firePointer(window, 'pointerup', { clientX: 460 });
    expect(api.isDragging.value).toBe(false);

    const clickEvt = new MouseEvent('click', { bubbles: true, cancelable: true });
    link.dispatchEvent(clickEvt);
    expect(clickEvt.defaultPrevented).toBe(true);
    expect(onLinkClick).not.toHaveBeenCalled();

    w.unmount();
  });

  it('6px 이하 이동은 클릭을 막지 않고, 터치 입력은 네이티브에 맡긴다', () => {
    const { w, api, onLinkClick, railEl } = mountHarness();
    const link = w.get('a.ticket').element;

    mockMetrics(railEl, { clientWidth: 900, scrollWidth: 2000, scrollLeft: 0 });
    api.update();

    // 5px 이동은 일반 클릭으로 통과
    firePointer(link, 'pointerdown', { clientX: 300 });
    firePointer(window, 'pointermove', { clientX: 295 });
    expect(api.isDragging.value).toBe(false);
    firePointer(window, 'pointerup', { clientX: 295 });
    link.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }));
    expect(onLinkClick).toHaveBeenCalledTimes(1);

    // 터치 포인터는 드래그 핸들러가 가로채지 않는다
    firePointer(link, 'pointerdown', { clientX: 300, pointerType: 'touch' });
    firePointer(window, 'pointermove', { clientX: 200, pointerType: 'touch' });
    expect(api.isDragging.value).toBe(false);
    expect(railEl.scrollLeft).toBe(0);
    firePointer(window, 'pointerup', { clientX: 200, pointerType: 'touch' });

    w.unmount();
  });

  it('넘칠 때만 기본 dragstart를 막고, 동작 줄이기에서는 관성 없이 동작한다', () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: true });
    const rafSpy = vi.spyOn(window, 'requestAnimationFrame');
    const { w, api, railEl } = mountHarness();
    const link = w.get('a.ticket').element;

    // 넘치지 않으면 dragstart를 막지 않는다
    mockMetrics(railEl, { clientWidth: 900, scrollWidth: 900, scrollLeft: 0 });
    api.update();
    const noOverflowDrag = new Event('dragstart', { bubbles: true, cancelable: true });
    link.dispatchEvent(noOverflowDrag);
    expect(noOverflowDrag.defaultPrevented).toBe(false);

    // 넘치면 dragstart를 막고, reduced-motion에서는 관성 rAF를 돌리지 않는다
    mockMetrics(railEl, { clientWidth: 900, scrollWidth: 2000, scrollLeft: 0 });
    api.update();
    const overflowDrag = new Event('dragstart', { bubbles: true, cancelable: true });
    link.dispatchEvent(overflowDrag);
    expect(overflowDrag.defaultPrevented).toBe(true);

    firePointer(link, 'pointerdown', { clientX: 500 });
    firePointer(window, 'pointermove', { clientX: 350 });
    firePointer(window, 'pointerup', { clientX: 350 });
    expect(rafSpy).not.toHaveBeenCalled();

    w.unmount();
  });

  it('일반 모션에서는 빠르게 놓을 때 가벼운 관성이 돌고 휠 입력으로 즉시 멈춘다', () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: false });
    let t = 1000;
    vi.spyOn(performance, 'now').mockImplementation(() => t);
    const queued = [];
    vi.spyOn(window, 'requestAnimationFrame').mockImplementation((cb) => {
      queued.push(cb);
      return queued.length;
    });
    vi.spyOn(window, 'cancelAnimationFrame').mockImplementation(() => {});

    const { w, api, railEl } = mountHarness();
    const link = w.get('a.ticket').element;
    mockMetrics(railEl, { clientWidth: 900, scrollWidth: 2500, scrollLeft: 0 });
    api.update();

    firePointer(link, 'pointerdown', { clientX: 600 });
    t = 1010;
    firePointer(window, 'pointermove', { clientX: 580 });
    t = 1020;
    firePointer(window, 'pointermove', { clientX: 520 });
    t = 1025;
    firePointer(window, 'pointerup', { clientX: 520 });

    expect(api.isCoasting.value).toBe(true);
    expect(queued.length).toBe(1);
    const beforeCoast = railEl.scrollLeft;

    t = 1041;
    queued[0]();
    expect(railEl.scrollLeft).toBeGreaterThan(beforeCoast);

    railEl.dispatchEvent(new Event('wheel'));
    expect(api.isCoasting.value).toBe(false);

    w.unmount();
  });

  it('키보드 초점이 화면 밖 카드에 가면 --rail-pad 여백으로 보이게 스크롤한다', () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: true });
    const { w, api, railEl } = mountHarness();
    const [first, second] = w.findAll('a.ticket').map((n) => n.element);

    mockMetrics(railEl, { clientWidth: 276, scrollWidth: 900, scrollLeft: 0 });
    railEl.style.setProperty('--rail-pad', '12px');
    api.update();

    railEl.getBoundingClientRect = () => ({ left: 0, right: 276, width: 276, top: 0, bottom: 200, height: 200 });
    second.getBoundingClientRect = () => ({ left: 260, right: 512, width: 252, top: 0, bottom: 200, height: 200 });

    second.dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
    expect(railEl.scrollLeft).toBe(512 - (276 - 12));

    // 왼쪽으로 가려진 카드에 키보드 초점이 갈 때도 같은 --rail-pad(12px) 여백을 확보한다
    railEl.scrollLeft = 248;
    first.getBoundingClientRect = () => ({ left: -200, right: 52, width: 252, top: 0, bottom: 200, height: 200 });
    first.dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
    expect(railEl.scrollLeft).toBe(248 - (12 - (-200)));

    w.unmount();
  });

  it('끄는 중 창 초점을 잃거나 버튼이 풀린 채 돌아오면 드래그를 끝낸다', () => {
    const { w, api } = mountHarness();
    const rail = w.get('.rail').element;
    mockMetrics(rail, { clientWidth: 300, scrollWidth: 1000, scrollLeft: 0 });
    for (const lose of [() => window.dispatchEvent(new Event('blur')), () => firePointer(window, 'pointermove', { clientX: 100, buttons: 0 })]) {
      rail.scrollLeft = 0;
      api.update();
      firePointer(rail, 'pointerdown', { clientX: 200 });
      firePointer(window, 'pointermove', { clientX: 150 });
      expect(rail.scrollLeft).toBe(50);
      lose();
      expect(api.isDragging.value).toBe(false);
      expect(document.body.style.userSelect).toBe('');
      firePointer(window, 'pointermove', { clientX: 20 });
      expect(rail.scrollLeft).toBe(50);
    }
    w.unmount();
  });

  it('끝에서 1px 남은 aria-disabled 상태에서는 이동 버튼이 스크롤하지 않는다', () => {
    const { w, api } = mountHarness();
    const rail = w.get('.rail').element;
    mockMetrics(rail, { clientWidth: 300, scrollWidth: 1000, scrollLeft: 1 });
    api.scrollByStep(-1);
    expect(rail.scrollLeft).toBe(1);
    rail.scrollLeft = 699;
    api.scrollByStep(1);
    expect(rail.scrollLeft).toBe(699);
    w.unmount();
  });

  it('포인터로 생긴 focusin은 자동 스크롤을 건너뛰어 pointerdown→focusin→move 드래그가 튀지 않는다', () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: true });
    const { w, api, onLinkClick, railEl } = mountHarness();
    const second = w.findAll('a.ticket')[1].element;

    mockMetrics(railEl, { clientWidth: 500, scrollWidth: 1200, scrollLeft: 0 });
    railEl.style.setProperty('--rail-pad', '14px');
    api.update();

    railEl.getBoundingClientRect = () => ({ left: 100, right: 600, width: 500, top: 0, bottom: 200, height: 200 });
    second.getBoundingClientRect = () => ({ left: 550, right: 850, width: 300, top: 0, bottom: 200, height: 200 });

    // 일부 가려진 카드를 눌러 드래그: pointerdown → focusin → 8px 이동
    firePointer(second, 'pointerdown', { clientX: 500 });
    second.dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
    expect(railEl.scrollLeft).toBe(0);

    firePointer(window, 'pointermove', { clientX: 492 });
    expect(api.isDragging.value).toBe(true);
    expect(railEl.scrollLeft).toBe(8);

    firePointer(window, 'pointerup', { clientX: 492 });
    expect(api.isDragging.value).toBe(false);

    // 짧은 클릭(이동 없음)에서도 포인터 focusin으로 카드가 튀지 않고 클릭이 통과한다
    railEl.scrollLeft = 0;
    firePointer(second, 'pointerdown', { clientX: 500 });
    second.dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
    expect(railEl.scrollLeft).toBe(0);
    firePointer(window, 'pointerup', { clientX: 500 });
    second.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }));
    expect(onLinkClick).toHaveBeenCalledTimes(1);

    // 이어지는 키보드 초점에서는 다시 자동 스크롤이 동작한다
    window.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', bubbles: true }));
    second.dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
    expect(railEl.scrollLeft).toBe(850 - (600 - 14));

    w.unmount();
  });
});

describe('HomeView 예시 계획 가로 드래그', () => {
  const originalMatchMedia = window.matchMedia;
  const originalIO = globalThis.IntersectionObserver;

  beforeEach(() => {
    vi.clearAllMocks();
    regionsApi.sidos.mockResolvedValue([{ sidoCode: 39, sidoName: '제주' }]);
    regionsApi.popular.mockRejectedValue(new Error('offline'));
    plansApi.publicList.mockResolvedValue({ items: [] });
  });

  afterEach(() => {
    window.matchMedia = originalMatchMedia;
    globalThis.IntersectionObserver = originalIO;
    vi.restoreAllMocks();
  });

  it('폴백 공개 계획 조회는 12건을 요청한다', async () => {
    plansApi.showcase.mockResolvedValue({ featured: [], popular: [] });
    await mountHome();
    expect(plansApi.publicList).toHaveBeenCalledWith({ page: 1, size: 12, sort: 'views' });
  });

  it('카드가 3장 이하이면 가로 레일·버튼·스크롤 커서를 붙이지 않고 기존 간격 클래스를 유지한다', async () => {
    plansApi.showcase.mockResolvedValue({ featured: makePlans(3), popular: [] });
    const { w } = await mountHome();

    const board = w.get('.plans-board');
    const tickets = w.get('.tickets');
    expect(board.classes()).not.toContain('plans-board--rail');
    expect(tickets.classes()).not.toContain('tickets--rail');
    expect(tickets.classes()).not.toContain('is-scrollable');
    expect(w.find('.rail-controls').exists()).toBe(false);

    // 폴백(탭 없음) 3장 이하에서도 기존 그리드 간격 구조 유지
    plansApi.showcase.mockResolvedValue({ featured: [], popular: [] });
    plansApi.publicList.mockResolvedValue({ items: makePlans(2, 50) });
    const { w: fallbackW } = await mountHome();
    expect(fallbackW.get('.plans-board').classes()).not.toContain('plans-board--rail');
    expect(fallbackW.get('h3.recent-plans').text()).toBe('최근 인기 계획');
    expect(fallbackW.find('.rail-controls').exists()).toBe(false);
  });

  it('카드가 4장 이상이고 넘치면 활성 tabpanel 안에 이전/다음 버튼이 나타나고 끝에서 disabled 된다', async () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: true });
    plansApi.showcase.mockResolvedValue({
      featured: makePlans(6, 1),
      popular: makePlans(5, 101),
    });
    const { w } = await mountHome();

    const board = w.get('.plans-board');
    const tickets = w.get('.tickets');
    expect(board.classes()).toContain('plans-board--rail');
    expect(tickets.classes()).toContain('tickets--rail');

    // jsdom 기본 크기는 0이므로 넘치는 레이아웃을 시뮬레이션한다.
    mockMetrics(tickets.element, { clientWidth: 1000, scrollWidth: 2000, scrollLeft: 0 });
    window.dispatchEvent(new Event('resize'));
    await nextTick();

    expect(tickets.classes()).toContain('is-scrollable');
    const activePanel = w.get('#showcase-panel-featured[role="tabpanel"]');
    const prevBtn = activePanel.get('button[aria-label="이전 여행 계획 보기"]');
    const nextBtn = activePanel.get('button[aria-label="다음 여행 계획 보기"]');
    expect(activePanel.element.contains(tickets.element)).toBe(true);
    expect(prevBtn.attributes('aria-disabled')).toBe('true');
    expect(nextBtn.attributes('aria-disabled')).toBe('false');

    // 다음 버튼 클릭 → 앞으로 이동하며 이전 버튼 활성화
    await nextBtn.trigger('click');
    expect(tickets.element.scrollLeft).toBe(800);
    expect(prevBtn.attributes('aria-disabled')).toBe('false');
    expect(nextBtn.attributes('aria-disabled')).toBe('false');

    // 한 번 더 클릭 → 끝(1000)에 도달하며 다음 버튼 disabled
    await nextBtn.trigger('click');
    expect(tickets.element.scrollLeft).toBe(1000);
    expect(nextBtn.attributes('aria-disabled')).toBe('true');
    // 끝에 닿아도 버튼의 키보드 초점은 풀리지 않는다
    expect(nextBtn.element.disabled).toBe(false);

    // 이전 버튼 클릭 → 뒤로 이동
    await prevBtn.trigger('click');
    expect(tickets.element.scrollLeft).toBe(200);

    // 탭을 바꾸면 처음 위치(0)로 돌아가고 새 활성 tabpanel 안에 버튼이 배치된다
    await w.get('#showcase-popular').trigger('click');
    await nextTick();
    const popularTickets = w.get('.tickets');
    expect(popularTickets.element.scrollLeft).toBe(0);
    mockMetrics(popularTickets.element, { clientWidth: 1000, scrollWidth: 1800, scrollLeft: 0 });
    window.dispatchEvent(new Event('resize'));
    await nextTick();
    expect(w.get('#showcase-panel-popular[role="tabpanel"]').find('.rail-controls').exists()).toBe(true);
  });

  it('폴백(탭 없음) 목록도 4장 이상이고 넘치면 이동 버튼과 가로 레일이 동작한다', async () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: true });
    plansApi.showcase.mockResolvedValue({ featured: [], popular: [] });
    plansApi.publicList.mockResolvedValue({ items: makePlans(6, 201) });
    const { w } = await mountHome();

    expect(w.find('[role="tablist"]').exists()).toBe(false);
    expect(w.find('[role="tabpanel"]').exists()).toBe(false);
    expect(w.get('h3.recent-plans').text()).toBe('최근 인기 계획');
    expect(w.get('.plans-board').classes()).toContain('plans-board--rail');

    const tickets = w.get('.tickets');
    expect(tickets.classes()).toContain('tickets--rail');
    mockMetrics(tickets.element, { clientWidth: 900, scrollWidth: 1800, scrollLeft: 0 });
    window.dispatchEvent(new Event('resize'));
    await nextTick();

    const prevBtn = w.get('button[aria-label="이전 여행 계획 보기"]');
    const nextBtn = w.get('button[aria-label="다음 여행 계획 보기"]');
    expect(prevBtn.attributes('aria-disabled')).toBe('true');
    expect(nextBtn.attributes('aria-disabled')).toBe('false');

    await nextBtn.trigger('click');
    expect(tickets.element.scrollLeft).toBe(720);
    expect(prevBtn.attributes('aria-disabled')).toBe('false');
  });

  it('드래그 후 이어지는 클릭은 카드 링크 이동을 막는다', async () => {
    window.matchMedia = vi.fn().mockReturnValue({ matches: true });
    plansApi.showcase.mockResolvedValue({ featured: makePlans(6, 1), popular: [] });
    const { w, router } = await mountHome();
    const push = vi.spyOn(router, 'push');

    const ticketsEl = w.get('.tickets').element;
    mockMetrics(ticketsEl, { clientWidth: 1000, scrollWidth: 2000, scrollLeft: 0 });
    window.dispatchEvent(new Event('resize'));
    await nextTick();

    const firstCard = w.get('a.ticket').element;
    firePointer(firstCard, 'pointerdown', { clientX: 600 });
    firePointer(window, 'pointermove', { clientX: 520 });
    firePointer(window, 'pointerup', { clientX: 520 });
    firstCard.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true }));
    await flushPromises();

    expect(ticketsEl.scrollLeft).toBe(80);
    expect(push).not.toHaveBeenCalled();
  });

  it('가로 레일에서는 오른쪽 밖 개별 카드에 v-reveal을 걸지 않고 레일 진입 시 한 번에 노출한다', async () => {
    window.matchMedia = vi.fn().mockImplementation((q) => ({
      matches: q === '(prefers-reduced-motion: no-preference)',
    }));
    const observed = [];
    let callback;
    globalThis.IntersectionObserver = class {
      constructor(cb) { callback = cb; }
      observe(el) { observed.push(el); }
      unobserve() {}
      disconnect() {}
    };

    plansApi.showcase.mockResolvedValue({ featured: makePlans(8, 1), popular: [] });
    const { w } = await mountHome();

    const ticketsEl = w.get('.tickets').element;
    const cards = w.findAll('a.ticket');
    expect(ticketsEl.classList.contains('is-reveal-armed')).toBe(true);
    expect(cards.every((c) => !c.element.classList.contains('is-reveal-armed'))).toBe(true);

    // 레일이 뷰포트에 진입하면 한 번에 revealed 처리된다
    callback([{ isIntersecting: true, intersectionRatio: 0.3, target: ticketsEl }], { unobserve() {} });
    expect(ticketsEl.classList.contains('is-revealed')).toBe(true);
  });
});
