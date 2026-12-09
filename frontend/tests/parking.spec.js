import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { useAuthStore } from '@/stores/auth';
import { formatParkingDistance, formatParkingFee, isCarArrival, parkingMeta, sumNearestParking } from '@/utils/parking';
import RegionBlock from '@/components/plan/RegionBlock.vue';
import StopParking, { clearParkingCache } from '@/components/plan/StopParking.vue';

vi.mock('@/api/parking', () => ({
  parkingApi: { near: vi.fn() },
}));
vi.mock('@/api/routes', () => ({
  routesApi: { options: vi.fn().mockResolvedValue({ live: true, options: [] }) },
}));

import { parkingApi } from '@/api/parking';

describe('주차 요금 표시 포맷 유틸', () => {
  it('거리를 m·km 단위로 표시한다', () => {
    expect(formatParkingDistance(120)).toBe('120m');
    expect(formatParkingDistance(1250)).toBe('1.3km');
    expect(formatParkingDistance(null)).toBe('');
  });

  it('무료·유료(예상)·요금 정보 없음을 알맞게 표시한다', () => {
    expect(formatParkingFee({ fee: { free: true }, estimatedFee: 0 }, 120)).toBe('무료');
    expect(formatParkingFee({ fee: { free: false }, estimatedFee: 3000 }, 120)).toBe('예상 3,000원(2시간)');
    expect(formatParkingFee({ fee: { free: false }, estimatedFee: 1500 }, 90)).toBe('예상 1,500원(1시간 30분)');
    expect(formatParkingFee({ fee: null, estimatedFee: null }, 120)).toBe('요금 정보 없음');
    expect(parkingMeta({ distance: 120, fee: { free: false }, estimatedFee: 3000 }, 120)).toBe('120m · 예상 3,000원(2시간)');
  });

  it('자동차 구간 여부와 가장 가까운 주차장 예상 요금 합계를 계산한다', () => {
    const a = { uid: 'a', latitude: 37.57, longitude: 126.97 };
    const b = { uid: 'b', latitude: 37.58, longitude: 126.98 };
    const legs = { b: { res: { mode: 'TRANSIT' } } };
    expect(isCarArrival(a, 0, { legs, blockMode: null, defaultMode: 'CAR' })).toBe(true);
    expect(isCarArrival(b, 1, { legs, blockMode: null, defaultMode: 'CAR' })).toBe(false);
    expect(isCarArrival(b, 1, { legs: { b: { res: { mode: 'CAR' } } }, blockMode: 'TRANSIT', defaultMode: 'TRANSIT' })).toBe(true);

    const total = sumNearestParking(['a', 'c'], {
      a: { live: true, items: [{ estimatedFee: 3000 }, { estimatedFee: 5000 }] },
      b: { live: true, items: [{ estimatedFee: 2000 }] }, // 자동차 구간 목록에 없어 제외
      c: { live: true, items: [{ estimatedFee: null }] }, // 요금 없음 제외
    });
    expect(total).toEqual({ sum: 3000, count: 1 });
  });
});

describe('StopParking 컴포넌트', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    clearParkingCache();
    vi.clearAllMocks();
  });

  it('비로그인 상태에서는 서버를 호출하지 않고 로그인 안내 문구를 보여 준다', async () => {
    useAuthStore().user = null;
    const w = mount(StopParking, { props: { item: { uid: 'u1', latitude: 37.57, longitude: 126.97 }, stay: 120 } });
    await w.find('.parking-toggle').trigger('click');
    await flushPromises();
    expect(parkingApi.near).not.toHaveBeenCalled();
    expect(w.text()).toContain('로그인하면 주변 주차장과 주차비를 볼 수 있어요.');
  });

  it('펼칠 때만 조회하고 목록·출처·캐시·loaded 이벤트를 처리한다', async () => {
    useAuthStore().user = { userId: 'tester' };
    parkingApi.near.mockResolvedValue({
      live: true,
      items: [
        { name: '경복궁 주차장', distance: 120, lat: 37.579, lng: 126.979, placeUrl: 'https://place.map.kakao.com/1', fee: { free: false }, estimatedFee: 3000 },
        { name: '인근 무료 주차장', distance: 280, lat: 37.58, lng: 126.98, placeUrl: null, fee: { free: true }, estimatedFee: 0 },
      ],
    });
    const w = mount(StopParking, { props: { item: { uid: 'u1', latitude: 37.5796, longitude: 126.977 }, stay: 120 } });
    expect(parkingApi.near).not.toHaveBeenCalled();

    await w.find('.parking-toggle').trigger('click');
    await flushPromises();
    expect(parkingApi.near).toHaveBeenCalledTimes(1);
    expect(w.text()).toContain('경복궁 주차장');
    expect(w.text()).toContain('120m · 예상 3,000원(2시간)');
    expect(w.text()).toContain('무료');
    expect(w.text()).not.toContain('요금은 공공데이터에 있는 주차장만 보여 드려요.');
    expect(w.text()).toContain('공공데이터 전국주차장정보표준데이터');
    expect(w.emitted('loaded')[0][0]).toMatchObject({ uid: 'u1', live: true });

    // 접었다 다시 펼쳐도 캐시를 재사용한다
    await w.find('.parking-toggle').trigger('click');
    await w.find('.parking-toggle').trigger('click');
    await flushPromises();
    expect(parkingApi.near).toHaveBeenCalledTimes(1);
  });

  it('목록 전부 요금이 없을 때만 공공데이터 안내 한 줄을 출처 위에 보여 준다', async () => {
    useAuthStore().user = { userId: 'tester' };
    parkingApi.near.mockResolvedValue({
      live: true,
      items: [
        { name: '해운대 주차장', distance: 120, lat: 35.158, lng: 129.16, placeUrl: null, fee: null, estimatedFee: null },
        { name: '해운대 제2주차장', distance: 250, lat: 35.159, lng: 129.161, placeUrl: null, fee: null, estimatedFee: null },
      ],
    });
    const w = mount(StopParking, { props: { item: { uid: 'u3', latitude: 35.158, longitude: 129.16 }, stay: 60 } });
    await w.find('.parking-toggle').trigger('click');
    await flushPromises();
    expect(w.text()).toContain('요금 정보 없음');
    expect(w.text()).toContain('요금은 공공데이터에 있는 주차장만 보여 드려요.');
  });

  it('live=false 면 안내 문구를 보여 준다', async () => {
    useAuthStore().user = { userId: 'tester' };
    parkingApi.near.mockResolvedValue({ live: false, items: [] });
    const w = mount(StopParking, { props: { item: { uid: 'u2', latitude: 37.57, longitude: 126.97 }, stay: 60 } });
    await w.find('.parking-toggle').trigger('click');
    await flushPromises();
    expect(w.text()).toContain('지금은 주차장 정보를 불러올 수 없어요.');
  });
});

describe('RegionBlock 구간 수단 메뉴와 주차장 줄', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    useAuthStore().user = { userId: 'tester' };
  });

  it('구간 메뉴에서 수단 버튼을 누르면 leg-mode 를 내보내고 블록 기본과 같으면 null 로 보낸다', async () => {
    const a = { uid: 'a', title: '경복궁', latitude: 37.5796, longitude: 126.977, areaCode: 1 };
    const b = { uid: 'b', title: '광장시장', latitude: 37.5701, longitude: 126.9996, areaCode: 1 };
    const block = { uid: 'blk1', sidoCode: 1, gugunCode: null, name: '서울', mode: 'CAR', items: [a, b] };
    const legs = {
      b: {
        leg: { kind: 'inner', from: a, to: b, km: 2.3, mode: 'CAR', auto: true, choice: null },
        res: { mode: 'CAR', minutes: 12, meters: 3100, estimated: false, chosen: false },
      },
    };
    const w = mount(RegionBlock, {
      props: { d: 0, b: 0, block, link: { prev: null, same: false }, defaultMode: 'CAR', legs },
      global: { stubs: { Teleport: true } },
    });

    // 자동차 구간 장소에는 주차장 줄이 보이고, 구간 칩에 수단 아이콘이 앞에 붙는다
    expect(w.findAll('.parking-toggle')).toHaveLength(2);
    expect(w.find('button.leg').text()).toContain('🚗');

    await w.find('button.leg').trigger('click');
    await flushPromises();

    const modeButtons = w.findAll('.rp-tabs button');
    expect(modeButtons.map((btn) => btn.text())).toEqual(expect.arrayContaining([
      expect.stringContaining('🚗 자동차'),
      expect.stringContaining('🚇 대중교통'),
      expect.stringContaining('🚶 도보'),
    ]));

    // 대중교통 선택 → 'TRANSIT'
    const transitBtn = modeButtons.find((btn) => btn.text().includes('대중교통'));
    await transitBtn.trigger('click');
    expect(w.emitted('leg-mode')[0]).toEqual([0, 0, 1, 'TRANSIT']);

    // 블록 기본(CAR)과 같은 자동차 선택 → 상속(null)
    const carBtn = modeButtons.find((btn) => btn.text().includes('자동차'));
    await carBtn.trigger('click');
    expect(w.emitted('leg-mode')[1]).toEqual([0, 0, 1, null]);
  });

  it('대중교통 구간 장소에는 주차장 줄이 보이지 않는다', () => {
    const a = { uid: 'a', title: '경복궁', latitude: 37.5796, longitude: 126.977, areaCode: 1 };
    const b = { uid: 'b', title: '광장시장', latitude: 37.5701, longitude: 126.9996, areaCode: 1 };
    const block = { uid: 'blk1', sidoCode: 1, gugunCode: null, name: '서울', mode: null, items: [a, b] };
    const legs = {
      b: {
        leg: { kind: 'inner', from: a, to: b, km: 2.3, mode: 'TRANSIT', auto: true, choice: null },
        res: { mode: 'TRANSIT', minutes: 18, meters: 3100, estimated: false, chosen: false },
      },
    };
    const w = mount(RegionBlock, {
      props: { d: 0, b: 0, block, link: { prev: null, same: false }, defaultMode: 'TRANSIT', legs },
    });
    expect(w.findAll('.parking-toggle')).toHaveLength(0);
  });
});
