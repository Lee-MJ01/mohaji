import { describe, expect, it } from 'vitest';
import { areaText, fmtDate, fmtRelative, fmtShort, won } from '@/utils/format';
import { typeName } from '@/utils/constants';
import { haversineKm } from '@/utils/geo';

describe('format', () => {
  it('날짜를 점으로 구분해 보여 준다', () => {
    expect(fmtDate('2026-11-24T10:00:00')).toBe('2026.11.24');
    expect(fmtShort('2026-11-24')).toBe('11.24');
    expect(fmtDate(null)).toBe('');
  });

  it('금액에 원 표시와 천 단위 구분을 붙인다', () => {
    expect(won(12000)).toBe('₩12,000');
    expect(won(null)).toBe('₩0');
  });

  it('상대 시간을 계산한다', () => {
    const now = new Date('2026-11-24T12:00:00').getTime();
    expect(fmtRelative('2026-11-24T11:30:00', now)).toBe('30분 전');
    expect(fmtRelative('2026-11-24T09:00:00', now)).toBe('3시간 전');
    expect(fmtRelative('2026-11-23T10:00:00', now)).toBe('어제');
    expect(fmtRelative('2026-11-01T10:00:00', now)).toBe('2026.11.01');
  });

  it('지역 이름은 있는 값만 이어 붙인다', () => {
    expect(areaText({ sidoName: '부산', gugunName: '해운대구' })).toBe('부산 해운대구');
    expect(areaText({ sidoName: '부산' })).toBe('부산');
  });

  it('콘텐츠 유형 이름을 찾고 모르면 기타', () => {
    expect(typeName(12)).toBe('관광지');
    expect(typeName('32')).toBe('숙박');
    expect(typeName(999)).toBe('기타');
  });

  it('서울-부산 직선거리는 약 325km', () => {
    const d = haversineKm([37.5665, 126.978], [35.1796, 129.0756]);
    expect(d).toBeGreaterThan(320);
    expect(d).toBeLessThan(330);
  });
});
