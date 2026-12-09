import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }), useRoute: () => ({ fullPath: '/friends' }) }));
vi.mock('@/router', () => ({ default: { push: vi.fn(), currentRoute: { value: { fullPath: '/friends' } } } }));
vi.mock('@/api/friends', () => ({
  friendsApi: {
    list: vi.fn(), suggestions: vi.fn(), search: vi.fn().mockResolvedValue([]), request: vi.fn(), accept: vi.fn(), dismiss: vi.fn(), unfriend: vi.fn(),
  },
}));

import FriendsView from '@/views/member/FriendsView.vue';
import { friendsApi } from '@/api/friends';
import { useToastStore } from '@/stores/toast';
import { freshSuggestions, invitableFriends } from '@/utils/friends';

const item = (userId, userName) => ({ userId, userName, at: '2026-12-07T10:00:00' });

describe('친구 유틸', () => {
  it('방에 없는 친구만 이름 순으로 (아이디 대소문자 무시)', () => {
    const friends = [item('c', '다람'), item('A', '가나'), item('b', '나비')];
    const members = [{ userId: 'a' }, { userId: 'me' }];
    expect(invitableFriends(friends, members).map((f) => f.userId)).toEqual(['b', 'c']);
  });

  it('추천에서 이미 친구·요청 중인 사람은 뺀다', () => {
    const list = { friends: [item('a', '가')], received: [item('b', '나')], sent: [item('C', '다')] };
    const sug = [{ userId: 'a' }, { userId: 'b' }, { userId: 'c' }, { userId: 'd' }];
    expect(freshSuggestions(sug, list).map((s) => s.userId)).toEqual(['d']);
  });
});

function build() {
  const pinia = createPinia();
  setActivePinia(pinia);
  const wrapper = mount(FriendsView, {
    global: { plugins: [pinia], stubs: { RouterLink: { template: '<a><slot /></a>' } } },
  });
  return { wrapper, toast: useToastStore() };
}

describe('친구 화면', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    friendsApi.list.mockResolvedValue({ friends: [item('f1', '친구하나')], received: [item('r1', '받은이')], sent: [] });
    friendsApi.suggestions.mockResolvedValue([{ userId: 's1', userName: '방친구', rooms: 2 }, { userId: 'f1', userName: '친구하나', rooms: 1 }]);
  });

  it('받은 요청·친구·추천(이미 친구는 빼고)을 보여 준다', async () => {
    const { wrapper } = build();
    await flushPromises();
    expect(wrapper.find('.received').text()).toContain('받은이');
    expect(wrapper.text()).toContain('친구하나');
    const chips = wrapper.findAll('.chip').map((c) => c.text());
    expect(chips).toEqual(['＋ 방친구']);
  });

  it('수락하면 API 를 부르고 목록을 다시 불러온다', async () => {
    friendsApi.accept.mockResolvedValue({ message: 'ok' });
    const { wrapper, toast } = build();
    await flushPromises();
    await wrapper.find('.received .btn-forest').trigger('click');
    await flushPromises();
    expect(friendsApi.accept).toHaveBeenCalledWith('r1');
    expect(friendsApi.list).toHaveBeenCalledTimes(2);
    expect(toast.items[0].message).toBe('받은이님과 친구가 됐어요');
  });

  it('빈 아이디는 요청하지 않고, 서버 오류 문구는 입력칸 아래에', async () => {
    const { wrapper } = build();
    await flushPromises();
    await wrapper.find('form').trigger('submit');
    expect(friendsApi.request).not.toHaveBeenCalled();
    expect(wrapper.find('.err').text()).toBe('친구의 이름이나 아이디를 써 주세요.');

    friendsApi.request.mockRejectedValue(Object.assign(new Error('없는 아이디예요.'), { status: 404 }));
    await wrapper.find('#friend-id').setValue('nobody');
    await wrapper.find('form').trigger('submit');
    await flushPromises();
    expect(friendsApi.request).toHaveBeenCalledWith('nobody');
    expect(wrapper.find('.err').text()).toBe('없는 아이디예요.');
  });

  it('추천 칩을 누르면 그 사람에게 요청', async () => {
    friendsApi.request.mockResolvedValue({ status: 'PENDING', message: '친구 요청을 보냈어요.' });
    const { wrapper } = build();
    await flushPromises();
    await wrapper.find('.chip').trigger('click');
    await flushPromises();
    expect(friendsApi.request).toHaveBeenCalledWith('s1');
  });
});
