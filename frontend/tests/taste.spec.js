import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';

const navigation = vi.hoisted(() => ({ push: vi.fn(), replace: vi.fn(), query: {} }));
vi.mock('vue-router', () => ({ useRouter: () => navigation, useRoute: () => ({ name: 'taste', fullPath: '/taste', query: navigation.query }) }));
vi.mock('@/router', () => ({ default: { push: vi.fn(), currentRoute: { value: { fullPath: '/taste' } } } }));
vi.mock('@/api/taste', () => ({ tasteApi: { questions: vi.fn(), mine: vi.fn(), save: vi.fn(), preview: vi.fn(), reset: vi.fn() } }));

import TasteView from '@/views/member/TasteView.vue';
import { tasteApi } from '@/api/taste';
import { useToastStore } from '@/stores/toast';
import { useAuthStore } from '@/stores/auth';
import { keepTasteAnswers } from '@/utils/tastePending';
import { barPercent, fromAnswerString, leanText, pickedCount, toAnswerString } from '@/utils/taste';

const AXES = [
  { key: 'pace', left: '여유', right: '빡빡' },
  { key: 'food', left: '구경', right: '먹방' },
];
const QUESTIONS = [1, 2, 3].map((no) => ({ no, axis: no === 2 ? 'food' : 'pace', emojiA: 'A', a: `가${no}`, emojiB: 'B', b: `나${no}` }));
const PROFILE = { typeName: '느긋한 먹방파', tags: ['#여유', '#먹방'], scores: { pace: -100, food: 50 }, answers: 'BA-' };

describe('취향 유틸', () => {
  it('답 배열 ↔ 문자열 (빈 칸은 상관없음)', () => {
    expect(toAnswerString(['A', undefined, 'B', '-'], 5)).toBe('A-B--');
    expect(fromAnswerString('A-B')).toEqual(['A', '-', 'B']);
    expect(pickedCount(['A', '-', 'B', undefined])).toBe(2);
  });

  it('막대 위치와 기울기 글', () => {
    expect(barPercent(-100)).toBe(0);
    expect(barPercent(0)).toBe(50);
    expect(barPercent(100)).toBe(100);
    expect(leanText(AXES[0], 0)).toBe('반반');
    expect(leanText(AXES[0], -50)).toBe('조금 여유');
    expect(leanText(AXES[0], 100)).toBe('확실히 빡빡');
  });
});

function build({ loggedIn = true } = {}) {
  const pinia = createPinia();
  setActivePinia(pinia);
  if (loggedIn) useAuthStore().user = { userId: 'viewer' };
  const wrapper = mount(TasteView, { global: { plugins: [pinia], stubs: { RouterLink: RouterLinkStub } } });
  return { wrapper, toast: useToastStore() };
}

describe('취향 테스트 화면', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    navigation.query = {};
    sessionStorage.clear();
    tasteApi.questions.mockResolvedValue({ set: 1, minPicked: 2, axes: AXES, questions: QUESTIONS });
  });

  it('처음이면 시작 → 한 문제씩 → 끝나면 저장하고 결과', async () => {
    tasteApi.mine.mockResolvedValue(null);
    tasteApi.save.mockResolvedValue(PROFILE);
    const { wrapper } = build();
    await flushPromises();
    await wrapper.find('.intro .btn').trigger('click');
    expect(wrapper.find('.play').text()).toContain('1 / 3');

    await wrapper.findAll('.pick')[1].trigger('click'); // 1번 B
    await wrapper.findAll('.pick')[0].trigger('click'); // 2번 A
    expect(wrapper.text()).toContain('3 / 3');
    await wrapper.findAll('.play-foot .link')[1].trigger('click'); // 3번 상관없어요
    await flushPromises();

    expect(tasteApi.save).toHaveBeenCalledWith('BA-');
    expect(wrapper.find('.type').text()).toBe('느긋한 먹방파');
    expect(wrapper.findAll('.axis-head b').map((b) => b.text())).toEqual(['확실히 여유', '조금 먹방']);
  });

  it('고른 답이 모자라면 저장하지 않고 빈 문제로 돌아간다', async () => {
    tasteApi.mine.mockResolvedValue(null);
    const { wrapper, toast } = build();
    await flushPromises();
    await wrapper.find('.intro .btn').trigger('click');
    const skip = () => wrapper.findAll('.play-foot .link')[1].trigger('click');
    await wrapper.findAll('.pick')[0].trigger('click');
    await skip();
    await skip();
    await flushPromises();
    expect(tasteApi.save).not.toHaveBeenCalled();
    expect(toast.items[0].message).toContain('1개만 더 골라 주세요');
    expect(wrapper.text()).toContain('2 / 3');
  });

  it('이미 했으면 결과부터, 다시 하기는 예전 답을 표시', async () => {
    tasteApi.mine.mockResolvedValue(PROFILE);
    const { wrapper } = build();
    await flushPromises();
    expect(wrapper.find('.type').text()).toBe('느긋한 먹방파');
    expect(wrapper.getComponent(RouterLinkStub).props('to')).toEqual({
      path: '/ai',
      query: {
        q: "내 여행 취향은 '느긋한 먹방파' 유형(#여유, #먹방)이에요. 이 취향에 맞는 국내 여행지 세 곳과 어울리는 일정 아이디어를 추천해 줘",
        send: '1',
      },
    });
    await wrapper.get('.result-acts button.btn').trigger('click');
    expect(wrapper.findAll('.pick')[1].classes()).toContain('on'); // 1번은 B 였음
  });

  it('태그가 없으면 추천 문구에 빈 괄호를 넣지 않는다', async () => {
    tasteApi.mine.mockResolvedValue({ ...PROFILE, typeName: '무엇이든 좋은 여행자', tags: [] });
    const { wrapper } = build();
    await flushPromises();
    expect(wrapper.getComponent(RouterLinkStub).props('to').query.q)
      .toMatch(/^내 여행 취향은 '무엇이든 좋은 여행자' 유형이에요\. /);
  });

  it('비회원은 미리 본 뒤 로그인 주소에 저장 요청을 이어 준다', async () => {
    tasteApi.preview.mockResolvedValue(PROFILE);
    const { wrapper } = build({ loggedIn: false });
    await flushPromises();
    await wrapper.get('.intro .btn').trigger('click');
    await wrapper.findAll('.pick')[1].trigger('click');
    await wrapper.findAll('.pick')[0].trigger('click');
    await wrapper.findAll('.play-foot .link')[1].trigger('click');
    await flushPromises();
    expect(tasteApi.mine).not.toHaveBeenCalled();
    expect(tasteApi.save).not.toHaveBeenCalled();
    expect(tasteApi.preview).toHaveBeenCalledWith('BA-');
    expect(wrapper.findAllComponents(RouterLinkStub).map((link) => link.props('to').path)).toEqual(['/ai']);
    await wrapper.get('.guest-save button').trigger('click');
    expect(navigation.push).toHaveBeenCalledWith({ name: 'login', query: { redirect: '/taste?save=1' } });
  });

  it('로그인 후 답을 한 번 저장하고 주소에서 저장 표시를 지운다', async () => {
    navigation.query = { save: '1' };
    keepTasteAnswers('BA-');
    tasteApi.save.mockResolvedValue(PROFILE);
    const { wrapper, toast } = build();
    await flushPromises();
    expect(tasteApi.save).toHaveBeenCalledExactlyOnceWith('BA-');
    expect(tasteApi.mine).not.toHaveBeenCalled();
    expect(navigation.replace).toHaveBeenCalledWith(expect.objectContaining({ query: {} }));
    expect(wrapper.get('.type').text()).toBe(PROFILE.typeName);
    expect(toast.items[0].message).toBe('취향 결과를 저장했어요 ✨');
  });
});
