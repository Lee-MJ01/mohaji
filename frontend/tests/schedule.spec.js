import { describe, expect, it } from 'vitest';
import { buildSchedule, fmtClock, stayOf, toMin } from '@/utils/schedule';

const place = (uid, type = 12, extra = {}) => ({ uid, contentTypeId: type, ...extra });
const blk = (uid, ...items) => ({ uid, items });
const legs = (map) => (uid) => map[uid] ?? null;

describe('schedule', () => {
  it('시각 변환', () => {
    expect(toMin('09:30')).toBe(570);
    expect(toMin('2026-12-01T07:20:00')).toBe(440);
    expect(fmtClock(445)).toBe('07:25');
    expect(fmtClock(1500)).toBe('+1 01:00');
  });

  it('머무는 시간 : 직접 넣은 값 → 유형별 기본, 그날 마지막 숙소는 0', () => {
    expect(stayOf(place(1, 12))).toBe(90);
    expect(stayOf(place(1, 39))).toBe(60);
    expect(stayOf(place(1, 12, { stayMinutes: 30 }))).toBe(30);
    expect(stayOf(place(1, 12, { stayMinutes: 0 }))).toBe(0);
    expect(stayOf(place(1, 32), true)).toBe(0);
    expect(stayOf(place(1, 32), false)).toBe(30);
  });

  it('하루 시작부터 이동·머묾을 이어 붙인다', () => {
    const days = [[blk('A', place(1, 12), place(2, 39), place(3, 32))]];
    const s = buildSchedule(days, { dayStart: '09:00', links: [[{ prev: null }]], legMinutes: legs({ 2: 20, 3: 15 }) });
    expect(s.items[1]).toMatchObject({ arrive: 540, depart: 630 });        // 09:00 ~ 10:30
    expect(s.items[2]).toMatchObject({ arrive: 650, depart: 710 });        // 10:50 ~ 11:50
    expect(s.items[3]).toMatchObject({ arrive: 725, stay: 0, night: true }); // 12:05 숙소 (잠자는 곳)
    expect(s.days[0]).toEqual({ start: 540, end: 725, own: false }); // own : Day 출발 시각을 직접 정했는지
  });

  it('방문 시각은 고정 도착 : 일찍 오면 기다리고 늦으면 알린다', () => {
    const days = [[blk('A', place(1, 12), place(2, 39, { visitTime: '12:00' }), place(3, 12, { visitTime: '13:00' }))]];
    const s = buildSchedule(days, { dayStart: '09:00', links: [[{}]], legMinutes: legs({ 2: 10, 3: 10 }) });
    expect(s.items[2]).toMatchObject({ arrive: 720, wait: 80, fixed: true }); // 10:40 에 와서 12:00 까지 기다림
    expect(s.items[3]).toMatchObject({ arrive: 790, late: 10 });              // 13:00 예정인데 13:10 도착
  });

  it('Day 첫 블록이 시각 있는 교통편이면 출발 시각에서 거꾸로 떠날 시각을 잡는다', () => {
    // Day 2 : 전날 숙소 → (지하철 25분) → 서울역 08:00 KTX → 10:40 부산역 → (버스 20분) → 해운대
    const days = [[blk('S', place(1, 32))], [blk('B', place(2, 12))]];
    const links = [[{ prev: null }], [{ prev: days[0][0], same: false }]];
    const transits = { B: { mode: 'TRAIN', depTime: '2026-12-02T08:00:00', arrTime: '2026-12-02T10:40:00' } };
    const s = buildSchedule(days, { dayStart: '09:00', links, transits, access: () => ({ in: 25, out: 20 }) });
    expect(s.blocks.B).toMatchObject({ leaveBy: 440, dep: 480, arr: 640, start: 660 }); // 07:20 숙소 출발, 11:00 첫 장소
    expect(s.items[2].arrive).toBe(660);
  });

  it('같은 날 중간 교통편 : 앞 지역에 머물 수 있는 끝 시각·여유, 늦으면 miss', () => {
    const seoul = blk('S', place(1, 12), place(2, 39)); // 09:00~10:30, 10:40~11:40
    const busan = blk('B', place(3, 12));
    const days = [[seoul, busan]];
    const links = [[{ prev: null }, { prev: seoul, same: false }]];
    const run = (dep) => buildSchedule(days, {
      dayStart: '09:00', links, legMinutes: legs({ 2: 10 }), access: () => ({ in: 30, out: 15 }),
      transits: { B: { mode: 'TRAIN', depTime: `2026-12-01T${dep}:00`, arrTime: '2026-12-01T16:00:00' } },
    });
    const ok = run('13:00'); // 13:00 - 15 - 30 = 12:15 까지 서울
    expect(ok.blocks.S).toMatchObject({ until: 735, slack: 35 });
    expect(ok.blocks.B.start).toBe(975); // 16:00 + 15
    const tight = run('12:00'); // 11:15 까지 있어야 하는데 11:40 에 끝남
    expect(tight.blocks.B.miss).toBe(25);
    expect(tight.blocks.S.slack).toBe(-25);
  });

  it('시각 없는 교통편·교통편 없음은 소요 시간(없으면 추정)만 더한다', () => {
    const a = blk('A', place(1, 12)); const b = blk('B', place(2, 12)); const c = blk('C', place(3, 12));
    const days = [[a, b, c]];
    const links = [[{ prev: null }, { prev: a, same: false }, { prev: b, same: false }]];
    const s = buildSchedule(days, {
      dayStart: '09:00', links, transits: { B: { mode: 'CAR', minutes: 50 } }, gapMinutes: () => 120,
    });
    expect(s.blocks.B).toMatchObject({ transitMinutes: 50, estimated: false, start: 680 }); // 10:30 + 50
    expect(s.blocks.C).toMatchObject({ transitMinutes: 120, estimated: true, start: 890 });
  });
});
