import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import TasteMatch from '@/components/room/TasteMatch.vue';
import { roomsApi } from '@/api/rooms';
import { aiApi } from '@/api/ai';
import { useRoomStore } from '@/stores/room';

vi.mock('@/api/rooms', () => ({
  roomsApi: { tastes: vi.fn(), nudge: vi.fn(), addWish: vi.fn() },
}));
vi.mock('@/api/ai', () => ({
  aiApi: { recommend: vi.fn() },
}));

function setupPinia() {
  const pinia = createPinia();
  const room = useRoomStore(pinia);
  room.snapshot = {
    room: { roomId: 'r1', ownerId: 'u1', status: 'PLANNING', budgetPerPerson: 300000, tripStart: '2026-12-20', tripEnd: '2026-12-22' },
    me: { userId: 'u2', role: 'EDITOR' },
    members: [
      { userId: 'u1', userName: '민준', role: 'OWNER' },
      { userId: 'u2', userName: '지수', role: 'EDITOR' },
      { userId: 'u3', userName: '서연', role: 'EDITOR' },
      { userId: 'u4', userName: '현우', role: 'EDITOR' },
    ],
    wishes: [],
    tasks: [],
    messages: [],
    availability: {},
  };
  return pinia;
}

describe('우리 성향 탭 (TasteMatch)', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    roomsApi.tastes.mockResolvedValue({
      members: [
        { userId: 'u1', userName: '민준', typeName: '느긋한 먹방파', tags: ['#여유', '#먹방'], scores: { pace: -80, active: -40, nature: 20, food: 80, culture: 0, budget: 0 } },
        { userId: 'u2', userName: '지수', typeName: '부지런한 자연파', tags: ['#빡빡', '#자연'], scores: { pace: 80, active: 20, nature: 60, food: 80, culture: 0, budget: 0 } },
        { userId: 'u3', userName: '서연', typeName: '편안한 먹방파', tags: ['#힐링', '#먹방'], scores: { pace: -20, active: -60, nature: 40, food: 80, culture: 0, budget: 0 } },
        { userId: 'u4', userName: '현우', typeName: null, tags: [], scores: null },
      ],
      overall: { score: 82, level: '찰떡' },
      pairs: [
        { a: '민준', b: '지수', score: 78 },
        { a: '민준', b: '서연', score: 90 },
        { a: '지수', b: '서연', score: 78 },
      ],
      conflicts: [{ axis: 'pace', label: '일정 속도', lowName: '여유', highName: '빡빡' }],
      agreements: [{ axis: 'food', label: '식도락 비중', lowName: '구경', highName: '먹방' }],
      tips: ['일정 속도가 갈려요. 오전은 함께, 오후엔 자유 시간을 두면 좋아요.'],
      axes: [
        { key: 'pace', left: '여유', right: '빡빡', label: '일정 속도' },
        { key: 'active', left: '힐링', right: '액티브', label: '활동 강도' },
        { key: 'nature', left: '도시', right: '자연', label: '여행 배경' },
        { key: 'food', left: '구경', right: '먹방', label: '식도락 비중' },
        { key: 'culture', left: '트렌드', right: '역사·문화', label: '관심 테마' },
        { key: 'budget', left: '가성비', right: '플렉스', label: '소비 성향' },
      ],
      region: null,
    });
  });

  it('기본 표시에서는 AI 추천을 호출하지 않고, 버튼을 누를 때만 추천받고 찜에 담을 수 있다', async () => {
    aiApi.recommend.mockResolvedValue({
      ai: true,
      message: '모두가 좋아할 바다 명소를 골랐어요!',
      items: [{ attractionNo: 101, name: '광안리 해변', contentType: '관광지', reason: '여유와 맛집을 함께 즐겨요', addr: '부산 수영구', image: '' }],
    });
    roomsApi.addWish.mockResolvedValue({ wishId: 7, attractionNo: 101, title: '광안리 해변', likeCount: 0, likedByMe: false });

    const wrapper = mount(TasteMatch, {
      global: { plugins: [setupPinia()], stubs: { RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } },
    });
    await flushPromises();

    // 자동 AI 호출 금지 확인
    expect(aiApi.recommend).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('82점');
    expect(wrapper.text()).toContain('찰떡');
    expect(wrapper.text()).toContain('일정 속도가 갈려요');
    expect(wrapper.text()).toContain('민준 × 지수');
    expect(wrapper.text()).toContain('아직 취향 테스트를 안 했어요');

    // 요청 버튼 클릭 시에만 추천 API 호출
    await wrapper.findAll('button').find((b) => b.text().includes('우리에게 맞는 여행지 추천받기')).trigger('click');
    await flushPromises();

    expect(aiApi.recommend).toHaveBeenCalledTimes(1);
    expect(aiApi.recommend.mock.calls[0][0]).toMatchObject({
      page: 'room',
      query: '우리 성향에 모두 잘 맞는 여행지와 활동',
      sidoCode: null,
    });
    expect(wrapper.text()).toContain('지역이 아직 없어서 전국에서 골랐어요.');
    expect(wrapper.text()).toContain('광안리 해변');

    // 찜에 담기
    await wrapper.findAll('button').find((b) => b.text().includes('찜에 담기')).trigger('click');
    await flushPromises();
    expect(roomsApi.addWish).toHaveBeenCalledWith('r1', 101, '여유와 맛집을 함께 즐겨요');
  });
});
