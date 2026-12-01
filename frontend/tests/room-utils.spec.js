import { describe, expect, it } from 'vitest';
import {
  bestDays, clampTripRange, dateHeat, flashOf, formatWon, inviteUrl, isNearBottom, monthGrid, monthsBetween, namesForDay, rangeDays,
  decideAfterReloadFailure,
} from '@/utils/room';

describe('여행방 유틸', () => {
  it('formatWon : 서버와 같은 규칙', () => {
    expect(formatWon(300000)).toBe('30만 원');
    expect(formatWon(10000000)).toBe('1,000만 원');
    expect(formatWon(12500)).toBe('12,500원');
    expect(formatWon(0)).toBe('0원');
    expect(formatWon(15000)).toBe('15,000원');
    expect(formatWon(null)).toBe('미정');
  });

  it('dateHeat : 날짜별 인원과 색 단계(0~4) 경계', () => {
    const av = {
      a: ['2026-12-01', '2026-12-02', '2026-12-03', '2026-12-04'],
      b: ['2026-12-02', '2026-12-03', '2026-12-04'],
      c: ['2026-12-03', '2026-12-04'],
      d: ['2026-12-04'],
    };
    const heat = dateHeat(av, 4);
    expect(heat['2026-12-01']).toEqual({ count: 1, level: 1 }); // 25%
    expect(heat['2026-12-02']).toEqual({ count: 2, level: 2 }); // 50%
    expect(heat['2026-12-03']).toEqual({ count: 3, level: 3 }); // 75%
    expect(heat['2026-12-04']).toEqual({ count: 4, level: 4 }); // 100%
    expect(heat['2026-12-05']).toBeUndefined();
  });

  it('dateHeat : 인원 수 0 이어도 죽지 않고, 가능한 날은 항상 1~4 단계', () => {
    expect(dateHeat({ a: ['2026-12-01'] }, 0)['2026-12-01'].level).toBe(4);
    expect(dateHeat({}, 3)).toEqual({});
    expect(dateHeat(null, 3)).toEqual({});
  });

  it('bestDays : 인원 많은 날 순, 같으면 빠른 날짜 먼저, 개수 제한', () => {
    const av = { a: ['2026-12-05', '2026-12-03'], b: ['2026-12-05', '2026-12-03', '2026-12-09'], c: ['2026-12-09'] };
    expect(bestDays(av, 3).map((d) => d.day)).toEqual(['2026-12-03', '2026-12-05', '2026-12-09']);
    expect(bestDays(av, 3, 1)).toEqual([{ day: '2026-12-03', count: 2 }]);
    expect(bestDays({}, 3)).toEqual([]);
  });

  it('inviteUrl : 현재 주소 기준', () => {
    expect(inviteUrl('abc')).toBe(`${location.origin}/rooms/join/abc`);
  });
  it('isNearBottom : 맨 아래에서 임계값 안이면 true', () => {
    expect(isNearBottom({ scrollTop: 460, clientHeight: 300, scrollHeight: 800 })).toBe(true); // 40px 남음
    expect(isNearBottom({ scrollTop: 500, clientHeight: 300, scrollHeight: 800 })).toBe(true);
    expect(isNearBottom({ scrollTop: 100, clientHeight: 300, scrollHeight: 800 })).toBe(false);
    expect(isNearBottom({ scrollTop: 0, clientHeight: 300, scrollHeight: 300 })).toBe(true); // 스크롤 없음
    expect(isNearBottom(null)).toBe(true);
  });

  it('namesForDay : 그날 가능한 사람 이름(멤버 순서), 나간 사람은 제외', () => {
    const members = [{ userId: 'a', userName: '민수' }, { userId: 'b', userName: '지영' }, { userId: 'c', userName: '철수' }];
    const av = { a: ['2026-12-01'], b: ['2026-12-01', '2026-12-02'], gone: ['2026-12-01'] };
    expect(namesForDay(av, members, '2026-12-01')).toEqual(['민수', '지영']);
    expect(namesForDay(av, members, '2026-12-02')).toEqual(['지영']);
    expect(namesForDay(av, members, '2026-12-09')).toEqual([]);
    expect(namesForDay(null, members, '2026-12-01')).toEqual([]);
  });

  it('rangeDays : 두 날짜 사이 모든 날(순서 상관없이 오름차순)', () => {
    expect(rangeDays('2026-12-30', '2027-01-02')).toEqual(['2026-12-30', '2026-12-31', '2027-01-01', '2027-01-02']);
    expect(rangeDays('2026-12-02', '2026-12-01')).toEqual(['2026-12-01', '2026-12-02']);
    expect(rangeDays('2026-12-01', '2026-12-01')).toEqual(['2026-12-01']);
  });

  it('clampTripRange : 후보 기간 안으로, 최대 10일로 자른다', () => {
    const w = ['2026-12-05', '2026-12-31'];
    expect(clampTripRange('2026-12-10', '2026-12-12', ...w)).toEqual({ start: '2026-12-10', end: '2026-12-12' });
    expect(clampTripRange('2026-12-12', '2026-12-10', ...w)).toEqual({ start: '2026-12-10', end: '2026-12-12' }); // 거꾸로 드래그
    expect(clampTripRange('2026-12-10', '2026-12-25', ...w)).toEqual({ start: '2026-12-10', end: '2026-12-19' }); // 10일 제한
    expect(clampTripRange('2026-12-25', '2026-12-10', ...w)).toEqual({ start: '2026-12-16', end: '2026-12-25' }); // 거꾸로면 시작을 당김
    expect(clampTripRange('2026-12-01', '2026-12-07', ...w)).toEqual({ start: '2026-12-05', end: '2026-12-07' }); // 기간 앞쪽 밖
    expect(clampTripRange('2026-12-29', '2027-01-04', ...w)).toEqual({ start: '2026-12-29', end: '2026-12-31' });
    expect(clampTripRange('2026-12-10', '2026-12-10', ...w)).toEqual({ start: '2026-12-10', end: '2026-12-10' });
    expect(clampTripRange('2026-11-01', '2026-11-03', ...w)).toBeNull(); // 완전히 밖
  });

  it('monthsBetween : 시작~끝이 걸친 달 목록', () => {
    expect(monthsBetween('2026-12-20', '2027-02-03')).toEqual([{ year: 2026, month: 12 }, { year: 2027, month: 1 }, { year: 2027, month: 2 }]);
    expect(monthsBetween('2026-12-01', '2026-12-31')).toEqual([{ year: 2026, month: 12 }]);
  });

  it('monthGrid : 일요일 시작 달력, 앞뒤 빈 칸은 null', () => {
    const g = monthGrid(2026, 12); // 2026-12-01 은 화요일
    expect(g.length % 7).toBe(0);
    expect(g.slice(0, 3)).toEqual([null, null, '2026-12-01']);
    expect(g.filter(Boolean).length).toBe(31);
    expect(g.filter(Boolean).at(-1)).toBe('2026-12-31');
  });
  it('flashOf : 남이 한 일만 칸(key)과 문구로, 내가 한 일·시스템은 null', () => {
    const jy = { userId: 'jy', name: '지영' };
    const wish = { wishId: 7 };
    expect(flashOf({ type: 'WISH_ADDED', actor: jy, payload: { wish } }, 'me')).toEqual({ key: 'wish:7', text: '지영님이 추가했어요' });
    expect(flashOf({ type: 'WISH_ADDED', actor: { userId: 'me', name: '나' }, payload: { wish } }, 'me')).toBeNull();
    expect(flashOf({ type: 'WISH_LIKED', actor: jy, payload: { wishId: 7, liked: true } }, 'me').key).toBe('wish:7');
    expect(flashOf({ type: 'WISH_LIKED', actor: jy, payload: { wishId: 7, liked: false } }, 'me')).toBeNull();
    expect(flashOf({ type: 'TASK_UPDATED', actor: jy, payload: { task: { taskId: 3, done: true } } }, 'me').text).toBe('지영님이 체크했어요');
    expect(flashOf({ type: 'BUDGET_SET', actor: jy, payload: {} }, 'me').key).toBe('budget');
    expect(flashOf({ type: 'PRESENCE', actor: null, payload: {} }, 'me')).toBeNull();
    expect(flashOf({ type: 'CHAT', actor: jy, payload: {} }, 'me')).toBeNull();
  });
});

describe('decideAfterReloadFailure', () => {
  it('401 은 로그인, 403 은 내보내기, 나머지는 계속 재시도', () => {
    expect(decideAfterReloadFailure(401)).toBe('login');
    expect(decideAfterReloadFailure(403)).toBe('kicked');
    expect(decideAfterReloadFailure(undefined)).toBe('retry');
    expect(decideAfterReloadFailure(500)).toBe('retry');
  });
});
