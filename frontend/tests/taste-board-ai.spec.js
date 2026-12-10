import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('@/api/regions', () => ({ regionsApi: { sidos: vi.fn(), guguns: vi.fn() } }));
vi.mock('@/api/rooms', () => ({ roomsApi: { taste: vi.fn(), tasteRecommendations: vi.fn(), addWish: vi.fn() } }));

import TasteBoard from '@/components/room/TasteBoard.vue';
import { regionsApi } from '@/api/regions';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';

const SUMMARY = {
  defaultSido: null,
  members: [{ userId: 'u1', userName: '민지', done: true, typeName: '자연파', scores: { nature: 100 } }],
  groupScores: {},
  group: {
    count: 1, typeName: '자연을 찾는 팀', tags: ['#자연'], tips: [], perDay: '하루 4~5곳이 알맞아요.',
    axes: [{ key: 'nature', left: '도시', right: '자연', mean: 100, state: 'AGREE', text: '다 같이 자연' }],
  },
};

function recs(aiGenerated) {
  return {
    sidoCode: 0, gugunCode: null, people: 1, scope: 'ALL', aiGenerated,
    aiSummary: '우리 방은 자연을 좋아해요.',
    items: [
      { no: 7, title: '성산일출봉', addr1: '제주 서귀포시', firstImage1: 'x.jpg', reasons: ['#자연'], sidoName: '제주', aiReason: '일출을 볼 수 있어요.' },
    ],
  };
}

function mountBoard() {
  const pinia = createPinia();
  setActivePinia(pinia);
  useRoomStore().snapshot = {
    room: { roomId: 'r1', title: '방', status: 'PLANNING', ownerId: 'u1' },
    me: { userId: 'u1', role: 'OWNER' },
    members: [],
    wishes: [],
  };
  return mount(TasteBoard, { global: { plugins: [pinia], stubs: { RouterLink: RouterLinkStub } } });
}

describe('취향 탭 전국 추천 + AI 설명', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    vi.resetAllMocks();
    regionsApi.sidos.mockResolvedValue([{ sidoCode: 1, sidoName: '서울' }]);
    regionsApi.guguns.mockResolvedValue([]);
    roomsApi.taste.mockResolvedValue(SUMMARY);
  });
  afterEach(() => vi.useRealTimers());

  it('전국이 기본이고 처음엔 서버를 부르지 않는다', async () => {
    const w = mountBoard();
    await flushPromises();
    const select = w.get('select[aria-label="시도"]');
    expect(select.element.value).toBe('ALL');
    expect(select.findAll('option')[0].text()).toContain('전국');
    expect(w.text()).toContain('AI가 고른 우리 취향 여행지');
    expect(w.text()).toContain('AI에게 추천받기');
    expect(roomsApi.tasteRecommendations).not.toHaveBeenCalled();
  });

  it('누르면 단계 안내를 보여 준 뒤 AI 요약·장소별 이유·시도 이름을 보여 준다', async () => {
    roomsApi.tasteRecommendations.mockResolvedValue(recs(true));
    const w = mountBoard();
    await flushPromises();
    await w.findAll('button').find((b) => b.text().includes('AI에게 추천받기')).trigger('click');
    await flushPromises();
    expect(roomsApi.tasteRecommendations).toHaveBeenCalledWith('r1', 'ALL', '');
    expect(w.text()).toContain('멤버들의 취향을 모으는 중이에요');
    expect(w.text()).not.toContain('성산일출봉'); // 최소 시간 전엔 결과를 숨긴다

    await vi.advanceTimersByTimeAsync(1000);
    expect(w.text()).toContain('전국 5만 곳과 맞춰 보는 중이에요');
    await vi.advanceTimersByTimeAsync(1500);
    await flushPromises();

    expect(w.text()).toContain('✨ AI 분석');
    expect(w.text()).toContain('우리 방은 자연을 좋아해요.');
    expect(w.text()).toContain('성산일출봉');
    expect(w.text()).toContain('제주');
    expect(w.text()).toContain('일출을 볼 수 있어요.');
    expect(w.text()).toContain('#자연');
  });

  it('aiGenerated=false 이면 배지가 취향 분석으로 바뀐다', async () => {
    roomsApi.tasteRecommendations.mockResolvedValue(recs(false));
    const w = mountBoard();
    await flushPromises();
    await w.findAll('button').find((b) => b.text().includes('AI에게 추천받기')).trigger('click');
    await vi.advanceTimersByTimeAsync(2500);
    await flushPromises();
    expect(w.text()).toContain('취향 분석');
    expect(w.text()).not.toContain('✨ AI 분석');
  });
});
