import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { useAuthStore } from '@/stores/auth';
import { newBlock } from '@/utils/plan';
import { buildManualTransit, sortByWant } from '@/utils/transitSort';
import TransitPicker from '@/components/plan/TransitPicker.vue';

vi.mock('@/api/transit', () => ({
  transitApi: {
    stations: vi.fn(),
    timetable: vi.fn(),
    routes: vi.fn(),
    locate: vi.fn().mockResolvedValue({ found: false }),
  },
}));

import { transitApi } from '@/api/transit';

describe('sortByWant', () => {
  it('빈 목록이나 배열이 아니면 빈 배열을 돌려준다', () => {
    expect(sortByWant([], '09:00')).toEqual([]);
    expect(sortByWant(null, '09:00')).toEqual([]);
  });

  it('같은 시각과 이후 편을 가까운 순으로, 이전 편은 그 뒤에 가까운 순으로 정렬한다', () => {
    const opts = [
      { id: 'early1', depTime: '2026-12-08T07:00:00' },
      { id: 'early2', depTime: '2026-12-08T08:40:00' },
      { id: 'exact', depTime: '2026-12-08T09:00:00' },
      { id: 'after1', depTime: '2026-12-08T09:25:00' },
      { id: 'after2', depTime: '2026-12-08T12:10:00' },
    ];
    expect(sortByWant(opts, '09:00').map((o) => o.id)).toEqual([
      'exact', 'after1', 'after2', 'early2', 'early1',
    ]);
  });

  it('원하는 시각 이후 편이 없으면 가장 가까운 이전 편이 맨 앞에 온다', () => {
    const opts = [
      { id: 'a', depTime: '2026-12-08T08:00:00' },
      { id: 'b', depTime: '2026-12-08T21:30:00' },
      { id: 'c', depTime: '2026-12-08T19:00:00' },
    ];
    expect(sortByWant(opts, '23:00').map((o) => o.id)).toEqual(['b', 'c', 'a']);
  });

  it('자정을 넘기는 다음 날 새벽 편을 이후 편으로 계산한다', () => {
    const opts = [
      { id: 'before', depTime: '2026-12-08T22:00:00' },
      { id: 'nearBefore', depTime: '2026-12-08T23:50:00' },
      { id: 'midnightAfter', depTime: '2026-12-09T00:15:00' },
    ];
    expect(sortByWant(opts, '23:55').map((o) => o.id)).toEqual([
      'midnightAfter', 'nearBefore', 'before',
    ]);
  });

  it('원하는 시각이 비어 있으면 원래 순서를 유지한다', () => {
    const opts = [{ id: '1', depTime: '2026-12-08T11:00:00' }, { id: '2', depTime: '2026-12-08T08:00:00' }];
    expect(sortByWant(opts, '').map((o) => o.id)).toEqual(['1', '2']);
  });
});

describe('buildManualTransit', () => {
  it('출발·도착 시각과 요금·이름으로 기존 transit 스냅샷 모양을 만든다', () => {
    const t = buildManualTransit({
      mode: 'TRAIN',
      fromKey: '1',
      toKey: '6',
      date: '2026-12-08',
      fromId: 'NAT010000',
      toId: 'NAT014445',
      fromName: '서울역',
      toName: '부산역',
      depTime: '09:10',
      arrTime: '11:45',
      fare: '59800',
      carrier: 'KTX',
    });
    expect(t).toEqual({
      mode: 'TRAIN',
      fromKey: '1',
      toKey: '6',
      fromId: 'NAT010000',
      toId: 'NAT014445',
      fromName: '서울역',
      toName: '부산역',
      carrier: 'KTX',
      vehicleNo: null,
      depTime: '2026-12-08T09:10:00',
      arrTime: '2026-12-08T11:45:00',
      minutes: 155,
      fare: 59800,
    });
  });

  it('도착 시각이 출발 시각보다 이르면 자정을 넘긴 다음 날 도착(+24시간)으로 계산한다', () => {
    const t = buildManualTransit({
      mode: 'EXPRESS',
      fromKey: '1',
      toKey: '6',
      date: '2026-12-08',
      fromName: '서울경부',
      toName: '부산',
      depTime: '23:20',
      arrTime: '01:35',
      fare: 38000,
      carrier: '심야우등',
    });
    expect(t.depTime).toBe('2026-12-08T23:20:00');
    expect(t.arrTime).toBe('2026-12-09T01:35:00');
    expect(t.minutes).toBe(135);
  });

  it('같은 시각이면 소요 시간 0분이고, 빈 요금·이름은 null로 처리한다', () => {
    const t = buildManualTransit({
      mode: 'TRAIN',
      fromKey: '1',
      toKey: '6',
      date: '2026-12-08',
      depTime: '10:00',
      arrTime: '10:00',
      fare: '',
      carrier: '   ',
    });
    expect(t.minutes).toBe(0);
    expect(t.fare).toBeNull();
    expect(t.carrier).toBeNull();
  });
});

describe('TransitPicker 컴포넌트 (가까운 시간순 · 직접 입력)', () => {
  const fromBlock = { ...newBlock({ areaCode: 1, sidoName: '서울' }), items: [{ uid: '1', title: '경복궁', latitude: 37.57, longitude: 126.97 }] };
  const toBlock = { ...newBlock({ areaCode: 6, sidoName: '부산' }), items: [{ uid: '2', title: '해운대', latitude: 35.15, longitude: 129.16 }] };

  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
  });

  it('live=false 이면 직접 입력이 펼쳐져 있고 저장 시 transit 스냅샷을 내보낸다', async () => {
    useAuthStore().user = { userId: 'tester' };
    transitApi.stations.mockResolvedValue({ live: false, stations: [] });

    const w = mount(TransitPicker, { props: { fromBlock, toBlock, date: '2026-12-10', wantTime: '14:00' } });
    await flushPromises();

    expect(w.text()).toContain('지금은 시간표를 불러올 수 없어요. 직접 입력해 주시면 일정에 반영돼요.');
    await w.find('#transit-station-from').setValue('서울역');
    await w.find('#transit-station-to').setValue('부산역');
    await w.find('#transit-manual-dep').setValue('14:10');
    await w.find('#transit-manual-arr').setValue('16:45');
    await w.find('#transit-manual-fare').setValue('59800');
    await w.find('#transit-manual-carrier').setValue('KTX');
    await w.find('form.transit-manual').trigger('submit');
    await flushPromises();

    expect(w.emitted('save')[0][0]).toMatchObject({
      mode: 'TRAIN',
      fromName: '서울역',
      toName: '부산역',
      carrier: 'KTX',
      depTime: '2026-12-10T14:10:00',
      arrTime: '2026-12-10T16:45:00',
      minutes: 155,
      fare: 59800,
    });
  });

  it('시간표를 원하는 시각에 가까운 순으로 정렬하고 가장 가까운 편 배지와 더 보기를 표시한다', async () => {
    useAuthStore().user = { userId: 'tester' };
    transitApi.stations.mockImplementation(({ sidoCode }) => Promise.resolve({
      live: true,
      stations: [{ id: sidoCode === 1 ? 'NAT010000' : 'NAT014445', name: sidoCode === 1 ? '서울' : '부산', recommended: true }],
    }));
    const options = [
      '07:00', '08:30', '09:40', '10:15', '10:40', '11:20', '12:00', '13:00', '14:30', '16:00',
    ].map((hm, idx) => ({
      mode: 'TRAIN',
      carrier: 'KTX',
      vehicleNo: String(idx + 1),
      depName: '서울',
      arrName: '부산',
      depTime: `2026-12-10T${hm}:00`,
      arrTime: `2026-12-10T${hm}:00`,
      minutes: 150,
      fare: 59800,
    }));
    transitApi.timetable.mockResolvedValue({ live: true, options, notice: null });

    const w = mount(TransitPicker, { props: { fromBlock, toBlock, date: '2026-12-10', wantTime: '10:00' } });
    await flushPromises();

    expect(w.find('#transit-want-time').element.value).toBe('10:00');
    await w.findAll('button').find((b) => b.text().includes('시간표 보기')).trigger('click');
    await flushPromises();

    const rows = w.findAll('.transit-row');
    expect(rows).toHaveLength(8);
    expect(rows[0].text()).toContain('⭐ 가장 가까운 편');
    expect(rows[0].text()).toContain('10:15');

    await w.find('.transit-more').trigger('click');
    expect(w.findAll('.transit-row')).toHaveLength(10);
  });

  it('Esc 를 누르면 창을 닫는다', async () => {
    useAuthStore().user = { userId: 'tester' };
    transitApi.stations.mockResolvedValue({ live: false, stations: [] });
    const w = mount(TransitPicker, { props: { fromBlock, toBlock, date: '2026-12-10', wantTime: '14:00' } });
    await flushPromises();
    await w.find('.modal-backdrop').trigger('keydown', { key: 'Escape' });
    expect(w.emitted('close')).toBeTruthy();
  });
});
