<script setup>
/*
 * 방 화면: 머리글 + 탭(한눈에·날짜·찜·계획안·할 일) + 대화.
 * 서버가 보내는 변화는 스토어가 조각만 바꾸고, 남이 바꾼 것은 잠깐 강조해서 알려 준다.
 * 모바일(768px 미만)에서는 대화가 아래에서 올라오는 창이 된다.
 */
import { computed, onBeforeUnmount, onMounted, provide, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { useRoomSocket } from '@/composables/useRoomSocket';
import { useAuthStore } from '@/stores/auth';
import { decideAfterReloadFailure, flashOf } from '@/utils/room';
import EmptyBox from '@/components/common/EmptyBox.vue';
import RoomHeader from '@/components/room/RoomHeader.vue';
import RoomChat from '@/components/room/RoomChat.vue';
import RoomOverview from '@/components/room/RoomOverview.vue';
import DatePoll from '@/components/room/DatePoll.vue';
import WishBoard from '@/components/room/WishBoard.vue';
import ProposalBoard from '@/components/room/ProposalBoard.vue';
import TasteBoard from '@/components/room/TasteBoard.vue';
import RoomStageBar from '@/components/room/RoomStageBar.vue';
import TaskList from '@/components/room/TaskList.vue';
import ExpenseBoard from '@/components/room/ExpenseBoard.vue';

const route = useRoute();
const router = useRouter();
const room = useRoomStore();
const toast = useToastStore();
const auth = useAuthStore();
const roomId = route.params.id;
const proposalRevision = ref(0);
const costRevision = ref(0); // 계획안 경비 값만 바뀜 (PROPOSAL_COST)
const expenseRevision = ref(0);

const loadError = ref('');
const loading = ref(true);
let leaving = false;

// 더 이상 이 방을 볼 수 없을 때(내보내짐·방 삭제·들어갈 수 없음) 안내하고 목록으로
function leaveRoom(message, type = 'err') {
  if (leaving) return;
  leaving = true;
  socket.stop();
  if (message) toast.show(message, type);
  router.replace('/rooms');
}

// 로그인이 끝났을 때 : 연결을 멈추고 공통 세션 만료 처리로 로그인 화면으로 전환한다 (한 번만)
function sessionExpired() {
  if (leaving) return;
  leaving = true;
  socket.stop();
  if (auth.isLoggedIn) {
    Promise.resolve(auth.expireSession(router)).catch(() => {});
  } else {
    toast.show('로그인이 끝났어요. 다시 로그인해 주세요.', 'err');
    router.replace({ name: 'login', query: { redirect: route.fullPath } });
  }
}

async function reload() {
  try {
    await room.load(roomId);
    await room.loadPermissionState(roomId);
    proposalRevision.value++;
    expenseRevision.value++;
    loadError.value = '';
  } catch (e) {
    const next = decideAfterReloadFailure(e.status);
    if (next === 'kicked') leaveRoom('이 방에 들어갈 수 없어요.');
    else if (next === 'login') sessionExpired();
    else if (!room.snapshot) loadError.value = e.message;
  } finally {
    loading.value = false;
  }
}

// ---------- 남이 바꾼 내용 잠깐 알리기 ----------
const flashes = reactive({});
const timers = {};
provide('roomFlash', { flashes });
function flash(f) {
  clearTimeout(timers[f.key]);
  flashes[f.key] = f.text;
  timers[f.key] = setTimeout(() => { delete flashes[f.key]; }, 3500);
}
onBeforeUnmount(() => Object.values(timers).forEach(clearTimeout));

room.$reset();
// 지금 보고 있는 계획안 — 다른 멤버 화면에 "👀 ○○님이 보는 중"으로 보인다
const viewingProposal = ref(null);
const socket = useRoomSocket(roomId, {
  onEvent: (e) => {
    room.applyEvent(e);
    if (e.type === 'OWNER_CHANGED') room.loadPermissionState(roomId);
    if (['PROPOSALS_CHANGED', 'PROPOSAL_OP', 'OWNER_CHANGED', 'TRIP_DATES_SET', 'BUDGET_SET'].includes(e.type)) proposalRevision.value++;
    if (['EXPENSE_CHANGED', 'BUDGET_SET'].includes(e.type)) expenseRevision.value++;
    if (e.type === 'PROPOSAL_COST') costRevision.value++;
    if (e.type === 'PROPOSAL_OP' && e.actor?.userId !== room.myId && tab.value === 'plans')
      toast.show((e.actor?.name || '멤버') + (e.payload?.op?.type === 'MOVE_ITEM' ? '님이 장소를 옮겼어요.' : '님이 계획안을 수정했어요.'));
    const f = flashOf(e, room.myId);
    if (f) flash(f);
  },
  // 연결될 때마다 방 상태를 새로 받아 놓친 변화를 메우고, 보고 있던 계획안을 다시 알린다(서버는 끊기면 잊는다)
  onReconnect: () => { reload(); if (viewingProposal.value != null) socket.setViewing(viewingProposal.value); },
  onDenied: () => leaveRoom('이 방에 들어갈 수 없어요.'),
  onConnectFailed: reload, // 연결이 계속 안 붙으면 방 정보를 다시 받아 보고, 401 이면 로그인으로
});
onMounted(reload);

watch(() => room.kicked, (v) => { if (v) leaveRoom('이 방에서 나가게 되었어요.'); });
watch(() => room.deleted, (v) => { if (v) leaveRoom('방이 없어졌어요.'); });

watch(viewingProposal, (v) => socket.setViewing(v));

const offline = computed(() => socket.status.value === 'offline' || socket.status.value === 'connecting');

// ---------- 탭 ----------
const TABS = [
  { id: 'overview', label: '한눈에' },
  { id: 'dates', label: '날짜' },
  { id: 'wishes', label: '찜' },
  { id: 'taste', label: '취향' },
  { id: 'plans', label: '계획안' },
  { id: 'tasks', label: '할 일' },
  { id: 'expenses', label: '정산' },
];
const validTabs = new Set(TABS.map((t) => t.id));
const tab = computed(() => validTabs.has(route.query.tab) ? route.query.tab : 'overview');
function selectTab(value) {
  if (!validTabs.has(value) || value === tab.value) return;
  router.replace({ query: { ...route.query, tab: value === 'overview' ? undefined : value }, hash: route.hash });
}

// ---------- 대화 (모바일은 아래 창) ----------
const chatOpen = ref(false);
// 계획안을 함께 편집하는 동안은 PC 에서도 대화를 접고(💬 버튼으로 열기) 편집기·지도를 넓게 쓴다
const editingPlan = ref(false);
const wide = computed(() => editingPlan.value && tab.value === 'plans');
const unread = ref(0);
const lastMessageId = computed(() => room.snapshot?.messages?.at(-1)?.messageId);
watch(lastMessageId, (id, old) => {
  const last = room.snapshot?.messages?.at(-1);
  if (old != null && id > old && !chatOpen.value && last?.userId !== room.myId) unread.value += 1;
});
watch(chatOpen, (v) => { if (v) unread.value = 0; });
</script>

<template>
  <main class="wrap room-page" :class="{ wide }">
    <div v-if="loading && !loadError" class="sk-card skeleton" style="height:160px"></div>
    <EmptyBox v-else-if="loadError || !room.snapshot" em="🚫" title="방을 열 수 없어요" :desc="loadError">
      <RouterLink class="btn" to="/rooms">내 여행방 보기</RouterLink>
    </EmptyBox>
    <template v-else>
      <RoomHeader :offline="offline" @gone="leaveRoom('', 'ok')" />
      <RoomStageBar :room-id="roomId" :revision="proposalRevision" @goto="selectTab" />

      <div class="layout">
        <section class="main">
          <div class="tabs room-tabs" role="tablist">
            <button
              v-for="t in TABS" :key="t.id" type="button" role="tab" :class="{ on: tab === t.id }"
              :aria-selected="tab === t.id" @click="selectTab(t.id)"
            >{{ t.label }}</button>
          </div>

          <RoomOverview v-if="tab === 'overview'" @goto="selectTab" />
          <DatePoll v-else-if="tab === 'dates'" />
          <WishBoard v-else-if="tab === 'wishes'" />
          <ProposalBoard v-else-if="tab === 'plans'" :room-id="roomId" :revision="proposalRevision" :cost-revision="costRevision" :budget="room.snapshot?.room?.budgetPerPerson" @editing="editingPlan = $event" @viewing="viewingProposal = $event" />
          <TaskList v-else-if="tab === 'tasks'" />
          <TasteBoard v-else-if="tab === 'taste'" />
          <ExpenseBoard v-else-if="tab === 'expenses'" :revision="expenseRevision" />
        </section>

        <aside class="chat-col" :class="{ open: chatOpen }">
          <RoomChat :sheet="chatOpen" @close="chatOpen = false" />
        </aside>
      </div>

      <button class="chat-fab btn btn-coral" type="button" :aria-expanded="chatOpen" @click="chatOpen = true">
        💬 대화<span v-if="unread" class="badge">{{ unread > 9 ? '9+' : unread }}</span>
      </button>
      <div v-if="chatOpen" class="chat-back" @click="chatOpen = false"></div>
    </template>
  </main>
</template>

<style scoped>
.room-page { padding-bottom: 60px; }
.layout { display: grid; grid-template-columns: minmax(0, 1fr) 360px; gap: 20px; align-items: start; }
.room-tabs { margin-top: 12px; background: var(--white); border-radius: var(--r-lg); }
@media (min-width: 768px) {
  .room-tabs { padding: 10px 12px 12px; }
}
.chat-col { position: sticky; top: calc(var(--header-h, 72px) + 24px); height: calc(100vh - var(--header-h, 72px) - 56px); min-height: 360px; }
.chat-fab, .chat-back { display: none; }

/* 넓게 편집 : 대화 칸을 빼고 편집기를 전체 폭으로, 대화는 오른쪽 아래에서 여는 창 */
.wide .layout { grid-template-columns: minmax(0, 1fr); }
.wide .chat-col { display: none; position: fixed; right: 16px; bottom: 16px; top: auto; left: auto; width: min(380px, calc(100vw - 32px)); height: min(70vh, 620px); min-height: 0; z-index: calc(var(--z-modal, 100) + 1); }
.wide .chat-col.open { display: block; animation: sheetUp .25s ease-out; }
.wide .chat-back { display: block; position: fixed; inset: 0; z-index: var(--z-modal, 100); background: color-mix(in srgb, var(--navy) 25%, transparent); }
.wide .chat-fab { display: inline-flex; position: fixed; right: 16px; bottom: 16px; z-index: 30; box-shadow: var(--sh-sm); }
.wide .chat-fab .badge { margin-left: 6px; min-width: 20px; padding: 0 6px; border-radius: 999px; background: var(--white); color: var(--coral); font-size: 12px; line-height: 20px; }

@media (max-width: 767px) {
  .layout { grid-template-columns: minmax(0, 1fr); }
  .chat-col { display: none; position: fixed; left: 0; right: 0; bottom: 0; top: auto; height: 78vh; min-height: 0; z-index: calc(var(--z-modal, 100) + 1); }
  .chat-col.open { display: block; animation: sheetUp .25s ease-out; }
  .chat-back { display: block; position: fixed; inset: 0; z-index: var(--z-modal, 100); background: color-mix(in srgb, var(--navy) 45%, transparent); }
  .chat-fab { display: inline-flex; position: fixed; right: 16px; bottom: 16px; z-index: 30; box-shadow: var(--sh-sm); }
  .chat-fab .badge { margin-left: 6px; min-width: 20px; padding: 0 6px; border-radius: 999px; background: var(--white); color: var(--coral); font-size: 12px; line-height: 20px; }
}
@keyframes sheetUp { from { transform: translateY(100%); } }
</style>

<style>
/* 방 화면 공통: 남이 바꾼 칸을 잠깐 강조하고 "○○님이 …" 표시를 붙인다 */
.rm-flash { animation: rmFlash 1s ease-out; }
.rm-who { display: inline-block; font-size: 12px; font-weight: 700; color: var(--coral); background: var(--coral-s); border-radius: 999px; padding: 0 9px; }
@keyframes rmFlash { 0%, 40% { background-color: var(--mustard); box-shadow: 0 0 0 4px var(--mustard); } 100% { box-shadow: 0 0 0 0 transparent; } }
@media (prefers-reduced-motion: reduce) { .rm-flash { animation: none; outline: 3px solid var(--mustard); } }
</style>
