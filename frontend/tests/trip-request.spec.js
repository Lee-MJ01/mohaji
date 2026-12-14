import { describe, expect, it } from 'vitest';
import { buildTripMessage, lastTripDate, TRIP_MESSAGE_MAX, tripFormPrefill, tripNights } from '@/utils/tripRequest';

const busan = { sidoName: '부산' };

describe('양식 질문 문장', () => {
  it('동행과 교통수단이 여러 개면 선택을 비우고 명시한 장소만 옮긴다', () => {
    const text = '부산 2박 3일, 친구 또는 가족, 자동차 또는 대중교통. 꼭 넣을 곳: 해운대 해수욕장, 광안리.';
    expect(tripFormPrefill(text, [{ sidoCode: 6, ...busan }])).toMatchObject({
      companion: '', transport: '', places: '해운대 해수욕장, 광안리',
    });
  });

  it('정해진 날짜와 지역, 선택 항목을 자연스럽게 이어 준다', () => {
    const text = buildTripMessage({
      dateMode: 'dated', startDate: '2026-12-20', endDate: '2026-12-22',
      people: 2, companion: '친구', styles: ['바다', '맛집'], transport: '대중교통',
      places: '감천문화마을, 국제시장, ', budget: 300_000, note: '걷는 건 적게.',
    }, { ...busan, gugunName: '해운대구' });
    expect(text).toBe('부산 해운대구로 2026-12-20~2026-12-22 2박 3일 여행 일정 짜 줘. 2명, 친구와 가요. 바다·맛집 좋아해요. 대중교통으로 다녀요. 꼭 넣을 곳: 감천문화마을, 국제시장. 1인 예산 30만 원. 요청: 걷는 건 적게.');
  });

  it('날짜 미정 당일은 비어 있는 선택 항목 없이 보낸다', () => {
    expect(buildTripMessage({ dateMode: 'undated', nights: 0 }, busan))
      .toBe('부산으로 날짜는 미정인 당일 여행 일정 짜 줘.');
  });

  it('지역 추천을 요청하며 정한 날짜가 있으면 그 기간을 보낸다', () => {
    expect(buildTripMessage({
      recommend: true, dateMode: 'dated', startDate: '2026-12-31', endDate: '2027-01-01',
      people: 2, styles: ['바다', '맛집'], companion: '가족',
    }, busan)).toBe('여행지는 아직 못 정했어요. 바다·맛집 좋아하는 2명에게 맞는 국내 여행지를 추천하고, 가장 잘 맞는 곳으로 2026-12-31~2027-01-01 1박 2일 일정을 짜 줘. 가족과 가요.');
    expect(buildTripMessage({ recommend: true, people: 2 }))
      .toContain('가장 잘 맞는 곳으로 날짜 미정 1박 2일 일정을 짜 줘.');
    expect(lastTripDate('2026-12-31')).toBe('2027-01-09');
    expect(tripNights('2026-12-31', '2027-01-09')).toBe(9);
  });

  it('긴 입력은 500자 안에서 필수 조건과 예산을 유지한다', () => {
    const text = buildTripMessage({
      nights: 2, places: ['가'.repeat(510), '을'.repeat(320), '세 번째'].join(', '),
      budget: 300_000, note: '🌊'.repeat(120),
    }, busan);
    expect(text.length).toBeLessThanOrEqual(TRIP_MESSAGE_MAX);
    expect(text).toContain('부산으로 날짜는 미정인 2박 3일 여행 일정 짜 줘.');
    expect(text).toContain('세 번째. 1인 예산 30만 원. 요청:');
    expect(text).not.toMatch(/[\uD800-\uDBFF]\./);
  });
});
