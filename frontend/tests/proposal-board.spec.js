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

describe('계획안 탭 (ProposalBoard)', () => {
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
            { proposalId: 1, title: '해운대 여유 코스', dayCount: 2, version: 1, createdByName: '민준', estimatedCost: 350000, parkingCost: 6000, votes: 1, myVote: 1 },
          ],
        },
      });
    });
  });

  it('PLANNING 상태에서 새 계획안 만들기와 계획안 카드(작성자·표·예산)를 렌더링한다', async () => {
    const wrapper = mount(ProposalBoard, {
      props: { roomId: 'r1', revision: 0, budget: 300000 },
      global: { plugins: [setupPinia('OWNER')] },
    });
    await flushPromises();

    expect(wrapper.text()).toContain('＋ 만들기');
    expect(wrapper.text()).toContain('내 계획에서 복사');
    expect(wrapper.text()).toContain('AI로 계획안 만들기');
    expect(wrapper.text()).toContain('해운대 여유 코스');
    expect(wrapper.get('.pb-meta').text()).toContain('민준 · 2일');
    expect(wrapper.get('.pb-meta').text()).toContain('1인 경비 약 ₩350,000'); // 주차비(추정)가 들어 있으면 "약"
    expect(wrapper.text()).toContain('1/2표');
    expect(wrapper.text()).toContain('내 표');
    // 방장에게는 확정 재촉 버튼이 없다
    expect(wrapper.text()).not.toContain('확정 재촉하기');

    // 함께 편집을 누르면 목록 대신 편집기가 열린다
    await wrapper.findAll('button').find((b) => b.text().includes('함께 편집')).trigger('click');
    await flushPromises();
    expect(wrapper.find('.mock-editor').exists()).toBe(true);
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

  it('CONFIRMED 상태에서 확정 알림과 내 계획으로 가져가기·확정 풀기 버튼을 보여 준다', async () => {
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

    expect(wrapper.text()).toContain('일정이 확정됐어요');
    expect(wrapper.text()).toContain('내 계획으로 가져가기');
    expect(wrapper.text()).toContain('확정 풀기');
    expect(wrapper.text()).not.toContain('＋ 만들기');
  });

  it('공동 방장(canManage=true)에게도 확정 버튼이 보이고 확정 재촉 바는 숨긴다', async () => {
    http.get.mockImplementation((url) => {
      if (url === '/plans/me') return Promise.resolve({ data: [] });
      return Promise.resolve({
        data: {
          status: 'PLANNING',
          confirmedProposalId: null,
          owner: false,
          canManage: true,
          proposals: [
            { proposalId: 2, title: '여수 밤바다', dayCount: 2, version: 1, createdByName: '지수', estimatedCost: 120000, votes: 1, myVote: 0 },
          ],
        },
      });
    });
    const wrapper = mount(ProposalBoard, {
      props: { roomId: 'r1', revision: 0, budget: 300000 },
      global: { plugins: [setupPinia('MANAGER')] },
    });
    await flushPromises();
    expect(wrapper.findAll('button').some((b) => b.text() === '확정')).toBe(true);
    expect(wrapper.text()).not.toContain('확정 재촉하기');
  });
});
