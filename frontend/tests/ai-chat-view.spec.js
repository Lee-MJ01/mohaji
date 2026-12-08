import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/api/ai', () => ({
  aiApi: { listConversations: vi.fn(), getConversation: vi.fn() },
  streamChat: vi.fn(),
}));

import { aiApi, streamChat } from '@/api/ai';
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
});
