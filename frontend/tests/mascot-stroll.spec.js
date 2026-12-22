import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import MascotStroll from '@/components/common/MascotStroll.vue';
import MascotDog from '@/components/common/MascotDog.vue';
import AppFooter from '@/components/layout/AppFooter.vue';
import { MASCOT_REST_KEY, applyMascotRest, useMascotMotion } from '@/composables/useMascotMotion';

let width = 600;
let resizers = [];
let observers = [];
const wrappers = [];

class FakeResizeObserver {
  constructor(cb) { this.cb = cb; this.disconnect = vi.fn(); resizers.push(this); }

  observe() {}
}
class FakeIntersectionObserver {
  constructor(cb) { this.cb = cb; this.disconnect = vi.fn(); observers.push(this); }

  observe() {}
}

async function stroll(props = {}) {
  const w = mount(MascotStroll, { props: { page: 'plans', lines: ['첫 말', '둘째 말'], ...props } });
  wrappers.push(w);
  await nextTick();
  return w;
}
// 새 포즈 그림과 무관하게 넘긴 값을 본다
const pose = (w) => w.getComponent(MascotDog).props('pose');
const tick = async (ms) => { await vi.advanceTimersByTimeAsync(ms); };
const offset = (w) => Number(/translateX\((.+)px\)/.exec(w.get('.walker').element.style.transform)[1]);

describe('산책하는 뭉치', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.spyOn(console, 'warn').mockImplementation(() => {}); // 옛 MascotDog 의 pose validator 경고
    width = 600;
    resizers = [];
    observers = [];
    vi.stubGlobal('ResizeObserver', FakeResizeObserver);
    vi.stubGlobal('IntersectionObserver', FakeIntersectionObserver);
    vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockImplementation(() => width);
    localStorage.clear();
    applyMascotRest();
  });
  afterEach(() => {
    wrappers.splice(0).forEach((w) => w.unmount());
    vi.useRealTimers();
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
    Reflect.deleteProperty(document, 'hidden');
  });

  it('남는 너비가 140px 미만이면 숨고, 넓어지면 나타난다', async () => {
    width = 139;
    const w = await stroll();
    expect(w.find('button').exists()).toBe(false);
    expect(vi.getTimerCount()).toBe(0);

    width = 140;
    resizers[0].cb();
    await nextTick();
    expect(w.get('button').attributes('aria-label')).toBe('뭉치 쓰다듬기');
  });

  it('걷다가 멈춰 앉고, 돌아서 반대로 걸을 때 좌우를 뒤집는다', async () => {
    const w = await stroll();
    await tick(500);
    expect(pose(w)).toBe('walk');
    expect(offset(w)).toBe(600 - 64);
    expect(w.get('.face').element.style.transform).toBe('none');

    await tick(30000);
    let seen = false;
    for (let i = 0; i < 100 && !seen; i += 1) {
      await tick(500);
      seen = w.get('.face').element.style.transform === 'scaleX(-1)';
    }
    expect(seen).toBe(true);
    expect(pose(w)).toBe('walk');
  });

  it('누르면 폴짝 뛰고 화면별 말을 순서대로 한다', async () => {
    const w = await stroll();
    await w.get('button').trigger('click');
    expect(pose(w)).toBe('jump');
    expect(w.get('.bubble').text()).toBe('첫 말');
    expect(w.get('.bubble').attributes('aria-hidden')).toBe('true');

    await tick(1600);
    expect(pose(w)).not.toBe('jump');
    expect(w.find('.bubble').exists()).toBe(false);
    await w.get('button').trigger('click');
    expect(w.get('.bubble').text()).toBe('둘째 말');
  });

  it('쉬게 하면 저장하고 그 자리에서 자며, 다시 놀면 걷는다', async () => {
    const w = await stroll();
    await tick(2400); // 2초쯤 걷는다
    useMascotMotion().setRest(true);
    await nextTick();

    expect(localStorage.getItem(MASCOT_REST_KEY)).toBe('1');
    expect(document.documentElement.dataset.mascotRest).toBe('1');
    expect(pose(w)).toBe('sleep');
    const stopped = offset(w);
    expect(stopped).toBeLessThan(600 - 64);
    expect(vi.getTimerCount()).toBe(0);
    await tick(20000);
    expect(offset(w)).toBe(stopped);

    useMascotMotion().setRest(false);
    await tick(500);
    expect(document.documentElement.dataset.mascotRest).toBeUndefined();
    expect(pose(w)).toBe('walk');
  });

  it('저장해 둔 쉬기 설정을 앱 시작 때 적용한다', async () => {
    localStorage.setItem(MASCOT_REST_KEY, '1');
    applyMascotRest();
    expect(document.documentElement.dataset.mascotRest).toBe('1');
    const w = await stroll();
    expect(pose(w)).toBe('sleep');
    expect(vi.getTimerCount()).toBe(0);
  });

  it('저장소를 읽고 쓸 수 없어도 동작한다', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('blocked'); });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('blocked'); });
    expect(() => applyMascotRest()).not.toThrow();
    expect(() => useMascotMotion().setRest(true)).not.toThrow();
    expect(document.documentElement.dataset.mascotRest).toBe('1');
    useMascotMotion().setRest(false);
  });

  it('푸터 버튼으로 쉬게 하기를 전환한다', async () => {
    const w = mount(AppFooter, { global: { stubs: { RouterLink: true } } });
    wrappers.push(w);
    const button = w.get('.mascot-rest');
    expect(button.text()).toBe('뭉치 쉬게 하기');
    await button.trigger('click');
    expect(button.text()).toBe('뭉치 다시 놀기');
    expect(localStorage.getItem(MASCOT_REST_KEY)).toBe('1');
    await button.trigger('click');
    expect(button.text()).toBe('뭉치 쉬게 하기');
  });

  it('화면 밖이거나 탭이 숨으면 타이머를 멈춘다', async () => {
    await stroll();
    observers[0].cb([{ isIntersecting: false }]);
    await nextTick();
    expect(vi.getTimerCount()).toBe(0);
    observers[0].cb([{ isIntersecting: true }]);
    await nextTick();
    expect(vi.getTimerCount()).toBe(1);

    Object.defineProperty(document, 'hidden', { configurable: true, get: () => true });
    document.dispatchEvent(new Event('visibilitychange'));
    await nextTick();
    expect(vi.getTimerCount()).toBe(0);
  });

  it('unmount 뒤에는 타이머와 관찰자가 남지 않는다', async () => {
    const w = await stroll();
    await tick(500);
    await w.get('button').trigger('click');
    w.unmount();
    wrappers.length = 0;
    expect(vi.getTimerCount()).toBe(0);
    expect(resizers[0].disconnect).toHaveBeenCalled();
    expect(observers[0].disconnect).toHaveBeenCalled();
  });
});
