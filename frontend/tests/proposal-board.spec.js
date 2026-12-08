import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import ProposalBoard from '@/components/room/ProposalBoard.vue';
import http from '@/api/http';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn() }),
  RouterLink: { props: ['to'], template: '<a :href="typeof to === \'string\' ? to : \'/ai\'"><slot /></a>' },
}));
vi.mock('@/api/http', () => ({ default: { get: vi.fn(), request: vi.fn() } }));
vi.mock('@/api/rooms', () => ({ roomsApi: { nudge: vi.fn(), requestPermission: vi.fn() } }));
vi.mock('@/components/room/ProposalEditor.vue', () => ({
  default: { name: 'ProposalEditor', props: ['proposalId'], template: '<div class="mock-editor">편집기 {{ proposalId }}</div>' },
}));

function setupPinia(role = 'OWNER') {
  const pinia = createPinia();
  const room = useRoomStore(pinia);
  room.snapshot = {
    room: { roomId: 'r1', ownerId: 'u1', status: 'PLANNING', budgetPerPerson: 300000 },
    me: { userId: role === 'OWNER' ? 'u1' : 'u2', role },
    members: [
      { userId: 'u1', userName: '민준', role: 'OWNER' },
      { userId: 'u2', userName: '지수', role: 'EDITOR' },
    ],
    wishes: [],
    tasks: [],
    messages: [],
    availability: {},
  };
  return pinia;
}

describe('계획안 탭 재구성 (ProposalBoard)', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    http.get.mockImplementation((url) => {
      if (url === '/plans/me') return Promise.resolve({ data: [{ planId: 9, title: '내 부산 계획' }] });
      return Promise.resolve({
        data: {
          status: 'PLANNING',
          confirmedProposalId: null,
          owner: true,
          proposals: [
            { proposalId: 1, title: '해운대 여유 코스', dayCount: 2, version: 1, createdByName: '민준', estimatedCost: 350000, votes: 1, myVote: 1 },
          ],
        },
      });
    });
  });

  it('PLANNING 상태에서 새 계획안 만들기 3칸과 올라온 계획안 카드를 렌더링한다', async () => {
    const wrapper = mount(ProposalBoard, {
      props: { roomId: 'r1', revision: 0, budget: 300000 },
      global: { plugins: [setupPinia('OWNER')] },
    });
    await flushPromises();

    expect(wrapper.text()).toContain('새 계획안 만들기');
    expect(wrapper.text()).toContain('빈 계획안');
    expect(wrapper.text()).toContain('내 계획 복사');
    expect(wrapper.text()).toContain('AI로 만들기');
    expect(wrapper.text()).toContain('우리 방 상황을 보고 AI가 먼저 말을 걸어요');
    expect(wrapper.text()).toContain('올라온 계획안 1');
    expect(wrapper.text()).toContain('해운대 여유 코스');
    expect(wrapper.text()).toContain('2일');
    expect(wrapper.text()).toContain('1표');
    expect(wrapper.text()).toContain('내 표 ✓');
    expect(wrapper.get('.pb-budget').classes()).toContain('over');

    // 함께 편집을 누르면 편집기가 해당 카드 바로 아래 펼쳐진다
    await wrapper.findAll('button').find((b) => b.text().includes('함께 편집')).trigger('click');
    await flushPromises();
    expect(wrapper.find('.pb-card.selected .mock-editor').exists()).toBe(true);
  });

  it('비방장에게는 확정 재촉하기 버튼만 보여 주고 권한 요청 버튼은 보이지 않는다', async () => {
    http.get.mockImplementation((url) => {
      if (url === '/plans/me') return Promise.resolve({ data: [] });
      return Promise.resolve({
        data: {
          status: 'PLANNING',
          confirmedProposalId: null,
          owner: false,
          proposals: [
            { proposalId: 2, title: '여수 밤바다', dayCount: 2, version: 1, createdByName: '지수', estimatedCost: 120000, votes: 1, myVote: 0 },
          ],
        },
      });
    });
    roomsApi.nudge.mockResolvedValue({ message: '방장님께 살짝 재촉했어요!' });

    const wrapper = mount(ProposalBoard, {
      props: { roomId: 'r1', revision: 0, budget: 300000 },
      global: { plugins: [setupPinia('EDITOR')] },
    });
    await flushPromises();

    const nudgeBtn = wrapper.findAll('button').find((b) => b.text().includes('확정 재촉하기'));
    expect(nudgeBtn).toBeTruthy();
    expect(wrapper.text()).not.toContain('권한 요청하기');
    await nudgeBtn.trigger('click');
    await flushPromises();
    expect(roomsApi.nudge).toHaveBeenCalledWith('r1', 'CONFIRM');
  });

  it('CONFIRMED 상태에서 확정된 계획 구역과 내 계획으로 가져가기·확정 풀기 버튼을 보여 준다', async () => {
    http.get.mockResolvedValue({
      data: {
        status: 'CONFIRMED',
        confirmedProposalId: 5,
        owner: true,
        proposals: [
          { proposalId: 5, title: '제주 확정 코스', dayCount: 3, version: 2, createdByName: '민준', estimatedCost: 250000, votes: 2, myVote: 1 },
        ],
      },
    });

    const wrapper = mount(ProposalBoard, {
      props: { roomId: 'r1', revision: 0, budget: 300000 },
      global: { plugins: [setupPinia('OWNER')] },
    });
    await flushPromises();

    expect(wrapper.text()).toContain('확정된 계획');
    expect(wrapper.text()).toContain('내 계획으로 가져가기');
    expect(wrapper.text()).toContain('확정 풀기');
    expect(wrapper.text()).not.toContain('새 계획안 만들기');
  });
});
