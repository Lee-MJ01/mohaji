import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const push = vi.fn();
const route = { fullPath: '/ai', query: {} };
vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
  useRoute: () => route,
}));
vi.mock('@/api/ai', () => ({ aiApi: { saveDraftAsPlan: vi.fn() } }));
vi.mock('@/api/http', () => ({ default: { post: vi.fn() } }));

import DraftCard from '@/components/ai/DraftCard.vue';
import { aiApi } from '@/api/ai';
import http from '@/api/http';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { todayInKorea } from '@/utils/tripRequest';

const draft = { draftId: 'd-1', title: '부산 여행', days: [] };
const undated = {
  ...draft, undated: true, startDate: null, endDate: null,
  days: [1, 2, 3].map((dayNo) => ({ dayNo, date: null, weather: null, items: [] })),
};

function build(loggedIn, currentDraft = draft) {
  const pinia = createPinia();
  setActivePinia(pinia);
  useAuthStore().user = loggedIn ? { userId: 'u' } : null;
  const wrapper = mount(DraftCard, {
    props: { draft: currentDraft },
    global: { plugins: [pinia], stubs: { 'router-link': { props: ['to'], template: '<a class="rl" :data-id="to.params.id"><slot /></a>' } } },
  });
  return { wrapper, toast: useToastStore() };
}
const saveBtn = (w) => w.find('.ai-draft-foot button');

describe('DraftCard 저장', () => {
  beforeEach(() => { vi.clearAllMocks(); route.query = {}; });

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

  it('날짜 미정 초안은 일차만 표시하고 시작일을 고른 뒤 저장한다', async () => {
    aiApi.saveDraftAsPlan.mockResolvedValue({ planId: 8 });
    const { wrapper } = build(true, undated);
    expect(wrapper.text()).toContain('📅 날짜 미정 · 2박 3일');
    expect(wrapper.findAll('.ai-day-h').map((h) => h.text())).toEqual(['1일차', '2일차', '3일차']);
    await saveBtn(wrapper).trigger('click');
    expect(aiApi.saveDraftAsPlan).not.toHaveBeenCalled();
    const input = wrapper.get('input[type=date]');
    expect(input.attributes('min')).toBe(todayInKorea());
    expect(wrapper.get('form label').attributes('for')).toBe(input.attributes('id'));
    const confirm = wrapper.get('button[type=submit]');
    expect(confirm.element.disabled).toBe(true);
    await input.setValue('2000-01-01');
    expect(confirm.element.disabled).toBe(true);
    await input.setValue(todayInKorea());
    expect(confirm.element.disabled).toBe(false);
    await wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(aiApi.saveDraftAsPlan).toHaveBeenCalledWith('d-1', todayInKorea());
    expect(wrapper.get('a.rl').attributes('data-id')).toBe('8');
  });

  it('날짜 미정 초안을 여행방에 제안하면 여행방 날짜를 쓰는 제안 API를 호출한다', async () => {
    route.query = { roomId: 'r-1' };
    const { wrapper } = build(true, undated);
    await saveBtn(wrapper).trigger('click');
    await flushPromises();
    expect(wrapper.find('input[type=date]').exists()).toBe(false);
    expect(http.post).toHaveBeenCalledWith('/rooms/r-1/proposals', { draftId: 'd-1' });
    expect(aiApi.saveDraftAsPlan).not.toHaveBeenCalled();
  });

  it('뉴스 출처 제목을 대괄호로 본문에 넣지 않고 작은 출처: 뉴스 링크와 툴팁으로 분리한다', () => {
    const withIssue = {
      ...draft,
      issues: [
        {
          kind: 'RECOMMEND',
          target: '부산 겨울 온천',
          reason: '겨울 여행으로 온천과 야경이 잘 어울려요.',
          source: { type: 'NEWS', newsId: 1, link: 'https://news.example.com/1', title: '온천·미식·야경으로 즐기는 부산의 겨울' },
        },
        {
          kind: 'AVOID',
          target: '공사 구간',
          reason: '도로 정비로 혼잡해요.',
          source: { type: 'NEWS', newsId: 2, link: 'https://news.example.com/2', title: '부산 도로 공사 안내' },
        },
      ],
    };
    const { wrapper } = build(true, withIssue);

    expect(wrapper.text()).not.toContain('[온천·미식·야경으로 즐기는 부산의 겨울]');
    expect(wrapper.text()).not.toContain('[부산 도로 공사 안내]');
    const links = wrapper.findAll('.ai-issue-source');
    expect(links).toHaveLength(2);
    expect(links[0].text()).toBe('출처: 뉴스');
    expect(links[0].attributes('title')).toBe('부산 도로 공사 안내');
    expect(links[0].attributes('href')).toBe('https://news.example.com/2');
    expect(links[1].text()).toBe('출처: 뉴스');
    expect(links[1].attributes('title')).toBe('온천·미식·야경으로 즐기는 부산의 겨울');
    expect(links[1].attributes('href')).toBe('https://news.example.com/1');
  });
});
