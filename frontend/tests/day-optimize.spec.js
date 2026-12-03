import { describe, expect, it } from 'vitest';
import { blockAnchors } from '@/utils/route';

const it_ = (uid, lat, lng, extra = {}) => ({ uid, latitude: lat, longitude: lng, ...extra });
const blk = (uid, items) => ({ uid, sidoCode: 6, gugunCode: null, items });

describe('blockAnchors — Day 최적화 앞뒤 위치', () => {
  const day1 = [blk('b1', [it_('a', 35.1, 129.0), it_('b', 35.2, 129.1)]), blk('b2', [it_('c', 35.8, 129.2), it_('d', 35.9, 129.3)])];

  it('교통편이 없으면 앞 블록 마지막 장소 → 시작, 다음 블록 첫 장소 → 끝', () => {
    expect(blockAnchors([day1], 0, 0)).toEqual({ start: null, end: { lat: 35.8, lng: 129.2 } });
    expect(blockAnchors([day1], 0, 1)).toEqual({ start: { lat: 35.2, lng: 129.1 }, end: null });
  });

  it('교통편이 있으면 도착역·출발역 (좌표가 없으면 null)', () => {
    const tr = { b2: { fromLat: 35.11, fromLng: 129.04, toLat: 35.79, toLng: 129.21 } };
    expect(blockAnchors([day1], 0, 0, tr).end).toEqual({ lat: 35.11, lng: 129.04 });
    expect(blockAnchors([day1], 0, 1, tr).start).toEqual({ lat: 35.79, lng: 129.21 });
    const noXY = { b2: { mode: 'TRAIN' } };
    expect(blockAnchors([day1], 0, 0, noXY).end).toBeNull();
    expect(blockAnchors([day1], 0, 1, noXY).start).toBeNull();
  });

  it('Day 첫 블록은 전날 마지막이 숙소일 때만 그 숙소에서', () => {
    const hotel = [blk('h', [it_('x', 35.0, 129.0), it_('y', 35.15, 129.05, { contentTypeId: 32 })])];
    const notHotel = [blk('h', [it_('y', 35.15, 129.05, { contentTypeId: 12 })])];
    expect(blockAnchors([hotel, day1], 1, 0).start).toEqual({ lat: 35.15, lng: 129.05 });
    expect(blockAnchors([notHotel, day1], 1, 0).start).toBeNull();
  });

  it('좌표 없는 장소는 건너뛰고, 없는 블록은 null', () => {
    const d = [blk('b1', [it_('a', 35.1, 129.0), it_('n', null, null)]), blk('b2', [it_('m', null, null), it_('c', 35.8, 129.2)])];
    expect(blockAnchors([d], 0, 1).start).toEqual({ lat: 35.1, lng: 129.0 });
    expect(blockAnchors([d], 0, 0).end).toEqual({ lat: 35.8, lng: 129.2 });
    expect(blockAnchors([d], 0, 5)).toEqual({ start: null, end: null });
  });
});
