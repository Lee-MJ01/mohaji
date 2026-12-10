import { flushPromises, mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import RoomStageBar from '@/components/room/RoomStageBar.vue';
import http from '@/api/http';
import { useRoomStore } from '@/stores/room';

vi.mock('@/api/http', () => ({ default: { get: vi.fn() } }));

function setup({ role = 'OWNER', room = {}, wishes = [] } = {}) {
  const pinia = createPinia();
  const store = useRoomStore(pinia);
  store.snapshot = {
    room: { roomId: 'r1', ownerId: 'u1', status: 'PLANNING', tripStart: null, tripEnd: null, ...room },
    me: { userId: role === 'OWNER' ? 'u1' : 'u2', role },
    members: [],
    wishes,
    tasks: [],
    messages: [],
    availability: {},
  };
  return pinia;
}

const mountBar = (opts) => mount(RoomStageBar, { props: { roomId: 'r1', revision: 0 }, global: { plugins: [setup(opts)] } });

describe('방 단계 막대 (RoomStageBar)', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    http.get.mockResolvedValue({ data: { proposals: [] } });
  });

  it('아무것도 안 했으면 1단계(날짜 정하기)가 현재 단계이고 방장에게 날짜 안내를 준다', async () => {
    const w = mountBar();
    await flushPromises();
    const now = w.findAll('.step.now');
    expect(now).toHaveLength(1);
    expect(now[0].text()).toContain('날짜 정하기');
    expect(w.text()).toContain('날짜 정하러 가기');
    expect(w.text()).toContain('날짜를 정해도 바뀌지 않아요');
  });

  it('날짜와 찜이 있으면 3단계(계획안 고르기)가 현재, 다음 버튼은 계획안 탭으로 이동한다', async () => {
    const w = mountBar({ room: { tripStart: '2026-12-20', tripEnd: '2026-12-22' }, wishes: [{ wishId: 1 }] });
    await flushPromises();
    expect(w.get('.step.now').text()).toContain('계획안 고르기');
    expect(w.findAll('.step.done')).toHaveLength(2);
    await w.get('.next button').trigger('click');
    expect(w.emitted('goto')[0]).toEqual(['plans']);
  });

  it('계획안까지 있으면 확정 단계: 방장은 확정하러 가기, 일반 멤버는 확정 조건 안내', async () => {
    http.get.mockResolvedValue({ data: { proposals: [{ proposalId: 1 }] } });
    const base = { room: { tripStart: '2026-12-20', tripEnd: '2026-12-22' }, wishes: [{ wishId: 1 }] };
    const owner = mountBar(base);
    await flushPromises();
    expect(owner.get('.step.now').text()).toContain('확정');
    expect(owner.text()).toContain('계획안 확정하러 가기');

    const editor = mountBar({ ...base, role: 'EDITOR' });
    await flushPromises();
    expect(editor.text()).toContain("방장이나 공동 방장이 계획안 탭에서 한 안을 확정하면 방이 '확정'으로 바뀌어요.");
    expect(editor.text()).not.toContain('계획안 확정하러 가기');
  });

  it('공동 방장도 확정하러 가기를 본다', async () => {
    http.get.mockResolvedValue({ data: { proposals: [{ proposalId: 1 }] } });
    const w = mountBar({ role: 'MANAGER', room: { tripStart: '2026-12-20', tripEnd: '2026-12-22' }, wishes: [{ wishId: 1 }] });
    await flushPromises();
    expect(w.text()).toContain('계획안 확정하러 가기');
  });

  it('확정된 방은 모든 단계가 끝난 것으로 보이고 가져가기 안내를 준다', async () => {
    const w = mountBar({ room: { status: 'CONFIRMED', tripStart: '2026-12-20', tripEnd: '2026-12-22' }, wishes: [{ wishId: 1 }] });
    await flushPromises();
    expect(w.get('.step.now').text()).toContain('확정');
    expect(w.find('.step.now').classes()).toContain('done');
    expect(w.text()).toContain('내 계획으로 가져갈 수 있어요');
  });
});
