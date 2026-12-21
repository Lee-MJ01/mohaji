<script setup>
/*
 * 방 머리글: 이름(방장은 눌러서 바꾸기)·상태 배지·멤버 얼굴·링크 복사·친구 초대·방장 메뉴/나가기.
 * 서버가 보내는 이벤트와 같은 결과를 내 화면에도 바로 적용한다(같은 이벤트가 또 와도 결과는 같다).
 */
import { computed, inject, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { friendsApi } from '@/api/friends';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { useConfirmStore } from '@/stores/confirm';
import { avatarColor, avatarLabel } from '@/utils/avatar';
import { inviteUrl } from '@/utils/room';
import { invitableFriends } from '@/utils/friends';
import { useKeepInViewport } from '@/composables/useKeepInViewport';

defineProps({ offline: { type: Boolean, default: false } });
const emit = defineEmits(['gone']); // 내가 나갔거나 방을 지웠을 때 → 화면 쪽에서 목록으로 이동

const room = useRoomStore();
const toast = useToastStore();
const confirm = useConfirmStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const snap = computed(() => room.snapshot);
const roomId = computed(() => snap.value.room.roomId);
const others = computed(() => snap.value.members.filter((m) => m.userId !== room.myId));
const managers = computed(() => snap.value.members.filter((m) => m.role === 'MANAGER'));
const editors = computed(() => snap.value.members.filter((m) => m.role === 'EDITOR'));
// 공동 방장은 일반 멤버만 내보낼 수 있고, 방장은 모두 내보낼 수 있다
const kickable = computed(() => (room.isOwner ? others.value : editors.value));
const pickList = computed(() => {
  if (pick.value === 'demote') return managers.value;
  if (pick.value === 'appoint') return editors.value;
  if (pick.value === 'kick') return kickable.value;
  return others.value;
});

// ---------- 방 이름 바꾸기 ----------
const editing = ref(false);
const draft = ref('');
const titleInput = ref(null);

async function startEdit() {
  if (!room.isManager) return;
  draft.value = snap.value.room.title;
  editing.value = true;
  await nextTick();
  titleInput.value?.focus();
  titleInput.value?.select();
}
async function saveTitle() {
  if (!editing.value) return;
  const title = draft.value.trim();
  editing.value = false;
  if (!title || title === snap.value.room.title) return;
  try {
    await roomsApi.rename(roomId.value, title);
    room.applyEvent({ type: 'ROOM_UPDATED', roomId: roomId.value, payload: { title } });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

// ---------- 링크 복사 ----------
async function copyLink() {
  const url = inviteUrl(snap.value.inviteToken);
  try {
    await navigator.clipboard.writeText(url);
  } catch {
    // 클립보드 권한이 없는 환경: 임시 입력칸으로 복사
    const ta = document.createElement('textarea');
    ta.value = url;
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand('copy'); } catch { /* 복사 실패는 아래 안내로 갈음 */ }
    ta.remove();
  }
  toast.show('링크를 복사했어요', 'ok');
}

// ---------- 친구 초대 (링크 없이 바로) ----------
const inviting = ref(false);
const friendList = ref(null); // null = 불러오는 중
const adding = ref('');
const candidates = computed(() => invitableFriends(friendList.value || [], snap.value.members));

async function openInvite() {
  inviting.value = true;
  friendList.value = null;
  try {
    friendList.value = (await friendsApi.list()).friends;
  } catch (e) {
    inviting.value = false;
    toast.show(e.message, 'err');
  }
}

async function addFriend(f) {
  adding.value = f.userId;
  try {
    const member = await roomsApi.addFriend(roomId.value, f.userId);
    room.applyEvent({ type: 'MEMBER_JOINED', roomId: roomId.value, payload: member });
    toast.show(`${f.userName}님을 방에 넣었어요`, 'ok');
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    adding.value = '';
  }
}

// ---------- 방장 메뉴 ----------
const menuOpen = ref(false);
const menuPanel = ref(null);
useKeepInViewport(menuPanel, menuOpen, { top: 84 });
// 메뉴가 열려 있는 동안 Esc 로 닫는다 (포커스 위치와 상관없이)
function onMenuKey(e) { if (e.key === 'Escape') menuOpen.value = false; }
watch(menuOpen, (open) => {
  if (open) document.addEventListener('keydown', onMenuKey);
  else document.removeEventListener('keydown', onMenuKey);
});
onBeforeUnmount(() => document.removeEventListener('keydown', onMenuKey));
const pick = ref(null); // 'kick' | 'owner' | 'demote' | 'appoint' : 멤버를 고르는 창

async function resetInvite() {
  menuOpen.value = false;
  const ok = await confirm.ask({
    title: '초대 링크를 새로 만들까요?',
    message: '예전 링크로는 더 못 들어와요. 새 링크는 다시 복사해서 전해 주세요.',
    okText: '새로 만들기',
  });
  if (!ok) return;
  try {
    const res = await roomsApi.resetInvite(roomId.value);
    room.applyEvent({ type: 'INVITE_RESET', roomId: roomId.value, payload: { inviteToken: res.inviteToken } });
    toast.show('새 링크를 만들었어요. 링크 복사를 눌러 전해 주세요.', 'ok');
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

function openPick(kind) {
  menuOpen.value = false;
  pick.value = kind;
}

async function choose(member) {
  const kind = pick.value;
  pick.value = null;
  const ok = kind === 'kick'
    ? await confirm.ask({
      title: `${member.userName}님을 내보낼까요?`,
      message: '내보내면 이 방을 더는 볼 수 없어요. 그 사람이 정한 가능한 날과 👍도 지워져요.',
      okText: '내보내기', danger: true,
    })
    : kind === 'appoint'
      ? await confirm.ask({
        title: `${member.userName}님을 공동 방장으로 지정할까요?`,
        message: '공동 방장은 방장처럼 계획안 확정, 방 이름·초대 링크 관리, 일반 멤버 내보내기를 할 수 있어요. 방 삭제와 방장 넘기기는 방장만 해요.',
        okText: '지정하기',
      })
    : kind === 'demote'
      ? await confirm.ask({
        title: `${member.userName}님의 공동 방장 권한을 해제할까요?`,
        message: '해제하면 날짜와 예산은 방장이나 다른 공동 방장만 바꿀 수 있어요.',
        okText: '권한 해제', danger: true,
      })
      : await confirm.ask({
        title: `방장을 ${member.userName}님께 넘길까요?`,
        message: '넘기면 나는 일반 멤버가 되고, 방 설정은 새 방장만 바꿀 수 있어요.',
        okText: '넘기기',
      });
  if (!ok) return;
  try {
    if (kind === 'kick') {
      await roomsApi.removeMember(roomId.value, member.userId);
      room.applyEvent({ type: 'MEMBER_KICKED', roomId: roomId.value, payload: { userId: member.userId } });
      toast.show(`${member.userName}님을 내보냈어요`, 'ok');
    } else if (kind === 'appoint') {
      await roomsApi.appointManager(roomId.value, member.userId);
      room.applyEvent({ type: 'ROLE_CHANGED', roomId: roomId.value, payload: { userId: member.userId, role: 'MANAGER' } });
      room.applyEvent({ type: 'PERMISSION_DECIDED', roomId: roomId.value, payload: { userId: member.userId, status: 'APPROVED' } });
      toast.show(`${member.userName}님을 공동 방장으로 지정했어요`, 'ok');
    } else if (kind === 'demote') {
      await roomsApi.revokeManager(roomId.value, member.userId);
      room.applyEvent({ type: 'ROLE_CHANGED', roomId: roomId.value, payload: { userId: member.userId, role: 'EDITOR' } });
      toast.show(`${member.userName}님의 공동 방장 권한을 해제했어요`, 'ok');
    } else {
      await roomsApi.transferOwner(roomId.value, member.userId);
      room.applyEvent({ type: 'OWNER_CHANGED', roomId: roomId.value, payload: { ownerId: member.userId } });
      toast.show(`방장을 ${member.userName}님께 넘겼어요`, 'ok');
    }
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

async function removeRoom() {
  menuOpen.value = false;
  const ok = await confirm.ask({
    title: '방을 삭제할까요?',
    message: '대화·찜·할 일이 모두 사라지고 되돌릴 수 없어요. 멤버 모두 이 방에서 나가게 돼요.',
    okText: '삭제하기', danger: true,
  });
  if (!ok) return;
  try {
    await roomsApi.remove(roomId.value);
    toast.show('방을 삭제했어요', 'ok');
    emit('gone');
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

// ---------- 일반 멤버: 방 나가기 ----------
async function leave() {
  const ok = await confirm.ask({
    title: '방에서 나갈까요?',
    message: '내가 정한 가능한 날과 👍는 지워져요. 다시 들어오려면 초대 링크가 필요해요.',
    okText: '나가기', danger: true,
  });
  if (!ok) return;
  try {
    await roomsApi.removeMember(roomId.value, room.myId);
    emit('gone');
  } catch (e) {
    toast.show(e.message, 'err');
  }
}
</script>

<template>
  <header class="rh" :class="{ 'rm-flash': flashes.title }">
    <div class="rh-main">
      <div class="rh-title">
        <input
          v-if="editing" ref="titleInput" v-model="draft" class="input title-input" maxlength="40" aria-label="방 이름"
          @keydown.enter.prevent="saveTitle" @keydown.esc="editing = false" @blur="saveTitle"
        >
        <h1 v-else class="title" :class="{ editable: room.isManager }" :title="room.isManager ? '눌러서 이름 바꾸기' : ''" @click="startEdit">
          {{ snap.room.title }}<span v-if="room.isManager" class="pen" aria-hidden="true">✎</span>
        </h1>
        <span class="tag" :class="{ forest: snap.room.status === 'CONFIRMED' }">
          {{ snap.room.status === 'CONFIRMED' ? '확정' : '계획 중' }}
        </span>
        <span v-if="offline" class="conn">다시 연결하는 중…</span>
        <span v-if="flashes.title" class="rm-who">{{ flashes.title }}</span>
      </div>

      <div class="rh-actions">
        <button class="btn btn-sm" type="button" @click="copyLink">🔗 링크 복사</button>
        <button class="btn btn-sm" type="button" @click="openInvite">👥 친구 초대</button>
        <div v-if="room.isManager" class="menu-wrap">
          <button
            class="btn btn-sm" type="button" aria-haspopup="menu" :aria-expanded="menuOpen"
            @click="menuOpen = !menuOpen"
          >방 관리 ▾</button>
          <template v-if="menuOpen">
            <div class="menu-back" @click="menuOpen = false"></div>
            <div ref="menuPanel" class="menu-panel" role="menu" @keydown.esc="menuOpen = false">
              <button role="menuitem" type="button" @click="resetInvite">초대 링크 새로 만들기</button>
              <button role="menuitem" type="button" :disabled="!editors.length" @click="openPick('appoint')">공동 방장 지정</button>
              <button v-if="room.isOwner" role="menuitem" type="button" :disabled="!managers.length" @click="openPick('demote')">공동 방장 해제</button>
              <button role="menuitem" type="button" :disabled="!kickable.length" @click="openPick('kick')">멤버 내보내기</button>
              <button v-if="room.isOwner" role="menuitem" type="button" :disabled="!others.length" @click="openPick('owner')">방장 넘기기</button>
              <button v-if="room.isOwner" role="menuitem" type="button" class="danger" @click="removeRoom">방 삭제</button>
              <button v-else role="menuitem" type="button" class="leave" @click="menuOpen = false; leave()">방 나가기</button>
            </div>
          </template>
        </div>
        <button v-else class="btn btn-sm btn-ghost" type="button" @click="leave">방 나가기</button>
      </div>
    </div>

    <ul class="faces" aria-label="함께하는 사람">
      <li v-for="m in snap.members" :key="m.userId" :title="m.online ? '지금 보고 있어요' : '지금은 자리에 없어요'">
        <span class="avatar" :class="{ on: m.online }" :style="{ background: avatarColor(m.userId || m.userName) }" aria-hidden="true">{{ Array.from(avatarLabel(m.userName))[0] }}</span>
        <span class="nm">
          {{ m.userName }}
          <span v-if="m.role === 'OWNER'" class="role-badge owner" title="방장"><span aria-hidden="true">★</span> 방장</span>
          <span v-else-if="m.role === 'MANAGER'" class="role-badge manager" title="공동 방장"><span aria-hidden="true">★</span> 공동 방장</span>
        </span>
      </li>
    </ul>

    <!-- 친구 초대 창 -->
    <div v-if="inviting" class="modal-backdrop" @click.self="inviting = false" @keydown.esc="inviting = false">
      <div class="modal" role="dialog" aria-modal="true" aria-labelledby="invite-title">
        <h3 id="invite-title">친구 초대</h3>
        <p>누르면 링크 없이 바로 이 방에 들어와요.</p>
        <p v-if="!friendList" class="muted">불러오는 중…</p>
        <p v-else-if="!friendList.length" class="muted">
          아직 친구가 없어요. <RouterLink to="/friends">친구 화면</RouterLink>에서 아이디로 요청하거나, 링크를 복사해 보내 주세요.
        </p>
        <p v-else-if="!candidates.length" class="muted">친구가 모두 이 방에 있어요.</p>
        <div v-else class="list-pick">
          <button v-for="f in candidates" :key="f.userId" type="button" :disabled="!!adding" @click="addFriend(f)">
            {{ f.userName }} <small class="muted">{{ f.userId }}</small>{{ adding === f.userId ? ' · 넣는 중…' : '' }}
          </button>
        </div>
        <div class="form-actions"><button class="btn btn-sm" type="button" @click="inviting = false">닫기</button></div>
      </div>
    </div>

    <!-- 멤버 고르기 창 (내보내기·방장 넘기기·공동 방장 지정·해제) -->
    <div v-if="pick" class="modal-backdrop" @click.self="pick = null" @keydown.esc="pick = null">
      <div class="modal" role="dialog" aria-modal="true">
        <h3>
          {{ pick === 'kick' ? '누구를 내보낼까요?' : pick === 'demote' ? '누구의 공동 방장 권한을 해제할까요?' : pick === 'appoint' ? '누구를 공동 방장으로 지정할까요?' : '누구에게 방장을 넘길까요?' }}
        </h3>
        <p>한 사람을 골라 주세요.</p>
        <div class="list-pick">
          <button v-for="m in pickList" :key="m.userId" type="button" @click="choose(m)">
            {{ m.userName }}
            <span v-if="m.role === 'MANAGER'" class="role-badge manager"><span aria-hidden="true">★</span> 공동 방장</span>
          </button>
        </div>
        <div class="form-actions"><button class="btn btn-sm" type="button" @click="pick = null">닫기</button></div>
      </div>
    </div>
  </header>
</template>

<style scoped>
.rh { padding: 28px 0 12px; display: grid; gap: 14px; }
.rh-main { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; flex-wrap: wrap; }
.rh-title { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; min-width: 0; }
.title { font-size: clamp(24px, 3vw, 34px); overflow-wrap: anywhere; }
.title.editable { cursor: pointer; }
.title.editable:hover .pen { opacity: 1; }
.pen { margin-left: 8px; font-size: .5em; opacity: .35; vertical-align: middle; }
.title-input { width: min(360px, 80vw); font-size: 18px; font-weight: 700; }
.conn { color: var(--muted); font-size: 13px; }
.rh-actions { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
.menu-wrap { position: relative; }
/* 투명 배경은 버튼 아래에 깔아 \"방 관리 ▾\" 를 다시 눌러 닫을 수 있게 한다 */
.menu-wrap > button { position: relative; z-index: 22; }
.menu-back { position: fixed; inset: 0; z-index: 20; }
.menu-panel { position: absolute; right: 0; top: calc(100% + 6px); z-index: 21; min-width: 200px; display: grid; padding: 6px; background: var(--white); border: var(--bd); border-radius: var(--r); box-shadow: var(--sh-sm); }
.menu-panel button { text-align: left; border: 0; background: none; padding: 9px 10px; border-radius: 8px; font-weight: 600; font-size: 14px; cursor: pointer; }
.menu-panel button:hover:not(:disabled) { background: var(--case-s); }
.menu-panel button:disabled { color: var(--muted); cursor: default; }
.menu-panel button.danger { background: var(--risk); color: var(--white); margin-top: 4px; }
.menu-panel button.danger:hover { background: color-mix(in srgb, var(--risk) 85%, var(--navy)); }
.menu-panel button.leave { color: var(--risk); }
.faces { display: flex; flex-wrap: wrap; gap: 8px; list-style: none; padding: 0; margin: 0; }
.faces li { display: flex; align-items: center; gap: 8px; padding: 4px 12px 4px 6px; max-width: 100%; border: 1.5px solid var(--line); border-radius: 999px; background: var(--white); font-weight: 700; font-size: 14px; overflow-wrap: anywhere; }
.nm { display: inline-flex; align-items: center; gap: 5px; flex-wrap: wrap; }
.role-badge { display: inline-flex; align-items: center; gap: 4px; padding: 2px 7px; border-radius: 8px; font-size: 11px; font-weight: 800; color: var(--navy); background: var(--mustard-s); }
.role-badge.owner, .list-pick .role-badge { background: var(--go); }
.avatar { display: grid; place-items: center; width: 28px; height: 28px; flex: none; border-radius: 50%; background: var(--go); position: relative; font-size: 14px; font-weight: 800; color: var(--navy); }
.avatar.on::after { content: ''; position: absolute; right: -3px; bottom: -3px; width: 11px; height: 11px; border-radius: 50%; background: var(--forest); border: 2px solid var(--white); }
</style>
