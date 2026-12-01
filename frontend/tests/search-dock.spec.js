import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import SearchDock from '@/components/plan/SearchDock.vue';

const make = (open = true) => {
  const w = mount(SearchDock, {
    props: { modelValue: open, 'onUpdate:modelValue': (v) => w.setProps({ modelValue: v }) },
    slots: { default: '<div class="search-panel">검색</div>' },
    attachTo: document.body,
  });
  return w;
};
const tab = (w) => w.find('.search-tab');
const drag = async (w, dx) => {
  await tab(w).trigger('pointerdown', { clientX: 100, button: 0 });
  await tab(w).trigger('pointermove', { clientX: 100 + dx });
  await tab(w).trigger('pointerup', { clientX: 100 + dx });
};

describe('검색 서랍 (책갈피)', () => {
  it('누르기만 하면 열고 닫는다', async () => {
    const w = make(true);
    await drag(w, 0);
    expect(w.props('modelValue')).toBe(false);
    expect(w.find('.search-dock').classes()).toContain('closed');
    await drag(w, 2); // 4px 이하 움직임은 누르기로 본다
    expect(w.props('modelValue')).toBe(true);
    w.unmount();
  });

  it('왼쪽으로 반 넘게 끌면 닫히고, 조금만 끌면 그대로 열려 있다', async () => {
    const w = make(true);
    await drag(w, -20);            // jsdom 에서 너비 0 → 기준 14px 의 반 넘음
    expect(w.props('modelValue')).toBe(false);
    const w2 = make(true);
    await drag(w2, -5);            // 5px : 반(7px) 안 됨 → 열림 유지
    expect(w2.props('modelValue')).toBe(true);
    w.unmount(); w2.unmount();
  });

  it('키보드 : Enter 토글, ← 닫기, → 열기 · 닫히면 안쪽은 inert', async () => {
    const w = make(true);
    await tab(w).trigger('keydown', { key: 'ArrowLeft' });
    expect(w.props('modelValue')).toBe(false);
    expect(w.find('.search-dock-body').attributes('inert')).toBeDefined();
    await tab(w).trigger('keydown', { key: 'ArrowRight' });
    expect(w.props('modelValue')).toBe(true);
    await tab(w).trigger('keydown', { key: 'Enter' });
    expect(w.props('modelValue')).toBe(false);
    expect(tab(w).attributes('aria-expanded')).toBe('false');
    w.unmount();
  });
});
