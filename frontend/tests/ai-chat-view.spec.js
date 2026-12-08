import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/api/ai', () => ({
  aiApi: { listConversations: vi.fn(), getConversation: vi.fn() },
  streamChat: vi.fn(),
}));
vi.mock('@/api/regions', () => ({
  regionsApi: { sidos: vi.fn() },
}));

import { aiApi, streamChat } from '@/api/ai';
import { regionsApi } from '@/api/regions';
import { useAuthStore } from '@/stores/auth';
import AiChatView from '@/views/ai/AiChatView.vue';

const guestKey = 'enjoytrip.aiGuestConv';

async function openAi(query = {}, loggedIn = false) {
  const pinia = createPinia();
  if (loggedIn) useAuthStore(pinia).user = { userId: 'member' };
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { name: 'ai', path: '/ai', component: AiChatView },
      { name: 'login', path: '/members/login', component: { template: '<div />' } },
    ],
  });
  await router.push({ name: 'ai', query });
  const wrapper = mount(AiChatView, {
    global: { plugins: [pinia, router], stubs: { DraftCard: true } },
  });
  await flushPromises();
  return { wrapper, router };
}

describe('AI 화면 이어가기', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    sessionStorage.clear();
    aiApi.listConversations.mockResolvedValue([]);
    regionsApi.sidos.mockResolvedValue([{ sidoCode: 6, sidoName: '부산' }]);
  });

  it('비회원 대화 번호를 기억하고 로그인 후 같은 대화를 다시 연다', async () => {
    streamChat.mockImplementation(async (request, onEvent) => {
      onEvent('conversation', { id: 'guest-chat' });
      onEvent('answer', { text: '즐거운 부산 여행이 될 거예요.' });
    });
    const guest = await openAi();
    await guest.wrapper.get('textarea').setValue('부산에 가요.');
    await guest.wrapper.get('form').trigger('submit');
    await flushPromises();
    expect(sessionStorage.getItem(guestKey)).toBe('guest-chat');
    guest.wrapper.unmount();

    aiApi.listConversations.mockResolvedValue([{ conversationId: 'guest-chat', title: '부산 여행' }]);
    aiApi.getConversation.mockResolvedValue({ messages: [{ role: 'user', content: '부산에 가요.' }] });
    const member = await openAi({}, true);
    expect(aiApi.getConversation).toHaveBeenCalledExactlyOnceWith('guest-chat');
    expect(member.wrapper.text()).toContain('부산에 가요.');
    expect(sessionStorage.getItem(guestKey)).toBeNull();
    member.wrapper.unmount();
  });

  it('취향 질문은 한 번 보내고 주소를 정리한다', async () => {
    const question = '내 취향에 맞는 여행지를 찾아 줘';
    const { wrapper, router } = await openAi({ q: question, send: '1' }, true);
    expect(streamChat).toHaveBeenCalledExactlyOnceWith(
      { conversationId: '', message: question },
      expect.any(Function),
      expect.any(AbortSignal),
    );
    expect(router.currentRoute.value.fullPath).toBe('/ai');
    wrapper.unmount();

    const reopened = await openAi(router.currentRoute.value.query, true);
    expect(streamChat).toHaveBeenCalledTimes(1);
    reopened.wrapper.unmount();
  });

  it('주소로 양식을 열고, 제출하면 기존 대화에 질문 말풍선을 보탠다', async () => {
    aiApi.listConversations.mockResolvedValue([{ conversationId: 'c1', title: '이어갈 대화' }]);
    aiApi.getConversation.mockResolvedValue({ messages: [{ role: 'user', content: '이전 질문' }] });
    sessionStorage.setItem(guestKey, 'c1');
    streamChat.mockImplementation(async (_request, onEvent) => {
      onEvent('answer', { text: '일정을 만들었어요.' });
    });
    const { wrapper } = await openAi({ mode: 'form' }, true);
    const formTab = wrapper.get('#ai-tab-form');
    const chatTab = wrapper.get('#ai-tab-chat');
    expect(formTab.attributes('aria-selected')).toBe('true');
    await chatTab.trigger('click');
    await formTab.trigger('click');
    expect(wrapper.text()).toContain('이전 질문');
    await wrapper.get('input[name=recommend]').setValue(true);
    await wrapper.get('.trip-form').trigger('submit');
    await flushPromises();
    expect(chatTab.attributes('aria-selected')).toBe('true');
    expect(streamChat).toHaveBeenCalledExactlyOnceWith({
      conversationId: 'c1',
      message: expect.stringContaining('가장 잘 맞는 곳으로 날짜 미정 1박 2일 일정을 짜 줘.'),
    }, expect.any(Function), expect.any(AbortSignal));
    expect(wrapper.findAll('.ai-msg.user').map((turn) => turn.text())).toEqual([
      '이전 질문', expect.stringContaining('여행지는 아직 못 정했어요.'),
    ]);
    wrapper.unmount();
  });

  it('대화가 비어 있는 양식 탭에서는 위쪽 대화 영역을 줄여 양식이 바로 보이게 한다', async () => {
    const { wrapper } = await openAi({ mode: 'form' }, false);
    expect(wrapper.get('.ai-log').classes()).toContain('is-compact');
    expect(wrapper.find('.ai-empty').exists()).toBe(false);

    await wrapper.get('#ai-tab-chat').trigger('click');
    expect(wrapper.get('.ai-log').classes()).not.toContain('is-compact');
    expect(wrapper.find('.ai-empty').exists()).toBe(true);
    wrapper.unmount();
  });
});
