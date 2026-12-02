import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h } from 'vue';
import { mount } from '@vue/test-utils';
import { buildSchedule, minOn } from '@/utils/schedule';
import { newBlock } from '@/utils/plan';
import { transitStaleReason } from '@/utils/transit';

vi.mock('@/api/routes', () => ({ routesApi: { legs: vi.fn() } }));
const { routesApi } = await import('@/api/routes');
const { useRouteLegs, RETRY_MS, MAX_RETRY } = await import('@/composables/useRouteLegs');

const SEOUL = { areaCode: 1, sidoName: '서울' };
const BUSAN = { areaCode: 6, sidoName: '부산' };
const place = (uid, type = 12) => ({ uid, contentTypeId: type });
const blk = (uid, area, ...items) => ({ ...newBlock(area), uid, items });

describe('① 교통편 날짜 확인', () => {
  const s = blk('S', SEOUL, place(1)); const b = blk('B', BUSAN, place(2));
  const ktx = { mode: 'TRAIN', fromKey: '1', toKey: '6', depTime: '2026-12-08T09:00:00', arrTime: '2026-12-08T11:40:00' };

  it('이 Day 날짜에 출발·도착하면 문제없음', () => {
    expect(transitStaleReason(ktx, s, b, '2026-12-08')).toBeNull();
  });
  it('계획 날짜를 바꾸거나 블록을 다른 Day 로 옮기면 date', () => {
    expect(transitStaleReason(ktx, s, b, '2026-12-15')).toBe('date');
  });
  it('전날 밤 출발 · 이날 도착은 맞는 것으로 본다', () => {
    const night = { ...ktx, depTime: '2026-12-07T23:30:00', arrTime: '2026-12-08T04:30:00' };
    expect(transitStaleReason(night, s, b, '2026-12-08')).toBeNull();
  });
  it('지역이 바뀐 것이 먼저 (region)', () => {
    expect(transitStaleReason({ ...ktx, fromKey: '35-2' }, s, b, '2026-12-15')).toBe('region');
  });
  it('시각 없는 교통편(편 없이 저장)은 날짜를 보지 않는다', () => {
    expect(transitStaleReason({ mode: 'CAR', fromKey: '1', toKey: '6' }, s, b, '2026-12-15')).toBeNull();
  });
});

describe('② 밤을 넘기는 교통편', () => {
  it('교통편 시각을 그 Day 0시 기준 분으로 (전날 음수, 다음 날 1440 이상)', () => {
    expect(minOn('2026-12-08T09:30:00', '2026-12-08')).toBe(570);
    expect(minOn('2026-12-07T23:30:00', '2026-12-08')).toBe(-30);
    expect(minOn('2026-12-09T01:00:00', '2026-12-08')).toBe(1500);
    expect(minOn('09:30', '2026-12-08')).toBe(570); // 날짜 없는 시각
  });

  it('전날 밤 출발편 : 이날은 도착부터, 전날 마지막 블록에 떠날 시각·여유', () => {
    // Day 1 서울 (09:00~ 관광 90분 → 숙소 30분 아님, 마지막 숙소 0분) / Day 2 부산 : 전날 23:30 출발 → 04:30 도착 밤 버스
    const seoul = blk('S', SEOUL, place(1), place(2, 32));
    const busan = blk('B', BUSAN, place(3));
    const days = [[seoul], [busan]];
    const links = [[{ prev: null }], [{ prev: seoul, same: false }]];
    const transits = { B: { mode: 'EXPRESS', depTime: '2026-12-07T23:30:00', arrTime: '2026-12-08T04:30:00' } };
    const s = buildSchedule(days, {
      dayStart: '09:00', dates: ['2026-12-07', '2026-12-08'], links, transits,
      legMinutes: () => 20, access: () => ({ in: 30, out: 15 }),
    });
    expect(s.blocks.B).toMatchObject({ overnight: true, dep: -30, arr: 270, leaveBy: -70, start: 285 }); // 04:45 첫 장소
    expect(s.items[3].arrive).toBe(285);
    // 전날 : 22:50 (23:30 - 10 - 30) 까지 머물 수 있다. 서울 일정은 10:50 에 끝나 여유 12시간
    expect(s.blocks.S).toMatchObject({ until: 1370 });
    expect(s.blocks.S.slack).toBe(1370 - s.blocks.S.end);
    expect(s.blocks.B.miss).toBeUndefined();
  });

  it('날짜를 주지 않으면 예전처럼 시각만 본다 (같은 날 아침 출발)', () => {
    const seoul = blk('S', SEOUL, place(1)); const busan = blk('B', BUSAN, place(2));
    const s = buildSchedule([[seoul], [busan]], {
      dayStart: '09:00', links: [[{ prev: null }], [{ prev: seoul, same: false }]],
      transits: { B: { mode: 'TRAIN', depTime: '2026-12-08T08:00:00', arrTime: '2026-12-08T10:40:00' } }, access: () => ({ in: 25, out: 20 }),
    });
    expect(s.blocks.B).toMatchObject({ leaveBy: 440, start: 660 });
  });
});

describe('③ 카카오 일시 실패 → 다시 묻기', () => {
  const A = { uid: 1, latitude: 37.57, longitude: 126.98 };
  const B = { uid: 2, latitude: 37.50, longitude: 127.03 };
  const leg = { key: 'CAR:a>b', mode: 'CAR', km: 9, from: A, to: B };
  let api;
  const setup = () => { mount(defineComponent({ setup() { api = useRouteLegs({ delay: 0 }); return () => h('div'); } })); return api; };

  beforeEach(() => { vi.useFakeTimers(); routesApi.legs.mockReset(); });
  afterEach(() => vi.useRealTimers());

  it('키가 있는데 추정값이 오면 잠시 뒤 다시 묻고, 실제 값이 오면 멈춘다', async () => {
    routesApi.legs
      .mockResolvedValueOnce({ live: true, legs: [{ minutes: 30, estimated: true }] })
      .mockResolvedValueOnce({ live: true, legs: [{ minutes: 22, estimated: false }] });
    setup();
    api.refresh([leg], true);
    await vi.advanceTimersByTimeAsync(0);
    expect(api.get(leg)).toMatchObject({ estimated: true });

    await vi.advanceTimersByTimeAsync(RETRY_MS);
    expect(routesApi.legs).toHaveBeenCalledTimes(2);
    expect(api.get(leg)).toMatchObject({ minutes: 22, estimated: false });

    await vi.advanceTimersByTimeAsync(RETRY_MS * 3);
    expect(routesApi.legs).toHaveBeenCalledTimes(2); // 더 묻지 않는다
  });

  it('계속 추정값이면 MAX_RETRY 번까지만', async () => {
    routesApi.legs.mockResolvedValue({ live: true, legs: [{ minutes: 30, estimated: true }] });
    setup();
    api.refresh([leg], true);
    await vi.advanceTimersByTimeAsync(RETRY_MS * (MAX_RETRY + 3));
    expect(routesApi.legs).toHaveBeenCalledTimes(MAX_RETRY);
  });

  it('서버에 키가 없으면(live=false) 다시 묻지 않는다', async () => {
    routesApi.legs.mockResolvedValue({ live: false, legs: [{ minutes: 30, estimated: true }] });
    setup();
    api.refresh([leg], true);
    await vi.advanceTimersByTimeAsync(RETRY_MS * 3);
    expect(routesApi.legs).toHaveBeenCalledTimes(1);
  });
});

describe('① + ② 날짜가 맞지 않는 교통편은 시각을 쓰지 않는다', () => {
  it('소요 시간만 더하고 dateMismatch 표시, 떠날 시각 없음', () => {
    const seoul = blk('S', SEOUL, place(1)); const busan = blk('B', BUSAN, place(2));
    const s = buildSchedule([[seoul], [busan]], {
      dayStart: '09:00', dates: ['2026-12-09', '2026-12-10'], links: [[{ prev: null }], [{ prev: seoul, same: false }]],
      transits: { B: { mode: 'TRAIN', depTime: '2026-12-08T09:00:00', arrTime: '2026-12-08T11:40:00', minutes: 160 } },
      access: () => ({ in: 20, out: 10 }),
    });
    expect(s.blocks.B).toMatchObject({ dateMismatch: true });
    expect(s.blocks.B.leaveBy).toBeUndefined();
    expect(s.blocks.B.transitMinutes).toBe(20 + 15 + 160 + 10); // 역까지 + 미리 도착 + 소요 + 역에서
    expect(s.blocks.S.until).toBeUndefined();
  });
});
