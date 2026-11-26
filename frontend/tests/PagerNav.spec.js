import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import PagerNav from '@/components/common/PagerNav.vue';

describe('PagerNav', () => {
  it('페이지가 1개뿐이면 아무것도 그리지 않는다', () => {
    const w = mount(PagerNav, { props: { page: 1, totalPages: 1 } });
    expect(w.find('.pager').exists()).toBe(false);
  });

  it('현재 페이지를 강조하고 번호 버튼을 그린다', () => {
    const w = mount(PagerNav, { props: { page: 2, totalPages: 5 } });
    const nums = w.findAll('button').slice(1, -1);
    expect(nums.map((b) => b.text())).toEqual(['1', '2', '3', '4', '5']);
    expect(w.find('button.on').text()).toBe('2');
  });

  it('번호를 누르면 move 이벤트로 그 페이지를 알린다', async () => {
    const w = mount(PagerNav, { props: { page: 1, totalPages: 3 } });
    await w.findAll('button')[3].trigger('click'); // ‹ 1 2 3 › → 3
    expect(w.emitted('move')[0]).toEqual([3]);
  });

  it('첫 묶음에서는 이전 버튼이, 마지막 묶음에서는 다음 버튼이 비활성', () => {
    const first = mount(PagerNav, { props: { page: 1, totalPages: 25 } });
    expect(first.find('button[aria-label="이전"]').attributes('disabled')).toBeDefined();
    expect(first.find('button[aria-label="다음"]').attributes('disabled')).toBeUndefined();

    const last = mount(PagerNav, { props: { page: 25, totalPages: 25 } });
    expect(last.find('button[aria-label="다음"]').attributes('disabled')).toBeDefined();
  });

  it('11페이지부터는 두 번째 묶음(11~)을 보여 준다', () => {
    const w = mount(PagerNav, { props: { page: 12, totalPages: 25 } });
    expect(w.findAll('button')[1].text()).toBe('11');
  });
});
