import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';

vi.mock('@/api/rooms', () => ({ roomsApi: { snapshot: vi.fn() } }));

import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';

const snap = () => ({
  room: { roomId: 'r1', ownerId: 'me', title: '제주', status: 'PLANNING', dateWindowStart: null, dateWindowEnd: null, tripStart: null, tripEnd: null, budgetPerPerson: null },
  me: { userId: 'me', role: 'OWNER' },
  inviteToken: 'tok1',
  members: [
    { userId: 'me', userName: '민수', role: 'OWNER', online: true },
    { userId: 'u2', userName: '지영', role: 'EDITOR', online: false },
  ],
  availability: { u2: ['2026-12-01'] },
  wishes: [{ wishId: 1, title: 'A', likeCount: 0, likedByMe: false }],
  tasks: [{ taskId: 1, title: 't', done: false, assigneeId: 'u2' }],
  messages: [{ messageId: 5, kind: 'USER', content: 'hi' }, { messageId: 6, kind: 'USER', content: 'yo' }],
  hasMoreMessages: false,
  viewing: {},
});
const ev = (type, payload, actor = { userId: 'u2', name: '지영' }) => ({ type, roomId: 'r1', actor, payload, at: '2026-12-01T10:00:00' });

let store;
beforeEach(async () => {
  setActivePinia(createPinia());
  roomsApi.snapshot.mockResolvedValue(snap());
  store = useRoomStore();
  await store.load('r1');
});

describe('방 스토어', () => {
  it('load : 스냅샷을 보관하고 플래그를 초기화한다', () => {
    expect(store.snapshot.room.title).toBe('제주');
    expect(store.kicked).toBe(false);
    expect(store.deleted).toBe(false);
  });

  it('CHAT : 순서 유지·중복 무시', () => {
    store.applyEvent(ev('CHAT', { messageId: 8, kind: 'USER', content: 'a' }));
    store.applyEvent(ev('CHAT', { messageId: 7, kind: 'SYSTEM', content: 's' }));
    store.applyEvent(ev('CHAT', { messageId: 8, kind: 'USER', content: 'a' }));
    expect(store.snapshot.messages.map((m) => m.messageId)).toEqual([5, 6, 7, 8]);
  });

  it('MEMBER_JOINED : 추가(중복이면 교체) / MEMBER_LEFT : 멤버·가능한 날 제거, 담당자 비움', () => {
    store.applyEvent(ev('MEMBER_JOINED', { userId: 'u3', userName: '철수', role: 'EDITOR', online: false }));
    store.applyEvent(ev('MEMBER_JOINED', { userId: 'u3', userName: '철수', role: 'EDITOR', online: true }));
    expect(store.snapshot.members.filter((m) => m.userId === 'u3')).toHaveLength(1);
    store.applyEvent(ev('MEMBER_LEFT', { userId: 'u2' }));
    expect(store.snapshot.members.map((m) => m.userId)).toEqual(['me', 'u3']);
    expect(store.snapshot.availability.u2).toBeUndefined();
    expect(store.snapshot.tasks[0].assigneeId).toBeNull();
  });

  it('MEMBER_KICKED : 남이면 제거, 나면 kicked', () => {
    store.applyEvent(ev('MEMBER_KICKED', { userId: 'u2' }));
    expect(store.snapshot.members.map((m) => m.userId)).toEqual(['me']);
    expect(store.kicked).toBe(false);
    store.applyEvent(ev('MEMBER_KICKED', { userId: 'me' }));
    expect(store.kicked).toBe(true);
  });

  it('OWNER_CHANGED : 방장·역할·내 역할 갱신', () => {
    store.applyEvent(ev('OWNER_CHANGED', { ownerId: 'u2' }));
    expect(store.snapshot.room.ownerId).toBe('u2');
    expect(store.snapshot.members.find((m) => m.userId === 'u2').role).toBe('OWNER');
    expect(store.snapshot.members.find((m) => m.userId === 'me').role).toBe('EDITOR');
    expect(store.snapshot.me.role).toBe('EDITOR');
  });

  it('ROOM_UPDATED / INVITE_RESET / ROOM_DELETED', () => {
    store.applyEvent(ev('ROOM_UPDATED', { title: '부산' }));
    expect(store.snapshot.room.title).toBe('부산');
    store.applyEvent(ev('INVITE_RESET', { inviteToken: 'tok2' }));
    expect(store.snapshot.inviteToken).toBe('tok2');
    store.applyEvent(ev('ROOM_DELETED', {}));
    expect(store.deleted).toBe(true);
  });

  it('날짜 : DATE_WINDOW_SET / MY_DATES_UPDATED / TRIP_DATES_SET', () => {
    store.applyEvent(ev('DATE_WINDOW_SET', { start: '2026-12-01', end: '2026-12-10', availability: { me: ['2026-12-02'] }, tripStart: null, tripEnd: null }));
    expect(store.snapshot.room.dateWindowStart).toBe('2026-12-01');
    expect(store.snapshot.room.dateWindowEnd).toBe('2026-12-10');
    expect(store.snapshot.availability).toEqual({ me: ['2026-12-02'] });
    store.applyEvent(ev('MY_DATES_UPDATED', { userId: 'u2', days: ['2026-12-03'] }));
    expect(store.snapshot.availability.u2).toEqual(['2026-12-03']);
    store.applyEvent(ev('MY_DATES_UPDATED', { userId: 'u2', days: [] }));
    expect(store.snapshot.availability.u2).toBeUndefined();
    store.applyEvent(ev('TRIP_DATES_SET', { tripStart: '2026-12-02', tripEnd: '2026-12-04' }));
    expect(store.snapshot.room.tripStart).toBe('2026-12-02');
    expect(store.snapshot.room.tripEnd).toBe('2026-12-04');
  });

  it('BUDGET_SET', () => {
    store.applyEvent(ev('BUDGET_SET', { budgetPerPerson: 300000 }));
    expect(store.snapshot.room.budgetPerPerson).toBe(300000);
    store.applyEvent(ev('BUDGET_SET', { budgetPerPerson: null }));
    expect(store.snapshot.room.budgetPerPerson).toBeNull();
  });

  it('찜 : WISH_ADDED(중복 무시) / WISH_LIKED / WISH_REMOVED', () => {
    const wish = { wishId: 2, title: 'B', likeCount: 0, likedByMe: false };
    store.applyEvent(ev('WISH_ADDED', { wish }));
    store.applyEvent(ev('WISH_ADDED', { wish }));
    expect(store.snapshot.wishes.map((w) => w.wishId)).toEqual([1, 2]);
    // 남이 눌렀다 : 개수만
    store.applyEvent(ev('WISH_LIKED', { wishId: 2, likeCount: 1, userId: 'u2', liked: true }));
    expect(store.snapshot.wishes[1]).toMatchObject({ likeCount: 1, likedByMe: false });
    // 내가 눌렀다 : likedByMe 도
    store.applyEvent(ev('WISH_LIKED', { wishId: 2, likeCount: 2, userId: 'me', liked: true }, { userId: 'me', name: '민수' }));
    expect(store.snapshot.wishes[1]).toMatchObject({ likeCount: 2, likedByMe: true });
    store.applyEvent(ev('WISH_LIKED', { wishId: 2, likeCount: 1, userId: 'me', liked: false }));
    expect(store.snapshot.wishes[1].likedByMe).toBe(false);
    store.applyEvent(ev('WISH_REMOVED', { wishId: 1 }));
    expect(store.snapshot.wishes.map((w) => w.wishId)).toEqual([2]);
  });

  it('할 일 : TASK_ADDED(중복 무시) / TASK_UPDATED / TASK_REMOVED', () => {
    store.applyEvent(ev('TASK_ADDED', { task: { taskId: 2, title: 'n', done: false } }));
    store.applyEvent(ev('TASK_ADDED', { task: { taskId: 2, title: 'n', done: false } }));
    expect(store.snapshot.tasks).toHaveLength(2);
    store.applyEvent(ev('TASK_UPDATED', { task: { taskId: 1, title: 't2', done: true } }));
    expect(store.snapshot.tasks[0]).toMatchObject({ title: 't2', done: true });
    store.applyEvent(ev('TASK_REMOVED', { taskId: 1 }));
    expect(store.snapshot.tasks.map((t) => t.taskId)).toEqual([2]);
  });

  it('PRESENCE : 접속 중·보는 중 갱신', () => {
    store.applyEvent(ev('PRESENCE', { online: ['u2'], viewing: { u2: 3 } }, null));
    expect(store.snapshot.members.map((m) => m.online)).toEqual([false, true]);
    expect(store.snapshot.viewing).toEqual({ u2: 3 });
  });

  it('다른 방 이벤트·모르는 type 은 무시한다', () => {
    store.applyEvent({ ...ev('ROOM_UPDATED', { title: 'x' }), roomId: 'other' });
    store.applyEvent(ev('SOMETHING_NEW', {}));
    expect(store.snapshot.room.title).toBe('제주');
  });

  it('스냅샷이 없을 때 이벤트가 와도 죽지 않는다', () => {
    store.$reset();
    expect(() => store.applyEvent(ev('CHAT', { messageId: 1 }))).not.toThrow();
  });

  it('isManager 와 ROLE_CHANGED / PERMISSION_REQUESTED / PERMISSION_DECIDED', () => {
    expect(store.isOwner).toBe(true);
    expect(store.isManager).toBe(true);

    // 권한 요청 수신 → 방장 목록에 추가
    store.applyEvent(ev('PERMISSION_REQUESTED', { requestId: 11, userId: 'u2', userName: '지영', status: 'PENDING' }));
    expect(store.permissionRequests).toHaveLength(1);

    // 승인 이벤트 → 역할 MANAGER, 대기 목록 제거
    store.applyEvent(ev('ROLE_CHANGED', { userId: 'u2', role: 'MANAGER' }));
    store.applyEvent(ev('PERMISSION_DECIDED', { requestId: 11, userId: 'u2', status: 'APPROVED' }));
    expect(store.snapshot.members.find((m) => m.userId === 'u2').role).toBe('MANAGER');
    expect(store.permissionRequests).toHaveLength(0);

    // 내가 MANAGER 가 되면 isOwner 는 false, isManager 는 true
    store.applyEvent(ev('OWNER_CHANGED', { ownerId: 'u2' }));
    expect(store.isOwner).toBe(false);
    expect(store.isManager).toBe(false);
    store.applyEvent(ev('ROLE_CHANGED', { userId: 'me', role: 'MANAGER' }));
    expect(store.isOwner).toBe(false);
    expect(store.isManager).toBe(true);
  });

  it('공동 방장도 권한 요청 PERMISSION_REQUESTED 를 받는다', () => {
    store.snapshot.me.role = 'MANAGER';
    expect(store.isManager).toBe(true);
    store.applyEvent(ev('PERMISSION_REQUESTED', { requestId: 12, userId: 'u2', userName: '지영', status: 'PENDING' }));
    expect(store.permissionRequests).toHaveLength(1);
  });

  it('직접 지정으로 ROLE_CHANGED(MANAGER) 가 오면 해당 멤버 역할이 바뀌고 대기 요청이 사라진다', () => {
    store.applyEvent(ev('PERMISSION_REQUESTED', { requestId: 13, userId: 'u2', userName: '지영', status: 'PENDING' }));
    store.applyEvent(ev('ROLE_CHANGED', { userId: 'u2', role: 'MANAGER' }));
    expect(store.snapshot.members.find((m) => m.userId === 'u2').role).toBe('MANAGER');
    expect(store.permissionRequests).toHaveLength(0);
  });
});
