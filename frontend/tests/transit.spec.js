import { describe, expect, it } from 'vitest';
import { buildPlanBody, newBlock, prevBlock } from '@/utils/plan';
import { hhmm, transitFareTotal, transitLine, transitStale, transitsByBlock } from '@/utils/transit';

const SEOUL = { areaCode: 1, siGunGuCode: 3, sidoName: '서울' };
const BUSAN = { areaCode: 6, siGunGuCode: 1, sidoName: '부산' };
const GYEONGJU = { areaCode: 35, siGunGuCode: 2, sidoName: '경상북도', gugunName: '경주시' };
const block = (area, no) => ({ ...newBlock(area), items: [{ attractionNo: no, uid: no, ...area }] });

const KTX = {
  mode: 'TRAIN', fromKey: '1', toKey: '6', fromName: '서울', toName: '부산', carrier: 'KTX', vehicleNo: '00001',
  depTime: '2026-12-01T05:13:00', arrTime: '2026-12-01T07:50:00', minutes: 157, fare: 54400,
};

describe('transit utils', () => {
  it('카드 한 줄', () => {
    expect(hhmm(KTX.depTime)).toBe('05:13');
    expect(transitLine(KTX)).toBe('🚄 KTX 00001 · 05:13 서울 → 07:50 부산');
    expect(transitLine({ mode: 'CAR' })).toBe('🚗 자동차');
    expect(transitLine({ mode: 'EXPRESS', fromName: '서울경부', toName: '부산' })).toBe('🚌 고속버스 · 서울경부 → 부산');
  });

  it('고를 때의 지역과 지금 앞·뒤 블록이 다르면 다시 선택 필요', () => {
    const seoul = block(SEOUL, 1); const busan = block(BUSAN, 2); const gj = block(GYEONGJU, 3);
    expect(transitStale(KTX, seoul, busan)).toBe(false);
    expect(transitStale(KTX, gj, busan)).toBe(true);   // 앞 블록이 서울에서 경주로 바뀜
    expect(transitStale(KTX, seoul, gj)).toBe(true);
    expect(transitStale(null, seoul, busan)).toBe(false);
  });

  it('응답의 toRegionIdx 를 블록 uid 로 바꾸고, 저장 때는 다시 위치로', () => {
    const days = [[block(SEOUL, 1), block(BUSAN, 2)], [block(BUSAN, 3), block(GYEONGJU, 4)]];
    const byUid = transitsByBlock(days, [{ ...KTX, toRegionIdx: 1 }, { mode: 'CAR', toRegionIdx: 3, fare: 4800 }]);
    expect(Object.keys(byUid)).toEqual([days[0][1].uid, days[1][1].uid]);

    const links = days.map((bs, d) => bs.map((_, b) => prevBlock(days, d, b)));
    expect(transitFareTotal(byUid, links, days)).toBe(54400 + 4800);

    const body = buildPlanBody({ title: 't', startDate: '2026-12-01', endDate: '2026-12-02', days, transits: byUid });
    expect(body.transits.map((t) => [t.toRegionIdx, t.mode])).toEqual([[1, 'TRAIN'], [3, 'CAR']]);
  });

  it('연결 카드가 사라진 블록(앞 블록과 같은 지역)의 교통편은 보내지 않는다', () => {
    const days = [[block(SEOUL, 1)], [block(SEOUL, 2)]]; // Day 2 서울은 "이어서" → 연결 카드 없음
    const body = buildPlanBody({ title: 't', startDate: '2026-12-01', endDate: '2026-12-02', days, transits: { [days[1][0].uid]: KTX } });
    expect(body.transits).toEqual([]);
  });
});
