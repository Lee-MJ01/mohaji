import { defineStore } from 'pinia';
import { roomsApi } from '@/api/rooms';

const byId = (key, id) => (x) => x[key] === id;

/** messageId 기준으로 합치고(중복 제거) 오름차순 정렬 */
function mergeMessages(current, incoming) {
  const map = new Map(current.map((m) => [m.messageId, m]));
  incoming.forEach((m) => { if (!map.has(m.messageId)) map.set(m.messageId, m); });
  return [...map.values()].sort((a, b) => a.messageId - b.messageId);
}

/**
 * 지금 보고 있는 방 하나의 상태.
 * 서버 이벤트(payload = 바뀐 조각의 새 상태)를 받아 그 조각만 교체한다.
 * 같은 이벤트가 두 번 와도(내 요청의 응답 + 이벤트) 결과가 같도록 만든다.
 */
export const useRoomStore = defineStore('room', {
  state: () => ({ snapshot: null, kicked: false, deleted: false }),
  getters: {
    isOwner: (s) => s.snapshot?.me?.role === 'OWNER',
    myId: (s) => s.snapshot?.me?.userId ?? null,
  },
  actions: {
    /** 방 전체 상태를 (다시) 받는다. 재접속 때도 이걸로 복구한다 */
    async load(roomId) {
      const snap = await roomsApi.snapshot(roomId);
      this.snapshot = snap;
      this.kicked = false;
      this.deleted = false;
      return snap;
    },

    /** 대화 더 불러오기: 오래된 메시지를 합친다 */
    prependMessages(list, hasMore) {
      if (!this.snapshot) return;
      this.snapshot.messages = mergeMessages(this.snapshot.messages, list);
      this.snapshot.hasMoreMessages = hasMore;
    },

    applyEvent(event) {
      const s = this.snapshot;
      if (!s || !event || (event.roomId && event.roomId !== s.room.roomId)) return;
      const p = event.payload || {};
      switch (event.type) {
        case 'CHAT':
          if (p.messageId != null) s.messages = mergeMessages(s.messages, [p]);
          break;
        case 'MEMBER_JOINED': {
          const i = s.members.findIndex(byId('userId', p.userId));
          if (i >= 0) s.members[i] = p;
          else s.members.push(p);
          break;
        }
        case 'MEMBER_LEFT':
          this.dropMember(p.userId);
          break;
        case 'MEMBER_KICKED':
          if (p.userId === s.me.userId) this.kicked = true;
          else this.dropMember(p.userId);
          break;
        case 'OWNER_CHANGED':
          s.room.ownerId = p.ownerId;
          s.members.forEach((m) => { m.role = m.userId === p.ownerId ? 'OWNER' : 'EDITOR'; });
          s.me.role = s.me.userId === p.ownerId ? 'OWNER' : 'EDITOR';
          break;
        case 'ROOM_UPDATED':
          s.room.title = p.title;
          break;
        case 'ROOM_DELETED':
          this.deleted = true;
          break;
        case 'INVITE_RESET':
          s.inviteToken = p.inviteToken;
          break;
        case 'DATE_WINDOW_SET':
          s.room.dateWindowStart = p.start;
          s.room.dateWindowEnd = p.end;
          s.availability = p.availability || {};
          s.room.tripStart = p.tripStart ?? null;
          s.room.tripEnd = p.tripEnd ?? null;
          break;
        case 'MY_DATES_UPDATED':
          if (p.days && p.days.length) s.availability[p.userId] = p.days;
          else delete s.availability[p.userId];
          break;
        case 'TRIP_DATES_SET':
          s.room.tripStart = p.tripStart ?? null;
          s.room.tripEnd = p.tripEnd ?? null;
          break;
        case 'BUDGET_SET':
          s.room.budgetPerPerson = p.budgetPerPerson ?? null;
          break;
        case 'WISH_ADDED':
          if (p.wish && !s.wishes.some(byId('wishId', p.wish.wishId))) s.wishes.push({ likedByMe: false, ...p.wish });
          break;
        case 'WISH_REMOVED':
          s.wishes = s.wishes.filter((w) => w.wishId !== p.wishId);
          break;
        case 'WISH_LIKED': {
          const w = s.wishes.find(byId('wishId', p.wishId));
          if (w) {
            w.likeCount = p.likeCount;
            if (p.userId === s.me.userId) w.likedByMe = !!p.liked;
          }
          break;
        }
        case 'TASK_ADDED':
          if (p.task && !s.tasks.some(byId('taskId', p.task.taskId))) s.tasks.push(p.task);
          break;
        case 'TASK_UPDATED': {
          const i = s.tasks.findIndex(byId('taskId', p.task?.taskId));
          if (i >= 0) s.tasks[i] = p.task;
          break;
        }
        case 'TASK_REMOVED':
          s.tasks = s.tasks.filter((t) => t.taskId !== p.taskId);
          break;
        case 'PRESENCE': {
          const online = new Set(p.online || []);
          s.members.forEach((m) => { m.online = online.has(m.userId); });
          s.viewing = p.viewing || {};
          break;
        }
        default:
          break; // 모르는 이벤트는 무시 (서버가 새 종류를 먼저 추가해도 화면이 깨지지 않게)
      }
    },

    /** 멤버를 빼고, 그 사람의 가능한 날·담당 표시도 지운다 (서버가 하는 일과 같게) */
    dropMember(userId) {
      const s = this.snapshot;
      s.members = s.members.filter((m) => m.userId !== userId);
      delete s.availability[userId];
      s.tasks.forEach((t) => {
        if (t.assigneeId === userId) { t.assigneeId = null; t.assigneeName = null; }
      });
    },
  },
});
