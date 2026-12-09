import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { describe, expect, it } from 'vitest';
import PlanTimeline from '@/components/plan/PlanTimeline.vue';

const spot = (uid, title) => ({ uid, title, attractionNo: 1, areaCode: 6, siGunGuCode: null, latitude: 35.1, longitude: 129.0 });

function makeProps(dayCount = 3) {
  const days = Array.from({ length: dayCount }, (_, d) => [
    { uid: `b${d}`, sidoCode: 6, gugunCode: null, name: '부산', mode: null, items: d === 0 ? [spot('i1', '해운대해수욕장')] : [] },
  ]);
  const links = days.map((bs) => bs.map(() => ({ prev: null, same: false })));
  const schedule = {
    items: { i1: { arrive: 720, depart: 810, stay: 90, wait: 0, fixed: false, late: 0, night: false } },
    blocks: {},
    days: Array.from({ length: dayCount }, () => ({ start: 540 })),
  };
  const labels = Array.from({ length: dayCount }, (_, d) => `12.${20 + d}`);
  return { days, schedule, links, labels };
}

describe('PlanTimeline — 머리글·끌기·가로 스크롤', () => {
  it('Day·날짜는 한 줄(.tl-head-row)에, 숙소 출발 시각(.tl-start)은 .tl-head 안에 둔다', () => {
    const w = mount(PlanTimeline, { props: makeProps(2) });
    const heads = w.findAll('.tl-head');
    expect(heads).toHaveLength(2);
    expect(heads[0].find('.tl-head-row').text()).toContain('Day 1');
    expect(heads[0].find('.tl-head-row').text()).toContain('12.20');
    expect(heads[0].find('.tl-start input[type="time"]').exists()).toBe(true);
    expect(w.find('.tl-body .tl-start').exists()).toBe(false);
  });

  it('장소 칸 끌기(도착 시각 고정)와 아래 끝 끌기(체류 시간)가 그대로 동작한다', async () => {
    const w = mount(PlanTimeline, { props: makeProps(1) });
    const box = w.get('.tl-box.place');
    await box.trigger('pointerdown', { button: 0, clientY: 100 });
    window.dispatchEvent(new MouseEvent('pointermove', { clientY: 133 })); // +33px / 1.1 = +30분
    window.dispatchEvent(new MouseEvent('pointerup'));
    expect(w.emitted('update')?.[0]).toEqual(['i1', { visitTime: '12:30' }]);

    await box.get('.tl-grip').trigger('pointerdown', { button: 0, clientY: 200 });
    window.dispatchEvent(new MouseEvent('pointermove', { clientY: 222 })); // +22px / 1.1 = +20분
    window.dispatchEvent(new MouseEvent('pointerup'));
    expect(w.emitted('update')?.[1]).toEqual(['i1', { stayMinutes: 110 }]);
  });

  it('패널 폭보다 Day 열이 넓으면 가로 스크롤 안내와 좌우 이동 버튼이 나타난다', async () => {
    const scroller = document.createElement('div');
    scroller.className = 'planner-side';
    Object.defineProperty(scroller, 'clientWidth', { value: 420, configurable: true });
    Object.defineProperty(scroller, 'scrollWidth', { value: 600, configurable: true });
    let left = 0;
    Object.defineProperty(scroller, 'scrollLeft', {
      get: () => left,
      set: (v) => { left = Math.max(0, Math.min(180, v)); },
      configurable: true,
    });
    document.body.appendChild(scroller);

    const w = mount(PlanTimeline, { props: makeProps(3), attachTo: scroller });
    await nextTick();
    await nextTick();
    const hint = w.find('.tl-scroll-hint');
    expect(hint.exists()).toBe(true);
    const [prevBtn, nextBtn] = hint.findAll('button');
    expect(prevBtn.attributes('disabled')).toBeDefined();
    expect(nextBtn.attributes('disabled')).toBeUndefined();

    await nextBtn.trigger('click');
    expect(left).toBe(170);
    expect(prevBtn.attributes('disabled')).toBeUndefined();

    w.unmount();
    scroller.remove();
  });
});
