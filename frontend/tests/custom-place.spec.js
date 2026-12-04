import { describe, expect, it } from 'vitest';
import { buildPlanBody, isCustom, itemFromPlace, kakaoPlaceUrl, newBlock, placeKey, placeRegionName, samePlace } from '@/utils/plan';
import { OpError, applyOp } from '@/utils/planOps';

/** /api/places 결과 모양 */
const RESULT = {
  kakaoId: '26338954', name: '힐튼호텔 경주', addr: '경북 경주시 보문로 484-7', lat: 35.84, lng: 129.28,
  sidoCode: 35, gugunCode: 2, sidoName: '경상북도', gugunName: '경주시', category: '호텔', kind: 'HOTEL', distance: 300,
};

describe('직접 고른 위치 (3-1)', () => {
  it('결과 → 장소 : 숙소는 숙박 유형(32)·자동 고정, 지역 키·블록은 place 코드로', () => {
    const it1 = itemFromPlace(RESULT);
    expect(it1.attractionNo).toBeNull();
    expect(it1.place).toEqual({ name: '힐튼호텔 경주', addr: '경북 경주시 보문로 484-7', lat: 35.84, lng: 129.28, sidoCode: 35, gugunCode: 2, kind: 'HOTEL', kakaoId: '26338954' });
    expect(it1.contentTypeId).toBe(32);
    expect(it1.pinned).toBe(true);
    expect(isCustom(it1)).toBe(true);
    expect(placeKey(it1)).toBe('35-2');
    expect(placeRegionName(it1)).toBe('경주시');
    expect(newBlock(it1)).toMatchObject({ sidoCode: 35, gugunCode: 2, name: '경주시' });

    const plain = itemFromPlace(RESULT, 'PLACE');
    expect(plain.contentTypeId).toBeNull();
    expect(plain.pinned).toBe(false);
    expect(plain.place.kind).toBe('PLACE');
  });

  it('지역 키는 표시 값보다 place 가 우선 (op 로 받은 장소도 같은 결과)', () => {
    expect(placeKey({ place: { sidoCode: 1, gugunCode: 23 }, areaCode: 35, siGunGuCode: 2 })).toBe('1');
  });

  it('카카오맵 링크 · 같은 곳 판별', () => {
    const a = itemFromPlace(RESULT);
    expect(kakaoPlaceUrl(a)).toBe('https://place.map.kakao.com/26338954');
    expect(kakaoPlaceUrl(itemFromPlace({ ...RESULT, kakaoId: null }))).toBeNull();
    expect(samePlace(a, itemFromPlace({ ...RESULT, name: '다른 이름' }))).toBe(true); // 카카오 ID 같음
    const p1 = itemFromPlace({ ...RESULT, kakaoId: null });
    expect(samePlace(p1, itemFromPlace({ ...RESULT, kakaoId: null, lat: 35.84003 }))).toBe(true); // 약 3m
    expect(samePlace(p1, itemFromPlace({ ...RESULT, kakaoId: null, lat: 35.85 }))).toBe(false);
    expect(samePlace(p1, { attractionNo: 1 })).toBe(false);
  });

  it('저장 본문 : 직접 위치는 attractionNo 없이 place 로', () => {
    const custom = { ...itemFromPlace(RESULT), uid: 'u2' };
    const attr = { uid: 'u1', attractionNo: 64111, areaCode: 35, siGunGuCode: 2 };
    const body = buildPlanBody({
      title: 't', startDate: '2026-12-20', endDate: '2026-12-20', days: [[{ uid: 'b1', sidoCode: 35, gugunCode: 2, items: [attr, custom] }]], transits: {},
    });
    expect(body.items[0]).toMatchObject({ attractionNo: 64111, place: null });
    expect(body.items[1]).toMatchObject({ attractionNo: null, place: custom.place, pinned: true });
  });

  it('편집기 상태에서 이름 바꾸기는 표시 이름(title)도 같이', () => {
    const it1 = { ...itemFromPlace(RESULT), uid: 'u1' };
    const doc = { days: [[{ uid: 'b1', sidoCode: 35, gugunCode: 2, items: [it1] }]], transits: {}, dayStarts: [null] };
    const next = applyOp(doc, { type: 'UPDATE_ITEM', uid: 'u1', set: { placeName: '  우리 숙소 ' } });
    const got = next.days[0][0].items[0];
    expect(got.title).toBe('우리 숙소');
    expect(got.place.name).toBe('우리 숙소');
    expect(it1.place.name).toBe('힐튼호텔 경주'); // 원본 그대로
    expect(() => applyOp(doc, { type: 'ADD_ITEM', item: { ...itemFromPlace({ ...RESULT, lat: 48 }), uid: 'u9' }, to: { blockUid: 'b1', afterUid: null } }))
      .toThrow(OpError);
  });
});
