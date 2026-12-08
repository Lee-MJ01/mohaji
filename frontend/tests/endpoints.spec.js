import { describe, expect, it } from 'vitest';
import { RETURN, buildPlanBody, linksByUid, prevBlock, returnPlace, withEndpoints } from '@/utils/plan';
import { blockAnchors } from '@/utils/route';
import { buildSchedule, fmtClock } from '@/utils/schedule';

// 3-2 출발지·귀가지 : 가짜 블록·장소를 붙여 기존 연결·일정 규칙으로 계산한다
const HOME = { name: '우리 집', addr: '서울 용산구', lat: 37.5547, lng: 126.9707, sidoCode: 1, gugunCode: 21, kind: 'HOME', sidoName: '서울', gugunName: '용산구' };
const BUSAN_HOTEL = { name: '해운대 숙소', lat: 35.16, lng: 129.16, sidoCode: 6, gugunCode: null, kind: 'HOME', sidoName: '부산' };
const spot = (uid, area, lat, lng) => ({ uid, attractionNo: 1, areaCode: area, siGunGuCode: null, sidoName: area === 1 ? '서울' : '부산', latitude: lat, longitude: lng, contentTypeId: 12 });
const block = (uid, sido, items) => ({ uid, sidoCode: sido, gugunCode: null, name: sido === 1 ? '서울' : '부산', mode: null, items });
const busanDays = () => [[block('b1', 6, [spot('i1', 6, 35.1, 129.0), spot('i2', 6, 35.11, 129.01)])], [block('b2', 6, [spot('i3', 6, 35.2, 129.1)])]];

describe('returnPlace', () => {
  it('귀가 방식대로', () => {
    expect(returnPlace({ origin: HOME })).toBe(HOME); // 기본 = 출발지로
    expect(returnPlace({ origin: HOME, returnMode: 'NONE' })).toBeNull();
    expect(returnPlace({ origin: HOME, returnMode: 'PLACE', returnTo: BUSAN_HOTEL })).toBe(BUSAN_HOTEL);
    expect(returnPlace({ returnMode: 'SAME' })).toBeNull();
  });
});

describe('withEndpoints', () => {
  it('다른 지역이면 가짜 블록 (첫 Day 맨 앞 · 마지막 Day 맨 뒤), 원본은 그대로', () => {
    const days = busanDays();
    const aug = withEndpoints(days, { origin: HOME });
    expect(aug[0].map((b) => b.uid)).toEqual(['ORIGIN', 'b1']);
    expect(aug[1].map((b) => b.uid)).toEqual(['b2', 'RETURN']);
    expect(aug[0][0]).toMatchObject({ endpoint: 'ORIGIN', name: '서울', sidoCode: 1 });
    expect(aug[0][0].items[0]).toMatchObject({ uid: '@origin', title: '우리 집', stayMinutes: 0 });
    expect(days[0].map((b) => b.uid)).toEqual(['b1']);
    // 첫 블록은 출발지에서 오는 연결 카드가 생긴다
    const links = linksByUid(aug);
    expect(links.b1.prev.uid).toBe('ORIGIN');
    expect(links.b1.same).toBe(false);
    expect(links[RETURN].prev.uid).toBe('b2');
  });

  it('같은 지역이면 그 블록 맨 앞·맨 뒤 장소로 (연결 카드 없음)', () => {
    const aug = withEndpoints(busanDays(), { origin: BUSAN_HOTEL });
    expect(aug[0].map((b) => b.uid)).toEqual(['b1']);
    expect(aug[0][0].items.map((it) => it.uid)).toEqual(['@origin', 'i1', 'i2']);
    expect(aug[1][0].items.map((it) => it.uid)).toEqual(['i3', '@return']);
    expect(prevBlock(aug, 0, 0).prev).toBeNull();
  });

  it('빈 Day 는 건너뛰고, 블록이 없으면 붙이지 않는다', () => {
    const days = [[], ...busanDays(), []];
    const aug = withEndpoints(days, { origin: HOME, returnMode: 'NONE' });
    expect(aug[0]).toEqual([]);
    expect(aug[1][0].uid).toBe('ORIGIN');
    expect(aug[3]).toEqual([]);
    expect(withEndpoints([[], []], { origin: HOME })).toEqual([[], []]);
  });
});

describe('buildPlanBody — 출발지·귀가지', () => {
  const T = { mode: 'TRAIN', fromName: '서울', toName: '부산', fare: 59800 };
  const state = (extra) => ({
    title: '부산', startDate: '2026-12-20', endDate: '2026-12-21', isPublic: false, days: busanDays(), ...extra,
  });

  it('다른 지역이면 첫 블록 교통편과 귀가 교통편을 싣는다', () => {
    const body = buildPlanBody(state({ origin: HOME, transits: { b1: T, [RETURN]: { ...T, fromName: '부산', toName: '서울' } } }));
    expect(body.origin).toBe(HOME);
    expect(body.returnMode).toBe('SAME');
    expect(body.returnTo).toBeNull();
    expect(body.transits.map((t) => t.toRegionIdx)).toEqual([0]);
    expect(body.returnTransit).toMatchObject({ fromName: '부산', toRegionIdx: null });
  });

  it('같은 지역이거나 귀가지가 없으면 싣지 않는다', () => {
    const same = buildPlanBody(state({ origin: BUSAN_HOTEL, transits: { b1: T, [RETURN]: T } }));
    expect(same.transits).toEqual([]);
    expect(same.returnTransit).toBeNull();
    const oneWay = buildPlanBody(state({ origin: HOME, returnMode: 'NONE', transits: { b1: T, [RETURN]: T } }));
    expect(oneWay.transits).toHaveLength(1);
    expect(oneWay.returnTransit).toBeNull();
    const none = buildPlanBody(state({ transits: { b1: T } }));
    expect(none.origin).toBeNull();
    expect(none.transits).toEqual([]); // 출발지가 없으면 첫 블록 교통편은 없다
  });

  it('다른 곳으로 귀가할 때만 returnTo', () => {
    expect(buildPlanBody(state({ origin: HOME, returnMode: 'PLACE', returnTo: BUSAN_HOTEL })).returnTo).toBe(BUSAN_HOTEL);
    expect(buildPlanBody(state({ origin: HOME, returnMode: 'SAME', returnTo: BUSAN_HOTEL })).returnTo).toBeNull();
  });
});

describe('buildSchedule — 출발지', () => {
  const ctxOf = (aug, transits, extra = {}) => ({
    dayStart: '09:00', links: aug.map((bs, d) => bs.map((_, b) => prevBlock(aug, d, b))), transits,
    dates: ['2026-12-20', '2026-12-21'], access: () => ({ in: 20, out: 10 }), ...extra,
  });
  const KTX = { mode: 'TRAIN', depTime: '2026-12-20T07:30:00', arrTime: '2026-12-20T10:10:00', minutes: 160 };

  it('출발지에서 바로 시각 있는 편을 타면 그 편에 맞춰 집을 나선다', () => {
    const aug = withEndpoints(busanDays(), { origin: HOME });
    const s = buildSchedule(aug, ctxOf(aug, { b1: KTX }));
    // 07:30 - 여유 15분 - 역까지 20분 = 06:55
    expect(fmtClock(s.items['@origin'].depart)).toBe('06:55');
    expect(s.blocks.b1.miss).toBeUndefined();
    expect(fmtClock(s.items.i1.arrive)).toBe('10:20'); // 도착 10:10 + 역에서 10분
    expect(fmtClock(s.days[0].start)).toBe('06:55');
  });

  it('Day 출발 시각을 직접 정했으면 늦을 때 알린다', () => {
    const aug = withEndpoints(busanDays(), { origin: HOME });
    const s = buildSchedule(aug, ctxOf(aug, { b1: KTX }, { dayStarts: ['08:00', null] }));
    expect(fmtClock(s.items['@origin'].depart)).toBe('08:00');
    expect(s.blocks.b1.miss).toBe(65);
  });

  it('귀가지 도착 시각까지 이어서 계산한다 (마지막 날 숙소는 숙박이 아니다)', () => {
    const aug = withEndpoints(busanDays(), { origin: BUSAN_HOTEL });
    const s = buildSchedule(aug, ctxOf(aug, {}, { legMinutes: () => 30 }));
    expect(s.items['@origin'].depart).toBe(9 * 60);
    expect(s.items.i1.arrive).toBe(9 * 60 + 30);
    expect(s.items['@return'].arrive).toBe(s.items.i3.depart + 30);
    expect(s.items['@return'].night).toBe(false);
  });
});

describe('blockAnchors — 여행 처음·끝', () => {
  it('첫 블록은 출발지에서, 마지막 블록은 귀가지로', () => {
    const days = busanDays();
    const ends = { origin: { lat: 1, lng: 2 }, ret: { lat: 3, lng: 4 } };
    expect(blockAnchors(days, 0, 0, {}, ends).start).toEqual({ lat: 1, lng: 2 });
    expect(blockAnchors(days, 1, 0, {}, ends).end).toEqual({ lat: 3, lng: 4 });
    expect(blockAnchors(days, 1, 0, {}, {}).end).toBeNull();
    // 첫 블록으로 오는 교통편이 있으면 도착역이 우선
    expect(blockAnchors(days, 0, 0, { b1: { toLat: 5, toLng: 6 } }, ends).start).toEqual({ lat: 5, lng: 6 });
  });
});

describe('귀가 구간 이동 방법 (21_return_leg.sql)', () => {
  const choice = { ft: 'x>y', mode: 'WALK', minutes: 20 };
  it('같은 지역 귀가 장소에 계획의 이동 방법을 싣고, 저장 본문에 넣는다', () => {
    const s = { origin: BUSAN_HOTEL, returnLegMode: 'WALK', returnLegChoice: choice };
    const aug = withEndpoints(busanDays(), s);
    const back = aug[1][0].items.at(-1);
    expect(back).toMatchObject({ uid: '@return', legMode: 'WALK', legChoice: choice });
    expect(aug[0][0].items[0].legMode ?? null).toBeNull(); // 출발 쪽은 첫 장소가 정한다
    const body = buildPlanBody({ ...s, title: 't', startDate: '2026-12-20', endDate: '2026-12-21', days: busanDays(), transits: {} });
    expect(body.returnLegMode).toBe('WALK');
    expect(JSON.parse(body.returnLegChoice)).toEqual(choice);
  });

  it('정하지 않았으면 자동 (null)', () => {
    const aug = withEndpoints(busanDays(), { origin: BUSAN_HOTEL });
    expect(aug[1][0].items.at(-1)).toMatchObject({ legMode: null, legChoice: null });
    const body = buildPlanBody({ origin: BUSAN_HOTEL, title: 't', startDate: '2026-12-20', endDate: '2026-12-21', days: busanDays(), transits: {} });
    expect(body.returnLegMode).toBeNull();
    expect(body.returnLegChoice).toBeNull();
  });
});
