import { beforeEach, describe, expect, it } from 'vitest';
import { defineComponent, h, nextTick, ref } from 'vue';
import { mount } from '@vue/test-utils';
import { clampToViewport, fitsInViewport, keepInViewport, placeNear } from '@/utils/clampToViewport';
import { useDraggable } from '@/composables/useDraggable';

describe('clampToViewport', () => {
  const vp = { vw: 1000, vh: 700, margin: 10, top: 80 };

  it('화면 안이면 그대로 둔다', () => {
    expect(clampToViewport({ x: 100, y: 200, w: 300, h: 200 }, vp)).toEqual({ x: 100, y: 200 });
  });
  it('오른쪽·아래로 넘치면 안으로 당긴다', () => {
    expect(clampToViewport({ x: 900, y: 650, w: 300, h: 200 }, vp)).toEqual({ x: 690, y: 490 });
  });
  it('왼쪽·위로 넘치면 여백(헤더 높이)까지 밀어 넣는다', () => {
    expect(clampToViewport({ x: -50, y: 0, w: 300, h: 200 }, vp)).toEqual({ x: 10, y: 80 });
  });
  it('화면보다 크면 위·왼쪽 기준으로 맞춘다', () => {
    expect(clampToViewport({ x: 500, y: 500, w: 2000, h: 2000 }, vp)).toEqual({ x: 10, y: 80 });
  });
  it('fitsInViewport', () => {
    expect(fitsInViewport({ x: 20, y: 90, w: 100, h: 100 }, vp)).toBe(true);
    expect(fitsInViewport({ x: 20, y: 650, w: 100, h: 100 }, vp)).toBe(false);
  });
});

describe('useDraggable', () => {
  const KEY = 'test.dragPos';
  beforeEach(() => {
    localStorage.clear();
    window.innerWidth = 1000;
    window.innerHeight = 700;
  });

  function setup() {
    let api;
    const Comp = defineComponent({
      setup() {
        const el = ref(null);
        api = useDraggable(el, { storageKey: KEY, top: 60, margin: 8 });
        return () => h('div', { ref: el, class: 'panel', style: api.style.value }, [
          h('header', { class: 'head', onPointerdown: api.onPointerDown }, [h('button', { class: 'btn' }, 'x'), h('span', { class: 'title' }, '제목')]),
        ]);
      },
    });
    const wrapper = mount(Comp, { attachTo: document.body });
    const panel = wrapper.get('.panel').element;
    Object.defineProperty(panel, 'offsetWidth', { value: 300, configurable: true });
    Object.defineProperty(panel, 'offsetHeight', { value: 200, configurable: true });
    panel.getBoundingClientRect = () => ({ left: 600, top: 100, right: 900, bottom: 300, width: 300, height: 200 });
    return { wrapper, api: () => api };
  }
  const ev = (type, x, y, extra = {}) => Object.assign(new MouseEvent(type, { clientX: x, clientY: y, button: 0, bubbles: true }), { pointerId: 1 }, extra);

  it('제목 줄을 끌면 위치가 바뀌고 localStorage 에 기억한다', async () => {
    const { wrapper, api } = setup();
    wrapper.get('.title').element.dispatchEvent(ev('pointerdown', 650, 110));
    expect(api().dragging.value).toBe(true);
    window.dispatchEvent(ev('pointermove', 550, 160));
    window.dispatchEvent(ev('pointerup', 550, 160));
    await nextTick();
    expect(api().pos.value).toEqual({ x: 500, y: 150 });
    expect(JSON.parse(localStorage.getItem(KEY))).toEqual({ x: 500, y: 150 });
    expect(wrapper.get('.panel').attributes('style')).toMatch(/500px/);
    wrapper.unmount();
  });

  it('화면 밖으로 끌어도 안쪽에 머문다', async () => {
    const { wrapper, api } = setup();
    wrapper.get('.title').element.dispatchEvent(ev('pointerdown', 650, 110));
    window.dispatchEvent(ev('pointermove', 5000, 5000));
    window.dispatchEvent(ev('pointerup', 5000, 5000));
    expect(api().pos.value).toEqual({ x: 692, y: 492 });
    wrapper.get('.title').element.dispatchEvent(ev('pointerdown', 0, 0));
    window.dispatchEvent(ev('pointermove', -9000, -9000));
    window.dispatchEvent(ev('pointerup', -9000, -9000));
    expect(api().pos.value).toEqual({ x: 8, y: 60 });
    wrapper.unmount();
  });

  it('머리 안의 버튼을 누르는 건 끌기가 아니다', () => {
    const { wrapper, api } = setup();
    wrapper.get('.btn').element.dispatchEvent(ev('pointerdown', 650, 110));
    expect(api().dragging.value).toBe(false);
    wrapper.unmount();
  });

  it('창이 작아지면 저장된 위치를 다시 안으로 맞춘다', async () => {
    localStorage.setItem(KEY, JSON.stringify({ x: 650, y: 450 }));
    const { wrapper, api } = setup();
    window.innerWidth = 700;
    window.innerHeight = 400;
    window.dispatchEvent(new Event('resize'));
    await nextTick();
    expect(api().pos.value).toEqual({ x: 392, y: 192 });
    wrapper.unmount();
  });
});

describe('placeNear (코치마크 자리 고르기)', () => {
  const vp = { vw: 1200, vh: 800, margin: 12, top: 84, bottom: 20 };
  const size = { w: 260, h: 150 };

  it('오른쪽에 자리가 있으면 오른쪽', () => {
    const p = placeNear({ left: 100, right: 440, top: 100, bottom: 140 }, size, vp);
    expect(p.side).toBe('right');
    expect(p.x).toBe(452);
  });
  it('오른쪽이 모자라면 왼쪽', () => {
    const p = placeNear({ left: 800, right: 1150, top: 100, bottom: 140 }, size, vp);
    expect(p.side).toBe('left');
    expect(p.x).toBe(800 - 260 - 12);
  });
  it('대상이 화면 맨 아래에 있어도 말풍선이 화면 아래로 나가지 않는다 (작업 표시줄에 가려지던 문제)', () => {
    const p = placeNear({ left: 100, right: 440, top: 760, bottom: 790 }, size, vp);
    expect(p.y + size.h).toBeLessThanOrEqual(800 - 20);
    expect(p.y).toBeGreaterThanOrEqual(84);
  });
  it('말풍선이 아주 커도 왼쪽·위 여백 안쪽에 머문다', () => {
    const p = placeNear({ left: 0, right: 1200, top: 0, bottom: 800 }, { w: 1500, h: 1500 }, vp);
    expect(p.x).toBe(12);
    expect(p.y).toBe(84);
  });
  it('가로로 꽉 찬 대상이면 아래 자리를 쓴다', () => {
    const p = placeNear({ left: 12, right: 1188, top: 100, bottom: 140 }, size, vp);
    expect(p.side).toBe('bottom');
    expect(p.y).toBe(152);
  });
});

describe('keepInViewport (펼쳐지는 메뉴가 화면 밖으로 나갔을 때)', () => {
  beforeEach(() => { window.innerWidth = 1000; window.innerHeight = 700; });
  const make = (rect) => {
    const el = document.createElement('div');
    el.getBoundingClientRect = () => ({ left: rect.x, top: rect.y, right: rect.x + rect.w, bottom: rect.y + rect.h, width: rect.w, height: rect.h });
    return el;
  };
  it('화면 안이면 건드리지 않는다', () => {
    const el = make({ x: 100, y: 100, w: 200, h: 200 });
    expect(keepInViewport(el)).toEqual({ dx: 0, dy: 0 });
    expect(el.style.translate).toBe('');
  });
  it('오른쪽·아래로 나가면 안쪽으로 민다', () => {
    const el = make({ x: 900, y: 600, w: 200, h: 200 });
    expect(keepInViewport(el, { margin: 8 })).toEqual({ dx: -108, dy: -108 });
    expect(el.style.translate).toBe('-108px -108px');
  });
});
