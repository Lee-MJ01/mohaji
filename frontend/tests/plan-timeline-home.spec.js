import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import PlanTimeline from '@/components/plan/PlanTimeline.vue';
import { linksByUid, withEndpoints } from '@/utils/plan';

// 시간표 보기에 출발지·귀가지 🏠 줄 (끌 수 없음)
const HOME = { name: '해운대 숙소', lat: 35.16, lng: 129.16, sidoCode: 6, gugunCode: null, kind: 'HOME', sidoName: '부산' };
const spot = (uid, title) => ({ uid, title, attractionNo: 1, areaCode: 6, siGunGuCode: null, latitude: 35.1, longitude: 129.0 });
const days = [[{ uid: 'b1', sidoCode: 6, gugunCode: null, name: '부산', mode: null, items: [spot('i1', '광안리'), spot('i2', '다대포')] }]];

describe('PlanTimeline — 출발지·귀가지', () => {
  it('🏠 출발·귀가 줄을 보여 주고 끌기 대상이 아니다', () => {
    const aug = withEndpoints(days, { origin: HOME });
    const links = aug.map((bs) => bs.map((b) => linksByUid(aug)[b.uid]));
    const schedule = {
      items: {
        '@origin': { arrive: 540, depart: 540, stay: 0, wait: 0 },
        i1: { arrive: 600, depart: 660, stay: 60, wait: 0 },
        i2: { arrive: 700, depart: 760, stay: 60, wait: 0 },
        '@return': { arrive: 800, depart: 800, stay: 0, wait: 0 },
      },
      blocks: {}, days: [{ start: 540 }],
    };
    const w = mount(PlanTimeline, { props: { days: aug, schedule, links, labels: ['12.20 (일)'] } });
    const homes = w.findAll('.tl-box.home');
    expect(homes.map((h) => h.text())).toEqual([
      expect.stringContaining('🏠 출발 · 해운대 숙소'),
      expect.stringContaining('🏠 귀가 · 해운대 숙소'),
    ]);
    expect(homes[0].text()).toContain('09:00 출발');
    expect(homes[1].text()).toContain('13:20 도착');
    expect(w.findAll('.tl-box.place')).toHaveLength(2); // 🏠 는 장소 칸(끌기)이 아니다
  });
});
