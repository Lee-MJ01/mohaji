import { describe, expect, it } from 'vitest';
import { ORIGIN, RETURN, buildPlanBody, newBlock, prevBlock, withEndpoints } from '@/utils/plan';
import { buildLegs } from '@/utils/route';
import { transitFareTotal } from '@/utils/transit';
import { costBreakdownText, costText, endpointBlockUids, legFareTotals, planCost, unpricedLinkCount } from '@/utils/planCost';

const place = (uid, sido, lat, lng, cost = null) => ({ uid, attractionNo: Number(uid.replace(/\D/g, '')) || 1, title: uid, areaCode: sido, sidoName: sido === 1 ? '서울' : '부산', latitude: lat, longitude: lng, cost });
const HOME = { name: '집', lat: 37.5, lng: 127.0, sidoCode: 1, gugunCode: null };

function busanTrip() {
  const items = [place('p1', 6, 35.15, 129.11, 10000), place('p2', 6, 35.16, 129.16, 5000)];
  const b1 = newBlock(items[0]);
  b1.items = items;
  return [[b1]];
}
const linksOf = (aug) => aug.map((bs, d) => bs.map((_, b) => prevBlock(aug, d, b)));

describe('planCost — 경비 합계 (1인 기준)', () => {
  it('장소 + 도시 간 + 시내 + 주차를 모두 더하고, 주차비가 있으면 "약"', () => {
    const c = planCost({ places: 15000, intercity: 59800, local: 2900, parking: 6000 });
    expect(c.total).toBe(83700);
    expect(c.about).toBe(true);
    expect(costText(c)).toBe('약 ₩83,700');
    expect(costBreakdownText(c)).toBe('장소 ₩15,000 · 도시 간 교통 ₩59,800 · 시내 교통 ₩2,900 · 주차 약 ₩6,000');
    expect(costText(planCost({ places: 1000 }))).toBe('₩1,000');
  });

  it('출발지(다른 지역)에서 오는 열차·귀가 항공은 도시 간 교통비에 들어가고, 공개용 시내 교통비에서는 그 구간이 빠진다', () => {
    const days = busanTrip();
    const b1 = days[0][0];
    const s = { origin: HOME, returnMode: 'SAME' };
    const train = { mode: 'TRAIN', fare: 59800, fromLat: 37.55, fromLng: 126.97, toLat: 35.11, toLng: 129.04, fromName: '서울', toName: '부산' };
    const air = { mode: 'AIR', fare: 80000, fromLat: 35.17, fromLng: 128.95, toLat: 37.56, toLng: 126.8, fromName: '김해', toName: '김포' };
    const transits = { [b1.uid]: train, [RETURN]: air };
    const aug = withEndpoints(days, s);
    const links = linksOf(aug);
    expect(transitFareTotal(transits, links, aug)).toBe(139800);

    const legs = buildLegs(aug, { ...s, transits, defaultMode: 'TRANSIT' });
    const fares = { '@origin': 1500, 'in:': 1500 }; // 집 → 서울역
    const res = (l) => ({ estimated: false, fare: l.kind === 'inner' ? 1400 : (l.blockUid === b1.uid && l.kind === 'in' ? fares['in:'] : 1300) });
    const t = legFareTotals(legs, res, endpointBlockUids(aug, links));
    expect(endpointBlockUids(aug, links)).toEqual(new Set([b1.uid, RETURN]));
    // 구간 : 집→서울역(in) · 부산역→p1(out) · p1→p2(inner) · p2→김해(in, RETURN) · 김포→집(out, RETURN)
    expect(t.all).toBe(1500 + 1300 + 1400 + 1300 + 1300);
    expect(t.open).toBe(1400); // 부산 안 이동만
  });

  it('교통편을 안 골랐거나 요금 없이 저장한 열차·버스·항공은 요금 모름으로 센다 (자동차는 세지 않는다)', () => {
    const blk = (it) => ({ ...newBlock(it), items: [it] });
    const a = blk(place('p1', 1, 37.57, 126.98));
    const b = blk(place('p2', 6, 35.15, 129.11));
    const c = blk(place('p3', 1, 37.56, 126.97));
    const days = [[a, b], [c]];
    const links = linksOf(days);
    expect(unpricedLinkCount({}, links, days)).toBe(2);
    expect(unpricedLinkCount({ [b.uid]: { mode: 'TRAIN', fare: null }, [c.uid]: { mode: 'CAR', fare: null } }, links, days)).toBe(1);
    expect(unpricedLinkCount({ [b.uid]: { mode: 'TRAIN', fare: 59800 }, [c.uid]: { mode: 'AIR', fare: 70000 } }, links, days)).toBe(0);
    expect(ORIGIN).toBe('ORIGIN');
  });

  it('저장 본문에 경비 값(시내 교통비·공개용·주차비)을 0 이상 정수로 싣는다', () => {
    const body = buildPlanBody({ title: 't', startDate: '2026-12-20', endDate: '2026-12-20', days: busanTrip(), transits: {} },
      { moveFare: 4200.4, moveFarePublic: 1400, parkingCost: -5 });
    expect(body).toMatchObject({ moveFare: 4200, moveFarePublic: 1400, parkingCost: 0 });
    expect(buildPlanBody({ title: 't', startDate: '2026-12-20', endDate: '2026-12-20', days: busanTrip() }).moveFare).toBeNull();
  });
});
