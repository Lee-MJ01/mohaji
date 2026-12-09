import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';

vi.mock('@/api/transit', () => ({
  transitApi: { stations: vi.fn(), locate: vi.fn(), routes: vi.fn(), timetable: vi.fn() },
}));
vi.mock('@/api/routes', () => ({ routesApi: { options: vi.fn() } }));

import { transitApi } from '@/api/transit';
import { useAuthStore } from '@/stores/auth';
import TransitPicker from '@/components/plan/TransitPicker.vue';

const block = (name) => ({ uid: name, name, sidoCode: 1, items: [{ uid: `${name}-i`, title: name, latitude: 37, longitude: 127 }] });

async function open() {
  const pinia = createPinia();
  useAuthStore(pinia).user = { userId: 'member' };
  const w = mount(TransitPicker, {
    props: { fromBlock: block('서울'), toBlock: block('부산'), date: '2026-12-20' },
    global: { plugins: [pinia] },
  });
  await flushPromises();
  return w;
}
const btn = (w, text) => w.findAll('button').find((b) => b.text().includes(text));

describe('TransitPicker 시간표 실패 화면', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    transitApi.stations.mockResolvedValue({ live: true, stations: [{ id: 'S1', name: '서울역', recommended: true }] });
    transitApi.routes.mockResolvedValue({ pairs: [], live: true });
  });

  it('시간표 요청이 실패하면 다시 불러오기·직접 입력 버튼이 보이고, 다시 불러오기는 재요청한다', async () => {
    transitApi.timetable.mockRejectedValueOnce(new Error('502')).mockResolvedValueOnce({ live: true, options: [] });
    const w = await open();
    await btn(w, '시간표 보기').trigger('click');
    await flushPromises();
    expect(transitApi.timetable).toHaveBeenCalledTimes(1);
    const retryBar = w.find('.transit-retry');
    expect(retryBar.exists()).toBe(true);
    expect(btn(retryBar, '다시 불러오기')).toBeTruthy();
    expect(btn(retryBar, '직접 입력할게요')).toBeTruthy();

    await btn(retryBar, '다시 불러오기').trigger('click');
    await flushPromises();
    expect(transitApi.timetable).toHaveBeenCalledTimes(2);
    expect(w.find('.transit-retry').exists()).toBe(false);
  });

  it('실패 영역의 직접 입력할게요를 누르면 직접 입력 폼이 열리고 실패 버튼이 사라진다', async () => {
    transitApi.timetable.mockRejectedValue(new Error('502'));
    const w = await open();
    await btn(w, '시간표 보기').trigger('click');
    await flushPromises();
    const retryBar = w.find('.transit-retry');
    expect(retryBar.exists()).toBe(true);
    await btn(retryBar, '직접 입력할게요').trigger('click');
    expect(w.find('.transit-retry').exists()).toBe(false);
    expect(w.find('.transit-manual').exists()).toBe(true);
  });
});
