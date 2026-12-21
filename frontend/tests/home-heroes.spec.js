import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { createRouter, createMemoryHistory } from 'vue-router';

vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(), popular: vi.fn() } }));
vi.mock('@/api/plans', () => ({ plansApi: { publicList: vi.fn(), showcase: vi.fn() } }));

import { regionsApi } from '@/api/regions';
import { plansApi } from '@/api/plans';
import { useToastStore } from '@/stores/toast';
import { shortSidoName } from '@/composables/useStartPlan';
import HeroB from '@/components/home/HeroB.vue';
import HomeView from '@/views/HomeView.vue';

const stub = { template: '<div />' };
function makeRouter() {
  const routes = ['/', '/taste', '/ai', '/rooms', '/attractions', '/plans/:id']
    .map((path) => ({ path, component: stub }));
  routes.push({ path: '/plans/new', name: 'plan-new', component: stub });
  return createRouter({ history: createMemoryHistory(), routes });
}

const SAMPLE_SIDOS = [
  { sidoCode: 1, sidoName: '서울특별시' },
  { sidoCode: 36, sidoName: '경상남도' },
  { sidoCode: 39, sidoName: '제주특별자치도' },
];

function accessibleName(el) {
  const ariaLabel = el.getAttribute?.('aria-label');
  if (ariaLabel) return ariaLabel.trim();
  const parts = [];
  for (const node of el.childNodes) {
    if (node.nodeType === 3) {
      parts.push(node.textContent || '');
    } else if (node.nodeType === 1 && node.getAttribute('aria-hidden') !== 'true') {
      if (node.tagName === 'IMG') parts.push(node.getAttribute('alt') || '');
      else parts.push(accessibleName(node));
    }
  }
  return parts.join(' ').replace(/\s+/g, ' ').trim();
}

function findByRoleAndName(wrapper, role, pattern) {
  const selector = role === 'link'
    ? 'a[href], [role="link"]'
    : 'button, [role="button"]';
  return wrapper.findAll(selector).find((el) => {
    const name = accessibleName(el.element);
    return pattern instanceof RegExp ? pattern.test(name) : name === pattern;
  });
}

async function mountComp(comp, path = '/') {
  const pinia = createPinia();
  setActivePinia(pinia);
  const router = makeRouter();
  await router.push(path);
  await router.isReady();
  const w = mount(comp, { global: { plugins: [pinia, router] } });
  await flushPromises();
  return { w, router, toast: useToastStore() };
}

describe('shortSidoName', () => {
  it('시·도 정식 명칭을 짧은 이름으로 줄인다', () => {
    expect(shortSidoName({ sidoCode: 1, sidoName: '서울특별시' })).toBe('서울');
    expect(shortSidoName({ sidoCode: 36, sidoName: '경상남도' })).toBe('경남');
    expect(shortSidoName({ sidoCode: 39, sidoName: '제주특별자치도' })).toBe('제주');
  });
});

describe('HeroB', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    regionsApi.sidos.mockResolvedValue(SAMPLE_SIDOS);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('기본 날짜는 오늘+7일·+9일이고 계획 시작 폼 검증·이동이 동작한다', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 21, 12, 0, 0));

    const { w, router, toast } = await mountComp(HeroB);
    const push = vi.spyOn(router, 'push');
    const select = w.get('select[name="region"]');
    expect(select.attributes('aria-label')).toBe('지역');
    expect(w.text()).toContain('지역은 나중에 골라도 돼요!');
    expect(w.text()).not.toContain('빈 칸으로 열어도 괜찮아요!');

    const [startInput, endInput] = w.findAll('input[type="date"]');
    expect(w.text()).toContain('출발');
    expect(w.text()).toContain('도착');
    expect(startInput.element.value).toBe('2026-12-28');
    expect(endInput.element.value).toBe('2026-12-30');
    expect(endInput.attributes('min')).toBe('2026-12-28');

    // 지역 미선택 + 기본 날짜 그대로 제출하면 sido 없이 이동
    await w.get('form').trigger('submit');
    expect(push).toHaveBeenCalledWith({
      name: 'plan-new',
      query: { start: '2026-12-28', end: '2026-12-30' },
    });

    // 지역 선택 후 제출하면 sido 포함
    push.mockClear();
    await select.setValue('39');
    await w.get('form').trigger('submit');
    expect(push).toHaveBeenCalledWith({
      name: 'plan-new',
      query: { sido: 39, start: '2026-12-28', end: '2026-12-30' },
    });

    // 출발일 또는 도착일을 비우면 이동하지 않고 토스트
    push.mockClear();
    await startInput.setValue('');
    await w.get('form').trigger('submit');
    expect(push).not.toHaveBeenCalled();
    expect(toast.items.at(-1)?.message).toContain('여행 날짜를 골라 주세요');

    await startInput.setValue('2026-12-28');
    await endInput.setValue('');
    await w.get('form').trigger('submit');
    expect(push).not.toHaveBeenCalled();
    expect(toast.items.at(-1)?.message).toContain('여행 날짜를 골라 주세요');

    // 날짜가 거꾸로면 이동하지 않고 토스트
    await startInput.setValue('2026-12-30');
    await endInput.setValue('2026-12-28');
    await w.get('form').trigger('submit');
    expect(push).not.toHaveBeenCalled();
    expect(toast.items.at(-1)?.message).toContain('도착일은 출발일보다 빠를 수 없어요');
  });

  it('시작 방법 링크 3개를 역할·접근 가능한 이름으로 제공하고 시·도 띠를 보여 준다', async () => {
    const { w } = await mountComp(HeroB);
    const expectedLinks = [
      { name: /취향 게임/, href: '/taste' },
      { name: /AI에게 묻기/, href: '/ai?mode=form' },
      { name: /친구와 여행방/, href: '/rooms' },
    ];
    for (const { name, href } of expectedLinks) {
      const link = findByRoleAndName(w, 'link', name);
      expect(link).toBeTruthy();
      expect(link.attributes('href')).toBe(href);
    }

    const marquee = w.get('.marquee');
    expect(marquee.text()).toContain('서울');
    expect(marquee.text()).toContain('경남');
    expect(marquee.text()).not.toContain('서울특별시');
  });

  it('시·도 띠 멈추기/다시 흐르기 토글 버튼이 aria-pressed와 정지 상태를 전환한다', async () => {
    const { w } = await mountComp(HeroB);
    const marquee = w.get('.marquee');
    const viewport = w.get('.marquee-viewport');
    expect(viewport.attributes('aria-hidden')).toBe('true');

    const toggle = findByRoleAndName(w, 'button', '띠 멈추기');
    expect(toggle).toBeTruthy();
    expect(toggle.attributes('type')).toBe('button');
    expect(toggle.attributes('aria-pressed')).toBe('false');
    expect(toggle.element.closest('[aria-hidden="true"]')).toBeNull();
    expect(marquee.classes()).not.toContain('paused');

    await toggle.trigger('click');
    expect(toggle.attributes('aria-pressed')).toBe('true');
    expect(accessibleName(toggle.element)).toBe('다시 흐르기');
    expect(marquee.classes()).toContain('paused');

    await toggle.trigger('click');
    expect(toggle.attributes('aria-pressed')).toBe('false');
    expect(accessibleName(toggle.element)).toBe('띠 멈추기');
    expect(marquee.classes()).not.toContain('paused');
  });

  it('카드별 고정 이미지 3장을 장식 속성과 함께 그린다', async () => {
    const { w } = await mountComp(HeroB);
    const imgs = w.findAll('.polaroid-card .frame img');
    expect(imgs).toHaveLength(3);
    expect(imgs[0].attributes('src')).toContain('start-taste');
    expect(imgs[1].attributes('src')).toContain('start-ai');
    expect(imgs[2].attributes('src')).toContain('start-room');
    for (const img of imgs) {
      expect(img.attributes('alt')).toBe('');
      expect(img.attributes('width')).toBeTruthy();
      expect(img.attributes('height')).toBeTruthy();
      expect(img.attributes('loading')).toBe('eager');
    }
    expect(w.find('.noimg').exists()).toBe(false);
  });
});

describe('HomeView 히어로 확정', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    regionsApi.sidos.mockResolvedValue(SAMPLE_SIDOS);
    regionsApi.popular.mockRejectedValue(new Error('x'));
    plansApi.showcase.mockResolvedValue({ featured: [], popular: [] });
    plansApi.publicList.mockResolvedValue({ items: [] });
  });

  it('항상 HeroB를 그리고 시·도 목록을 중복 호출하지 않는다', async () => {
    const { w } = await mountComp(HomeView, '/');
    expect(w.find('.hero-b-wrap').exists()).toBe(true);
    expect(w.find('.pick-start').exists()).toBe(false);
    expect(regionsApi.sidos).toHaveBeenCalledTimes(1);
    expect(w.get('.marquee').text()).toContain('제주');
  });
});
