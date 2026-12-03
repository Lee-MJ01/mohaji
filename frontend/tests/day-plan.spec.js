import { describe, expect, it } from 'vitest';
import { buildSchedule, fmtHm, parseHm } from '@/utils/schedule';
import { buildPlanBody, fitDayStarts } from '@/utils/plan';

const item = (uid, extra = {}) => ({ uid, attractionNo: 1, contentTypeId: 12, stayMinutes: 60, ...extra });
const blk = (uid, items) => ({ uid, sidoCode: 6, gugunCode: null, items });

describe('Day 별 출발 시각 · 체류 시간 입력', () => {
  const days = [[blk('b1', [item('a', { stayMinutes: 90 }), item('b')])], [blk('b2', [item('c')])]];
  const ctx = { dayStart: '09:00', legMinutes: () => 20 };

  it('Day 출발 시각이 있으면 그 시각에, 없으면 계획의 하루 시작에 시작한다', () => {
    const s = buildSchedule(days, { ...ctx, dayStarts: [null, '10:30'] });
    expect(s.items.a.arrive).toBe(9 * 60);
    expect(s.items.c.arrive).toBe(10 * 60 + 30);
    expect(s.days[1]).toMatchObject({ start: 630, own: true });
    expect(s.days[0].own).toBe(false);
  });

  it('체류 시간만큼 머문 뒤 다음 장소로 간다', () => {
    const s = buildSchedule(days, ctx);
    expect(s.items.a).toMatchObject({ stay: 90, depart: 630 });
    expect(s.items.b.arrive).toBe(630 + 20);
  });

  it('체류 시간 시:분 입력을 읽고 쓴다', () => {
    expect(parseHm('1:30')).toBe(90);
    expect(parseHm('01:05')).toBe(65);
    expect(parseHm('45')).toBe(45);
    expect(parseHm('2시간')).toBe(120);
    expect(parseHm('1시간 15분')).toBe(75);
    expect(parseHm('30분')).toBe(30);
    expect(parseHm('24:00')).toBe(1440);
    expect(parseHm('25:00')).toBeNull();
    expect(parseHm('1:75')).toBeNull();
    expect(parseHm('abc')).toBeNull();
    expect(parseHm('')).toBeNull();
    expect(fmtHm(90)).toBe('1:30');
    expect(fmtHm(5)).toBe('0:05');
    expect(fmtHm(0)).toBe('0:00');
    expect(fmtHm(null)).toBe('');
  });

  it('직접 정한 출발이 교통편 출발보다 늦으면 놓친다고 알린다', () => {
    const d2 = [[blk('x', [item('x1')])], [blk('y', [item('y1')])]];
    const links = [[{ prev: null }], [{ prev: d2[0][0], same: false }]];
    const transits = { y: { mode: 'TRAIN', depTime: '08:00', arrTime: '10:00' } };
    const s = buildSchedule(d2, { ...ctx, links, transits, dayStarts: [null, '09:00'] });
    expect(s.blocks.y.miss).toBe(9 * 60 - (8 * 60 - 15));
  });

  it('저장 본문에 Day 출발 시각이 실리고, Day 수에 맞춘다', () => {
    const body = buildPlanBody({ title: 't', startDate: '2026-12-10', endDate: '2026-12-11', days, transits: {}, dayStarts: ['08:00'] });
    expect(body.dayStarts).toEqual(['08:00', null]);
    expect(body.items[0]).not.toHaveProperty('freeMinutes');
    expect(fitDayStarts(['08:00', null, '07:00'], 2)).toEqual(['08:00', null]);
    expect(fitDayStarts(undefined, 2)).toEqual([null, null]);
  });
});
