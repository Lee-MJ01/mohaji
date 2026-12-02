import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const push = vi.fn();
vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
  useRoute: () => ({ fullPath: '/ai' }),
}));
vi.mock('@/api/ai', () => ({ aiApi: { saveDraftAsPlan: vi.fn() } }));

import DraftCard from '@/components/ai/DraftCard.vue';
import { aiApi } from '@/api/ai';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';

const draft = { draftId: 'd-1', title: '부산 여행', days: [] };

function build(loggedIn) {
  const pinia = createPinia();
  setActivePinia(pinia);
  useAuthStore().user = loggedIn ? { userId: 'u' } : null;
  const wrapper = mount(DraftCard, {
    props: { draft },
    global: { plugins: [pinia], stubs: { 'router-link': { props: ['to'], template: '<a class="rl" :data-id="to.params.id"><slot /></a>' } } },
  });
  return { wrapper, toast: useToastStore() };
}
const saveBtn = (w) => w.find('.ai-draft-foot button');

describe('DraftCard 저장', () => {
  beforeEach(() => { vi.clearAllMocks(); });

  it('저장 성공 : 1번만 호출하고 계획 열기 링크를 보여 준다', async () => {
    let resolve;
    aiApi.saveDraftAsPlan.mockReturnValue(new Promise((r) => { resolve = r; }));
    const { wrapper, toast } = build(true);
    await saveBtn(wrapper).trigger('click');
    expect(saveBtn(wrapper).text()).toBe('저장하는 중…');
    expect(saveBtn(wrapper).attributes('disabled')).toBeDefined();
    await saveBtn(wrapper).trigger('click');
    resolve({ planId: 7, message: '여행 계획으로 저장했어요.' });
    await flushPromises();
    expect(aiApi.saveDraftAsPlan).toHaveBeenCalledTimes(1);
    expect(aiApi.saveDraftAsPlan).toHaveBeenCalledWith('d-1');
    const link = wrapper.find('a.rl');
    expect(link.text()).toBe('계획 열기');
    expect(link.attributes('data-id')).toBe('7');
    expect(wrapper.text()).toContain('저장했어요');
    expect(toast.items[0].message).toBe('여행 계획으로 저장했어요');
  });

  it('저장 실패 : 서버 메시지를 알리고 버튼을 다시 켠다', async () => {
    aiApi.saveDraftAsPlan.mockRejectedValue(new Error('이미 저장된 초안이에요.'));
    const { wrapper, toast } = build(true);
    await saveBtn(wrapper).trigger('click');
    await flushPromises();
    expect(toast.items[0]).toMatchObject({ message: '이미 저장된 초안이에요.', type: 'err' });
    expect(saveBtn(wrapper).text()).toBe('여행 계획으로 저장');
    expect(saveBtn(wrapper).attributes('disabled')).toBeUndefined();
  });

  it('비로그인 : 로그인 화면으로 보낸다', async () => {
    const { wrapper } = build(false);
    expect(saveBtn(wrapper).text()).toBe('로그인하고 저장');
    await saveBtn(wrapper).trigger('click');
    expect(push).toHaveBeenCalledWith({ name: 'login', query: { redirect: '/ai' } });
    expect(aiApi.saveDraftAsPlan).not.toHaveBeenCalled();
  });
});
