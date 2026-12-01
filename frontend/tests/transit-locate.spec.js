import { describe, expect, it, vi } from 'vitest';

vi.mock('@/api/transit', () => ({ transitApi: { locate: vi.fn() } }));
const { transitApi } = await import('@/api/transit');
const { locateTransit, needsCoords } = await import('@/utils/transit');

const seoul = { items: [{ latitude: 37.57, longitude: 126.98 }] };
const busan = { items: [{ latitude: 35.16, longitude: 129.16 }] };

describe('역·공항 좌표', () => {
  it('시각 있는 교통편인데 좌표가 비면 다시 찾아야 한다', () => {
    expect(needsCoords({ mode: 'AIR', fromName: '김포국제공항', toName: '김해국제공항' })).toBe(true);
    expect(needsCoords({ mode: 'AIR', fromName: 'a', toName: 'b', fromLat: 1, fromLng: 1, toLat: 2, toLng: 2 })).toBe(false);
    expect(needsCoords({ mode: 'CAR' })).toBe(false); // 근교 이동은 역이 없다
    expect(needsCoords(null)).toBe(false);
  });

  it('비어 있는 쪽만 찾고, 블록 장소 근처를 기준으로 묻는다', async () => {
    transitApi.locate.mockReset();
    transitApi.locate.mockResolvedValue({ found: true, lat: 35.17, lng: 128.95 });
    const t = await locateTransit({ mode: 'AIR', fromName: '김포', toName: '김해', fromLat: 37.56, fromLng: 126.8 }, seoul, busan);

    expect(transitApi.locate).toHaveBeenCalledTimes(1);
    expect(transitApi.locate).toHaveBeenCalledWith({ mode: 'AIR', name: '김해', lat: 35.16, lng: 129.16 });
    expect(t).toMatchObject({ fromLat: 37.56, toLat: 35.17, toLng: 128.95 });
  });

  it('못 찾거나 실패하면 좌표 없이 (교통편은 그대로)', async () => {
    transitApi.locate.mockReset();
    transitApi.locate.mockResolvedValueOnce({ found: false }).mockRejectedValueOnce(new Error('net'));
    const t = await locateTransit({ mode: 'TRAIN', fromName: '서울', toName: '부산', carrier: 'KTX' }, seoul, busan);

    expect(t).toMatchObject({ carrier: 'KTX', fromLat: null, toLat: null });
    expect(needsCoords(t)).toBe(true);
  });
});
