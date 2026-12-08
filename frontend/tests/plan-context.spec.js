import { describe, expect, it } from 'vitest';
import { buildPlanContext, pickToAttraction } from '@/utils/planContext';

describe('buildPlanContext', () => {
  it('활성 지역·기간·현재 일차 날짜·담긴 장소·기본 이동 수단·인원 정보를 요약한다', () => {
    const state = {
      startDate: '2026-12-20',
      defaultMode: 'TRANSIT',
      activeUid: 'b2',
      days: [
        [{ uid: 'b1', name: '부산', items: [{ title: '해운대' }] }],
        [{ uid: 'b2', name: '부산', items: [{ title: '흰여울문화마을' }, { title: '태종대' }] }],
        [],
      ],
    };

    const note = buildPlanContext(state, 1);

    expect(note).toBe(
      '부산 2박 3일, 지금 2일차(12/21). 2일차에 담긴 곳: 흰여울문화마을, 태종대. 기본 이동 대중교통. 인원 정보 없음.',
    );
    expect(note.length).toBeLessThanOrEqual(300);
  });

  it('빈 일정·자동차 모드·긴 장소 목록도 300자 이내로 정리한다', () => {
    const emptyState = { startDate: '', defaultMode: 'CAR', days: [[]] };
    expect(buildPlanContext(emptyState, 0)).toBe(
      '지역 미정 당일, 지금 1일차. 1일차는 아직 비어 있어요. 기본 이동 자동차. 인원 정보 없음.',
    );

    const many = Array.from({ length: 40 }, (_, i) => ({ title: `아주긴관광지이름${i + 1}호점` }));
    const longNote = buildPlanContext({
      startDate: '2026-12-20',
      defaultMode: 'WALK',
      days: [[{ uid: 'b1', name: '제주', items: many }]],
    }, 0);
    expect(longNote.length).toBeLessThanOrEqual(300);
    expect(longNote).toContain('기본 이동 도보.');
  });

  it('pickToAttraction이 추천 결과를 편집기 담기 형식으로 변환한다', () => {
    const a = pickToAttraction({
      attractionNo: 10,
      name: '광안리 카페',
      contentType: '음식점',
      image: 'https://example.com/a.jpg',
      lat: 35.15,
      lng: 129.11,
      addr: '부산 수영구',
      contentTypeId: 39,
      areaCode: 6,
      siGunGuCode: 12,
      sidoName: '부산광역시',
      gugunName: '수영구',
    });

    expect(a).toMatchObject({
      no: 10,
      title: '광안리 카페',
      contentTypeId: 39,
      firstImage1: 'https://example.com/a.jpg',
      latitude: 35.15,
      longitude: 129.11,
      areaCode: 6,
      siGunGuCode: 12,
      sidoName: '부산광역시',
      gugunName: '수영구',
    });
  });
});
