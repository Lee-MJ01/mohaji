import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import ProposalEditor from '@/components/room/ProposalEditor.vue';
import http from '@/api/http';
import { applyOp } from '@/utils/planOps';

vi.mock('@/api/http', () => ({ default: { get: vi.fn(), post: vi.fn(), put: vi.fn() } }));
vi.mock('@/views/plan/PlanEditorView.vue', () => ({
  default: { name: 'PlanEditorView', props: ['roomSnapshot'], emits: ['op', 'cost'], template: '<div>{{ roomSnapshot.version }}</div>' },
}));

const snap = version => ({ data: { version, plan: { title: '계획안' }, days: [[]] } });
const mountEditor = () => mount(ProposalEditor, { props: { roomId: 'room', proposalId: 1, revision: 0 } });

describe('여행방 편집기 복구', () => {
  beforeEach(() => vi.resetAllMocks());

  it('응답을 잃으면 같은 opId로 재시도하고, 재접속하면 최신 버전을 읽는다', async () => {
    http.get.mockResolvedValueOnce(snap(0)).mockResolvedValueOnce(snap(1)).mockResolvedValueOnce(snap(3));
    http.post.mockRejectedValueOnce(new Error('연결 끊김')).mockResolvedValueOnce(snap(1));
    const wrapper = mountEditor();
    await flushPromises();
    wrapper.getComponent({ name: 'PlanEditorView' }).vm.$emit('op', { type: 'ADD_DAY' });
    await flushPromises();
    expect(http.post).toHaveBeenCalledTimes(2);
    expect(http.post.mock.calls[0][1]).toEqual(http.post.mock.calls[1][1]);
    expect(wrapper.text()).toContain('1');
    await wrapper.setProps({ revision: 1 });
    await flushPromises();
    expect(wrapper.text()).toContain('3');
  });

  it('거절 이유와 서버에서 다시 읽은 상태를 표시한다', async () => {
    http.get.mockResolvedValueOnce(snap(2)).mockResolvedValueOnce(snap(4));
    http.post.mockRejectedValue(Object.assign(new Error('지역 블록은 60개까지 만들 수 있어요.'), { status: 400 }));
    const wrapper = mountEditor();
    await flushPromises();
    wrapper.getComponent({ name: 'PlanEditorView' }).vm.$emit('op', { type: 'ADD_ITEM' });
    await flushPromises();
    expect(wrapper.get('[role=alert]').text()).toContain('60개');
    expect(wrapper.getComponent({ name: 'PlanEditorView' }).props('roomSnapshot').version).toBe(4);
  });

  it('편집 화면이 계산한 경비 값은 op 없이 계획안 경비로 저장한다', async () => {
    http.get.mockResolvedValueOnce(snap(0));
    http.put.mockResolvedValueOnce({});
    const wrapper = mountEditor();
    await flushPromises();
    const cost = { moveFare: 4200, moveFarePublic: 4200, parkingCost: 3000 };
    wrapper.getComponent({ name: 'PlanEditorView' }).vm.$emit('cost', cost);
    await flushPromises();
    expect(http.put).toHaveBeenCalledWith('/rooms/room/proposals/1/cost', cost);
    expect(http.post).not.toHaveBeenCalled();
  });

  it('개인 편집은 30일, 여행방은 10일 제한을 사용한다', () => {
    const doc = count => ({ days: Array.from({ length: count }, () => []), transits: {} });
    const add = { type: 'ADD_DAY' };
    expect(applyOp(doc(29), add).days).toHaveLength(30);
    expect(() => applyOp(doc(30), add)).toThrow();
    expect(applyOp(doc(9), add, { maxDays: 10 }).days).toHaveLength(10);
    expect(() => applyOp(doc(10), add, { maxDays: 10 })).toThrow();
  });
});
