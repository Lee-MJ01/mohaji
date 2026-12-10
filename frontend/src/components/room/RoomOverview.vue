<script setup>
/* 한눈에: 권한 요청(방장)·여행 날짜·1인 예산·남은 할 일·찜 상위 3·계획안 자리 */
import { computed, inject, ref, watch } from 'vue';
import http from '@/api/http';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { bestDays, shortDay } from '@/utils/room';
import BudgetBox from './BudgetBox.vue';

const emit = defineEmits(['goto']);
const room = useRoomStore();
const toast = useToastStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const r = computed(() => room.snapshot.room);
const roomId = computed(() => r.value.roomId);
const memberCount = computed(() => room.snapshot.members.length);
const remaining = computed(() => room.snapshot.tasks.filter((t) => !t.done).length);
const topWishes = computed(() => [...room.snapshot.wishes]
  .sort((a, b) => b.likeCount - a.likeCount || a.wishId - b.wishId).slice(0, 3));
const suggest = computed(() => bestDays(room.snapshot.availability, memberCount.value, 3));
const tripText = computed(() => (r.value.tripStart
  ? (r.value.tripStart === r.value.tripEnd ? shortDay(r.value.tripStart) : `${shortDay(r.value.tripStart)} ~ ${shortDay(r.value.tripEnd)}`)
  : ''));

const decidingId = ref(null);

// 확정된 계획안 : 한눈에 카드에도 제목·득표를 보여 준다 (확정된 방일 때만 불러옴)
const confirmedId = computed(() => (r.value.status === 'CONFIRMED' ? r.value.confirmedProposalId : null));
const confirmedPlan = ref(null);
watch(confirmedId, async (id) => {
  confirmedPlan.value = null;
  if (!id) return;
  try {
    const { data } = await http.get(`/rooms/${roomId.value}/proposals`);
    if (confirmedId.value === id) confirmedPlan.value = data.proposals.find((p) => p.proposalId === id) || null;
  } catch { /* 못 불러와도 기본 안내만 보여 준다 */ }
}, { immediate: true });

async function decide(req, approve) {
  if (decidingId.value != null) return;
  decidingId.value = req.requestId;
  try {
    if (approve) {
      await roomsApi.approvePermission(roomId.value, req.requestId);
      room.applyEvent({ type: 'ROLE_CHANGED', roomId: roomId.value, payload: { userId: req.userId, role: 'MANAGER' } });
      room.applyEvent({ type: 'PERMISSION_DECIDED', roomId: roomId.value, payload: { requestId: req.requestId, userId: req.userId, status: 'APPROVED' } });
      toast.show(`${req.userName}님께 공동 방장 권한을 허락했어요`, 'ok');
    } else {
      await roomsApi.rejectPermission(roomId.value, req.requestId);
      room.applyEvent({ type: 'PERMISSION_DECIDED', roomId: roomId.value, payload: { requestId: req.requestId, userId: req.userId, status: 'REJECTED' } });
      toast.show('권한 요청을 정중히 넘겼어요');
    }
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    decidingId.value = null;
  }
}
</script>

<template>
  <div class="ov">
    <section v-if="room.isManager && room.permissionRequests.length" class="card wide perm-box" aria-label="대기 중인 권한 요청">
      <h3>권한 요청</h3>
      <ul class="perm-list">
        <li v-for="req in room.permissionRequests" :key="req.requestId" class="perm-row">
          <span class="perm-text">🙋 <b>{{ req.userName }}</b>님이 날짜·예산을 정할 권한을 요청했어요</span>
          <div class="perm-btns">
            <button class="btn btn-sm btn-coral" type="button" :disabled="decidingId === req.requestId" @click="decide(req, true)">허락</button>
            <button class="btn btn-sm btn-ghost" type="button" :disabled="decidingId === req.requestId" @click="decide(req, false)">괜찮아요</button>
          </div>
        </li>
      </ul>
    </section>

    <section class="card" :class="{ 'rm-flash': flashes.trip }">
      <h3>여행 날짜</h3>
      <template v-if="r.tripStart">
        <p class="big">{{ tripText }}</p>
      </template>
      <template v-else>
        <p class="muted">아직 정하지 않았어요.</p>
        <p v-if="suggest.length" class="sub">
          많이 되는 날: <span v-for="d in suggest" :key="d.day" class="chip">{{ shortDay(d.day) }} · {{ d.count }}명</span>
        </p>
      </template>
      <span v-if="flashes.trip" class="rm-who">{{ flashes.trip }}</span>
      <button class="btn btn-sm" type="button" @click="emit('goto', 'dates')">날짜 맞추러 가기</button>
    </section>

    <section class="card">
      <h3>예산·정산</h3>
      <BudgetBox />
      <button class="btn btn-sm" type="button" @click="emit('goto', 'expenses')">지출·정산 보기</button>
    </section>

    <section class="card" :class="{ 'rm-flash': flashes.tasks }">
      <h3>남은 할 일</h3>
      <p class="big">{{ remaining }}<small>개</small></p>
      <span v-if="flashes.tasks" class="rm-who">{{ flashes.tasks }}</span>
      <button class="btn btn-sm" type="button" @click="emit('goto', 'tasks')">할 일 보기</button>
    </section>

    <section class="card wide" :class="{ 'rm-flash': flashes.wishes }">
      <h3>인기 찜</h3>
      <ol v-if="topWishes.length" class="top">
        <li v-for="w in topWishes" :key="w.wishId">
          <b>{{ w.title }}</b><span class="muted"> 👍 {{ w.likeCount }}</span>
        </li>
      </ol>
      <p v-else class="muted">아직 찜한 곳이 없어요. 같이 가고 싶은 곳을 담아 보세요.</p>
      <span v-if="flashes.wishes" class="rm-who">{{ flashes.wishes }}</span>
      <button class="btn btn-sm" type="button" @click="emit('goto', 'wishes')">찜 보러 가기</button>
    </section>

    <section class="card wide" :class="confirmedId ? 'confirmed' : 'soon'">
      <h3>{{ confirmedId ? '확정된 계획안' : '계획안과 투표' }}</h3>
      <template v-if="confirmedId">
        <p class="big">{{ confirmedPlan?.title || '확정된 계획안' }}</p>
        <p v-if="confirmedPlan" class="muted">{{ confirmedPlan.votes ? `${confirmedPlan.votes}표를 받아 확정됐어요` : '이 계획안으로 확정됐어요' }}</p>
      </template>
      <button class="btn btn-sm" type="button" @click="emit('goto', 'plans')">{{ confirmedId ? '일정·지도 보기' : '계획안과 투표 보기' }}</button>
    </section>
  </div>
</template>

<style scoped>
.ov { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.card { background: var(--white); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh-sm); padding: 16px; display: grid; gap: 8px; align-content: start; }
.card.wide { grid-column: 1 / -1; }
.card h3 { font-size: 16px; }
.card .btn { justify-self: start; }
.perm-box { background: var(--mustard-s); }
.perm-list { list-style: none; padding: 0; margin: 0; display: grid; gap: 10px; }
.perm-row { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; background: var(--white); border: 1.5px solid var(--ink); border-radius: var(--r); padding: 10px 12px; }
.perm-text { font-size: 14px; }
.perm-btns { display: flex; gap: 6px; flex-wrap: wrap; }
.big { font-family: var(--disp); font-size: 28px; color: var(--ink); line-height: 1.2; }
.big small { font-size: 16px; margin-left: 2px; }
.sub { font-size: 14px; }
.chip { display: inline-block; margin: 2px 4px 2px 0; padding: 1px 10px; border-radius: 999px; background: var(--forest-s); border: 1.5px solid var(--ink); font-weight: 700; font-size: 13px; }
.top { margin: 0; padding-left: 20px; display: grid; gap: 4px; }
.soon { background: var(--cream); border-style: dashed; box-shadow: none; }
.confirmed { background: #f1faf3; box-shadow: 4px 4px 0 var(--forest); }
@media (max-width: 640px) { .ov { grid-template-columns: 1fr; } }
</style>
