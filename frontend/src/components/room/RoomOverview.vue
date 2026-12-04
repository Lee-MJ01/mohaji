<script setup>
/* 한눈에: 여행 날짜·1인 예산·남은 할 일·찜 상위 3·계획안 자리 */
import { computed, inject } from 'vue';
import { useRoomStore } from '@/stores/room';
import { bestDays, shortDay } from '@/utils/room';
import BudgetBox from './BudgetBox.vue';

const emit = defineEmits(['goto']);
const room = useRoomStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const r = computed(() => room.snapshot.room);
const memberCount = computed(() => room.snapshot.members.length);
const remaining = computed(() => room.snapshot.tasks.filter((t) => !t.done).length);
const topWishes = computed(() => [...room.snapshot.wishes]
  .sort((a, b) => b.likeCount - a.likeCount || a.wishId - b.wishId).slice(0, 3));
const suggest = computed(() => bestDays(room.snapshot.availability, memberCount.value, 3));
const tripText = computed(() => (r.value.tripStart
  ? (r.value.tripStart === r.value.tripEnd ? shortDay(r.value.tripStart) : `${shortDay(r.value.tripStart)} ~ ${shortDay(r.value.tripEnd)}`)
  : ''));
</script>

<template>
  <div class="ov">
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

    <section class="card"><h3>예산</h3><BudgetBox /></section>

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

    <section class="card wide soon">
      <h3>계획안과 투표</h3>
      <button class="btn btn-sm" type="button" @click="emit('goto', 'plans')">계획안과 투표 보기</button>
    </section>
  </div>
</template>

<style scoped>
.ov { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.card { background: var(--white); border: var(--bd); border-radius: var(--r-lg); box-shadow: var(--sh-sm); padding: 16px; display: grid; gap: 8px; align-content: start; }
.card.wide { grid-column: 1 / -1; }
.card h3 { font-size: 16px; }
.card .btn { justify-self: start; }
.big { font-family: var(--disp); font-size: 28px; color: var(--ink); line-height: 1.2; }
.big small { font-size: 16px; margin-left: 2px; }
.sub { font-size: 14px; }
.chip { display: inline-block; margin: 2px 4px 2px 0; padding: 1px 10px; border-radius: 999px; background: var(--forest-s); border: 1.5px solid var(--ink); font-weight: 700; font-size: 13px; }
.top { margin: 0; padding-left: 20px; display: grid; gap: 4px; }
.soon { background: var(--cream); border-style: dashed; box-shadow: none; }
@media (max-width: 640px) { .ov { grid-template-columns: 1fr; } }
</style>
