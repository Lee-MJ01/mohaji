import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createMemoryHistory, createRouter } from 'vue-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { nextTick } from 'vue';

vi.mock('@/api/ai', () => ({
  aiApi: { listConversations: vi.fn(), getConversation: vi.fn(), roomBriefing: vi.fn() },
  streamChat: vi.fn(),
}));
vi.mock('@/api/regions', () => ({
  regionsApi: { sidos: vi.fn(), guguns: vi.fn().mockResolvedValue([]) },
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
    regionsApi.guguns.mockResolvedValue([]);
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
    await wrapper.get('select[name=nights]').setValue('1');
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

  it.each(['chat', 'form'])('%s 생성 실패 후 같은 조건으로 다시 보낸다', async (mode) => {
    streamChat.mockImplementationOnce(async (_request, onEvent) => {
      onEvent('conversation', { id: 'retry-chat' });
      onEvent('error', { message: '생성에 실패했어요.' });
    }).mockImplementationOnce(async (_request, onEvent) => {
      onEvent('answer', { text: '일정을 만들었어요.' });
    });
    const { wrapper } = await openAi({ mode });
    if (mode === 'form') {
      await wrapper.get('input[name=recommend]').setValue(true);
      await wrapper.get('.trip-form').trigger('submit');
    } else {
      await wrapper.get('#ai-message').setValue('부산 2박 3일 일정');
      await wrapper.get('.ai-form').trigger('submit');
    }
    await flushPromises();
    const retry = wrapper.findAll('button').find((button) => button.text() === '같은 조건으로 다시 시도');
    expect(retry).toBeDefined();
    const request = streamChat.mock.calls[0][0];
    await retry.trigger('click');
    await flushPromises();
    expect(streamChat.mock.calls[1][0]).toEqual({ ...request, conversationId: 'retry-chat' });
    expect(wrapper.text()).toContain('일정을 만들었어요.');
    expect(wrapper.findAll('.ai-msg.user')).toHaveLength(1);
    wrapper.unmount();
  });

  it('대화에서 확인한 부산·2박 3일·3명을 수정 가능한 양식에 채운다', async () => {
    streamChat.mockImplementationOnce(async (_request, onEvent) => {
      onEvent('error', { message: '생성에 실패했어요.' });
    });
    const { wrapper } = await openAi();
    await wrapper.get('#ai-message').setValue('부산 2박 3일 친구 3명 일정 짜 줘');
    await wrapper.get('.ai-form').trigger('submit');
    await flushPromises();
    await wrapper.get('#ai-tab-form').trigger('click');
    await flushPromises();
    expect(wrapper.get('[name=sido]').element.value).toBe('6');
    expect(wrapper.get('[name=nights]').element.value).toBe('2');
    expect(wrapper.get('[name=people]').element.value).toBe('3');
    await wrapper.get('[name=people]').setValue(4);
    await wrapper.get('#ai-tab-chat').trigger('click');
    await wrapper.get('#ai-tab-form').trigger('click');
    expect(wrapper.get('[name=people]').element.value).toBe('4');
    expect(streamChat).toHaveBeenCalledTimes(1);
    wrapper.unmount();
  });

  it('대화가 비어 있는 양식 탭에서는 위쪽 대화 영역을 줄여 양식이 바로 보이게 한다', async () => {
    const { wrapper, router } = await openAi({ mode: 'form' }, false);
    expect(wrapper.get('.ai-log').classes()).toContain('is-compact');
    expect(wrapper.find('.ai-empty').exists()).toBe(false);

    await wrapper.get('#ai-tab-chat').trigger('click');
    await flushPromises();
    expect(wrapper.get('.ai-log').classes()).not.toContain('is-compact');
    expect(wrapper.find('.ai-empty').exists()).toBe(true);
    expect(router.currentRoute.value.query.mode).toBeUndefined();
    wrapper.unmount();
  });

  it('roomId 로 들어오면 방 브리핑 첫 인사를 먼저 보여 주고 첫 전송에 roomId·greeting 을 함께 보낸다', async () => {
    const greeting = '제주 여행 방 상황을 봤어요 👀 날짜 미정, 예산 미정, 계획안 0개가 있어요. 어떤 느낌의 여행으로 계획안을 만들어 볼까요?';
    aiApi.roomBriefing.mockResolvedValue({ greeting, contextNote: '방 이름: 제주 여행' });
    streamChat.mockImplementation(async (_request, onEvent) => {
      onEvent('conversation', { id: 'room-conv' });
      onEvent('answer', { text: '바다 보면서 쉬는 코스로 짜 볼게요!' });
    });

    const { wrapper } = await openAi({ roomId: 'room-1' }, true);

    expect(aiApi.roomBriefing).toHaveBeenCalledWith('room-1', expect.objectContaining({ signal: expect.any(AbortSignal) }));
    expect(wrapper.text()).toContain(greeting);
    expect(wrapper.get('#ai-message').attributes('placeholder')).toBe('예) 바다 보면서 쉬는 느낌이요');

    await wrapper.get('#ai-message').setValue('바다 보면서 쉬는 느낌이요');
    await wrapper.get('.ai-form').trigger('submit');
    await flushPromises();

    expect(streamChat).toHaveBeenCalledExactlyOnceWith(
      { conversationId: '', message: '바다 보면서 쉬는 느낌이요', roomId: 'room-1', greeting },
      expect.any(Function),
      expect.any(AbortSignal),
    );
    wrapper.unmount();
  });

  it('처음 열면 무엇을 물어볼 수 있는지와 예시를 보여 준다', async () => {
    const { wrapper } = await openAi();
    const intro = wrapper.get('.ai-empty').text();
    expect(intro).toContain('여행 질문에 답하는 AI 도우미');
    expect(intro).toContain('여행과 관련된 질문만 받을 수 있어요');
    expect(wrapper.findAll('.ai-empty .sticker')).toHaveLength(4);
    wrapper.unmount();
  });

  it('여행과 무관한 질문이면 안내와 예시 버튼을 보여 주고, 예시를 누르면 입력창에 채운다', async () => {
    let thinkingAfterAnswer;
    streamChat.mockImplementationOnce(async (_request, onEvent) => {
      onEvent('answer', { text: '저는 여행 관련 질문에만 답할 수 있어요 😊', offTopic: true });
    }).mockImplementationOnce(async (_request, onEvent) => {
      onEvent('answer', { text: '부산은 맑아요.', offTopic: false });
      await nextTick();
      thinkingAfterAnswer = wrapper.find('.ai-thinking').exists();
    });
    const { wrapper } = await openAi();
    await wrapper.get('#ai-message').setValue('파이썬 코드 짜 줘');
    await wrapper.get('.ai-form').trigger('submit');
    await flushPromises();
    expect(wrapper.get('.ai-msg.bot').text()).toContain('여행 관련 질문에만 답할 수 있어요');
    await wrapper.get('.ai-msg.bot .sticker').trigger('click');
    expect(wrapper.get('#ai-message').element.value).toBe('부산 2박 3일 짜 줘');

    await wrapper.get('.ai-form').trigger('submit');
    await flushPromises();
    expect(wrapper.findAll('.ai-msg.bot').at(-1).find('.sticker').exists()).toBe(false);
    expect(thinkingAfterAnswer).toBe(false);
    wrapper.unmount();
  });
});
