import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import TripRequestForm from '@/components/ai/TripRequestForm.vue';
import { regionsApi } from '@/api/regions';
import { useToastStore } from '@/stores/toast';
import { lastTripDate, todayInKorea } from '@/utils/tripRequest';

vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(), guguns: vi.fn() } }));

function build(props = {}) {
  const pinia = createPinia();
  setActivePinia(pinia);
  return mount(TripRequestForm, { props, attachTo: document.body, global: { plugins: [pinia] } });
}

beforeEach(() => {
  regionsApi.sidos.mockResolvedValue([{ sidoCode: 6, sidoName: '부산' }]);
  regionsApi.guguns.mockResolvedValue([{ gugunCode: 2, gugunName: '해운대구' }]);
});

describe('여행 요청 양식', () => {
  it('대화에서 동행, 이동 수단과 희망 장소까지 옮겨 다시 보낸다', async () => {
    const form = build({ chatRequest: '부산 2박 3일, 친구 3명, 대중교통, 해운대·광안리 일정 초안 짜 줘.' });
    await flushPromises();

    expect(form.get('select[name=sido]').element.value).toBe('6');
    expect(form.get('select[name=nights]').element.value).toBe('2');
    expect(form.get('input[name=people]').element.value).toBe('3');
    expect(form.get('input[name=places]').element.value).toBe('해운대, 광안리');
    const selected = form.findAll('button[aria-pressed=true]').map((button) => button.text());
    expect(selected).toEqual(['친구', '대중교통']);

    await form.trigger('submit');
    expect(form.emitted('submit')[0][0]).toBe(
      '부산으로 날짜는 미정인 2박 3일 여행 일정 짜 줘. 3명, 친구와 가요. 대중교통으로 다녀요. 꼭 넣을 곳: 해운대, 광안리.',
    );
    form.unmount();
  });

  it('지역이 비어 있으면 칸 아래 오류를 보이고 첫 오류에 초점을 준다', async () => {
    const form = build();
    await flushPromises();
    await form.trigger('submit');
    const sido = form.get('select[name=sido]');
    expect(sido.element).toBe(document.activeElement);
    expect(sido.attributes('aria-invalid')).toBe('true');
    const error = form.get('[role=alert]');
    expect(error.text()).toBe('어디로 갈지 골라 주세요.');
    expect(sido.attributes('aria-describedby')).toBe(error.attributes('id'));
    expect(form.emitted('submit')).toBeUndefined();
    form.unmount();
  });

  it('시도를 고르면 구군을 불러오고 기본 기간으로 바로 보낼 수 있다', async () => {
    const form = build();
    await flushPromises();
    const gugun = form.get('select[name=gugun]');
    expect(gugun.element.disabled).toBe(true);
    await form.get('select[name=sido]').setValue('6');
    await flushPromises();
    expect(regionsApi.guguns).toHaveBeenCalledWith(6);
    await gugun.setValue('2');
    await form.trigger('submit');
    expect(form.emitted('submit')[0][0]).toBe('부산 해운대구로 날짜는 미정인 1박 2일 여행 일정 짜 줘. 2명.');
    form.unmount();
  });

  it('지역 추천을 켜더라도 시작일과 최대 10일을 확인한다', async () => {
    const form = build();
    await form.get('[name=recommend]').setValue(true);
    expect(form.find('select[name=sido]').exists()).toBe(false);
    await form.get('input[value=dated]').setValue(true);
    const start = form.get('input[name=start]');
    const end = form.get('input[name=end]');
    await form.trigger('submit');
    expect(start.element).toBe(document.activeElement);
    await start.setValue(todayInKorea());
    await end.setValue('9999-12-31');
    await form.trigger('submit');
    expect(end.element).toBe(document.activeElement);
    expect(form.get('[role=alert]').text()).toBe('일정은 최대 10일까지 만들 수 있어요.');
    await end.setValue(lastTripDate(todayInKorea()));
    await form.trigger('submit');
    expect(form.emitted('submit')[0][0]).toContain('9박 10일 일정을 짜 줘.');
    form.unmount();
  });

  it('네 번째 스타일을 막고 답변 중에는 제출을 막는다', async () => {
    const form = build();
    await form.get('[name=recommend]').setValue(true);
    const chip = (label) => form.findAll('button[aria-pressed]').find((button) => button.text() === label);
    for (const label of ['바다', '맛집', '카페', '쇼핑']) await chip(label).trigger('click');
    expect(chip('쇼핑').attributes('aria-pressed')).toBe('false');
    expect(useToastStore().items[0].message).toBe('3개까지 고를 수 있어요.');
    await form.setProps({ disabled: true });
    expect(form.get('button[type=submit]').element.disabled).toBe(true);
    await form.trigger('submit');
    expect(form.emitted('submit')).toBeUndefined();
    form.unmount();
  });
});
