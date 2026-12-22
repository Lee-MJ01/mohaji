import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent, h } from 'vue';
import { mount } from '@vue/test-utils';
import { buildLegs, estimateMinutes, fmtMinutes, moveChangeText, resolveMode } from '@/utils/route';

vi.mock('@/api/routes', () => ({ routesApi: { legs: vi.fn(), optimize: vi.fn() } }));
const { routesApi } = await import('@/api/routes');
const { useRouteLegs } = await import('@/composables/useRouteLegs');

// 서울시청 · 광화문(약 0.9km) · 덕수궁(약 0.3km)
const CITY_HALL = { uid: 1, latitude: 37.5663, longitude: 126.9779 };
const GWANGHWAMUN = { uid: 2, latitude: 37.5759, longitude: 126.9769 };
const DEOKSUGUNG = { uid: 3, latitude: 37.5658, longitude: 126.9751 };

describe('route utils', () => {
  it('추정 시간은 서버 TravelEstimator 와 같다', () => {
    expect(estimateMinutes(1, 'WALK')).toBe(17);
    expect(estimateMinutes(1, 'CAR')).toBe(9);
    expect(estimateMinutes(1, 'TRANSIT')).toBe(13);
    expect(estimateMinutes(30, 'CAR')).toBe(58);
    expect(estimateMinutes(42, 'TRANSIT')).toBe(127);
    for (let i = 1; i < 4000; i++) ['CAR', 'TRANSIT'].forEach((m) => expect(estimateMinutes(i / 10, m)).toBeGreaterThanOrEqual(estimateMinutes((i - 1) / 10, m)));
  });

  it('구간 수단 : 직접 고른 수단 → 가까우면 도보 → 블록 → 계획 기본값', () => {
    const plan = { defaultMode: 'TRANSIT', autoWalk: true };
    expect(resolveMode({ legMode: 'CAR' }, { mode: null }, plan, 0.2)).toEqual({ mode: 'CAR', auto: false });
    expect(resolveMode({}, { mode: 'CAR' }, plan, 0.5).mode).toBe('WALK');
    expect(resolveMode({}, { mode: 'CAR' }, plan, 2).mode).toBe('CAR');
    expect(resolveMode({}, { mode: null }, plan, 2).mode).toBe('TRANSIT');
    expect(resolveMode({}, { mode: null }, { ...plan, autoWalk: false }, 0.5).mode).toBe('TRANSIT');
  });

  it('구간은 블록 안 이웃 장소 사이만 만든다 (블록 사이는 제외)', () => {
    const days = [[{ uid: 'b1', mode: null, items: [CITY_HALL, GWANGHWAMUN] }, { uid: 'b2', mode: null, items: [DEOKSUGUNG] }]];
    const legs = buildLegs(days, { defaultMode: 'CAR', autoWalk: false });
    expect(legs).toHaveLength(1);
    expect(legs[0]).toMatchObject({ mode: 'CAR', toUid: 2 });
    expect(legs[0].key).toBe('CAR:37.56630,126.97790>37.57590,126.97690');
  });

  it('시각 있는 교통편에 역 좌표가 있으면 역까지 가는 길(in·out)도 만든다', () => {
    const hotel = { uid: 10, latitude: 37.5663, longitude: 126.9779 };
    const haeundae = { uid: 11, latitude: 35.1587, longitude: 129.1604 };
    const days = [[{ uid: 'S', sidoCode: 1, gugunCode: null, mode: null, items: [hotel] }],
      [{ uid: 'B', sidoCode: 6, gugunCode: null, mode: 'CAR', items: [haeundae] }]];
    const transits = { B: { mode: 'TRAIN', fromLat: 37.5540, fromLng: 126.9707, toLat: 35.1152, toLng: 129.0415 } };
    const legs = buildLegs(days, { defaultMode: 'TRANSIT', autoWalk: true, transits });

    expect(legs.map((l) => [l.kind, l.toUid, l.mode])).toEqual([['in', 'in:B', 'TRANSIT'], ['out', 'out:B', 'CAR']]);
    expect(legs[0].blockUid).toBe('B');

    // 근교(자동차) 교통편이나 좌표 없는 교통편은 역까지 가는 길이 없다
    expect(buildLegs(days, { defaultMode: 'TRANSIT', transits: { B: { mode: 'CAR' } } })).toHaveLength(0);
    expect(buildLegs(days, { defaultMode: 'TRANSIT', transits: { B: { mode: 'AIR' } } })).toHaveLength(0);
  });

  it('분 표시', () => {
    expect(fmtMinutes(12)).toBe('12분');
    expect(fmtMinutes(60)).toBe('1시간');
    expect(fmtMinutes(75)).toBe('1시간 15분');
  });
});

describe('moveChangeText — 순서 최적화 알림', () => {
  const r = (minutes, estimated = false) => ({ minutes, estimated });
  it('화면 합계와 같은 구간 값의 차이를 말한다', () => {
    expect(moveChangeText([r(66), r(50), r(53), r(29), r(24)], [r(28), r(53), r(23), r(22), r(26)])).toBe('이동 1시간 10분 줄어요');
    expect(moveChangeText([r(20)], [r(25)])).toBe('이동 5분 늘어요');
    expect(moveChangeText([r(20)], [r(20)])).toBe('이동 시간은 같아요');
  });
  it('추정 구간이 섞이면 약', () => {
    expect(moveChangeText([r(66), r(50, true)], [r(80)])).toBe('이동 약 36분 줄어요');
    expect(moveChangeText([r(20)], [r(20, true)])).toBe('이동 시간은 거의 같아요');
  });
});

describe('useRouteLegs', () => {
  let api;
  const legsOf = (...pairs) => pairs.map(([a, b]) => buildLegs([[{ uid: 'b', mode: 'CAR', items: [a, b] }]], { defaultMode: 'CAR', autoWalk: false })[0]);
  const setup = () => {
    let out;
    mount(defineComponent({ setup() { out = useRouteLegs({ delay: 300 }); return () => h('div'); } }));
    return out;
  };

  beforeEach(() => {
    vi.useFakeTimers();
    routesApi.legs.mockReset();
    routesApi.legs.mockImplementation(async (legs) => ({ live: true, legs: legs.map(() => ({ mode: 'CAR', minutes: 7, meters: 900, path: [], estimated: false })) }));
  });
  afterEach(() => vi.useRealTimers());

  it('결과가 오기 전에는 추정값, 디바운스 후 한 번만 묻고 결과로 바꾼다', async () => {
    api = setup();
    const [leg] = legsOf([CITY_HALL, GWANGHWAMUN]);
    expect(api.get(leg).estimated).toBe(true);

    api.refresh([leg]);
    api.refresh([leg]); // 300ms 안에 다시 바뀌면 한 번만
    expect(routesApi.legs).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(300);

    expect(routesApi.legs).toHaveBeenCalledTimes(1);
    expect(api.get(leg)).toMatchObject({ minutes: 7, estimated: false });
    expect(api.live.value).toBe(true);
  });

  it('settled 는 결과가 올 때까지, 안 오면 정한 시간까지만 기다린다', async () => {
    api = setup();
    const [a, b] = legsOf([CITY_HALL, GWANGHWAMUN], [GWANGHWAMUN, DEOKSUGUNG]);
    api.refresh([a]);
    const done = vi.fn();
    api.settled([a]).then(done);
    await vi.advanceTimersByTimeAsync(200);
    expect(done).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(200);
    expect(done).toHaveBeenCalled();
    expect(api.get(a).estimated).toBe(false);

    const late = vi.fn();
    api.settled([b], 1000).then(late);
    await vi.advanceTimersByTimeAsync(900);
    expect(late).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(200);
    expect(late).toHaveBeenCalled();
  });

  it('이미 아는 구간은 다시 묻지 않는다', async () => {
    api = setup();
    const [a, b] = legsOf([CITY_HALL, GWANGHWAMUN], [GWANGHWAMUN, DEOKSUGUNG]);
    api.refresh([a], true);
    await vi.runAllTimersAsync();
    api.refresh([a, b], true);
    await vi.runAllTimersAsync();

    expect(routesApi.legs).toHaveBeenCalledTimes(2);
    expect(routesApi.legs.mock.calls[1][0]).toEqual([b]);
  });

  it('새 요청이 오면 이전 요청을 취소해 늦은 응답이 덮지 않는다', async () => {
    api = setup();
    const [a, b] = legsOf([CITY_HALL, GWANGHWAMUN], [GWANGHWAMUN, DEOKSUGUNG]);
    let resolveFirst;
    routesApi.legs.mockImplementationOnce((legs, { signal }) => new Promise((res) => { resolveFirst = () => res({ live: true, legs: [{ minutes: 99 }] }); expect(signal).toBeDefined(); }));
    api.refresh([a], true);
    api.refresh([b], true); // 첫 요청 취소

    resolveFirst();
    await vi.runAllTimersAsync();

    expect(api.get(a).estimated).toBe(true); // 취소된 응답은 버린다
    expect(api.get(b).minutes).toBe(7);
    expect(routesApi.legs.mock.calls[0][1].signal.aborted).toBe(true);
  });
});
