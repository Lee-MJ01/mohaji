<script setup>
/*
 * 방 진행 단계 막대: 날짜 정하기 → 장소 모으기 → 계획안 고르기 → 확정.
 * 방이 '확정'으로 바뀌는 길은 계획안 확정 하나뿐이라는 걸 "다음 할 일" 문구로 알려 준다.
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import http from '@/api/http';
import MascotDog from '@/components/common/MascotDog.vue';
import { useCheer, useMascotMotion } from '@/composables/useMascotMotion';
import { useRoomStore } from '@/stores/room';

const props = defineProps({ roomId: String, revision: { type: Number, default: 0 } });
const emit = defineEmits(['goto']);
const room = useRoomStore();

const proposalCount = ref(0);
let seq = 0;
async function loadProposals() {
  const mine = ++seq;
  try {
    const { data } = await http.get(`/rooms/${props.roomId}/proposals`);
    if (mine === seq) proposalCount.value = data?.proposals?.length || 0;
  } catch {
    // 단계 막대는 보조 안내라서 불러오기에 실패해도 조용히 둔다
  }
}
watch(() => props.revision, loadProposals, { immediate: true });

const r = computed(() => room.snapshot.room);
const confirmed = computed(() => r.value.status === 'CONFIRMED');
const canManage = computed(() => room.isManager);

const steps = computed(() => [
  { key: 'dates', label: '날짜 정하기', done: !!r.value.tripStart, tab: 'dates' },
  { key: 'wishes', label: '장소 모으기', done: (room.snapshot.wishes?.length || 0) > 0, tab: 'wishes' },
  { key: 'plans', label: '계획안 고르기', done: proposalCount.value > 0, tab: 'plans' },
  { key: 'confirm', label: '확정', done: confirmed.value, tab: 'plans' },
]);

// 지금 단계: 확정됐으면 마지막, 아니면 아직 안 끝난 첫 단계 (모두 끝났어도 확정만 남음)
const currentIndex = computed(() => {
  if (confirmed.value) return 3;
  const i = steps.value.findIndex((s) => !s.done);
  return i === -1 ? 3 : i;
});

// 뭉치: 단계가 바뀌면 그 자리로 걸어가고, 새로 확정되면 도착해서 한 번 뛰고 앉는다.
// 이미 확정된 방을 열 때는 바로 앉고, 쉬는 중에는 걷기·점프 없이 그 자리에 있다.
const WALK_MS = 800;
const { still } = useMascotMotion();
const { cheering, cheer, stop: stopCheer } = useCheer();
const moving = ref(false);
const facing = ref(1);
let moveTimer = null;
let jumpOnArrival = false;
function settle() {
  clearTimeout(moveTimer);
  moving.value = false;
  jumpOnArrival = false;
}
function arrive() {
  moving.value = false;
  if (jumpOnArrival) cheer();
  jumpOnArrival = false;
}
watch([currentIndex, confirmed], ([index, done], [beforeIndex, wasDone]) => {
  if (!done) { jumpOnArrival = false; stopCheer(); }
  if (still.value) return;
  if (index !== beforeIndex) {
    facing.value = index < beforeIndex ? -1 : 1;
    moving.value = true;
    clearTimeout(moveTimer);
    moveTimer = setTimeout(arrive, WALK_MS);
  }
  if (done && !wasDone) {
    if (moving.value) jumpOnArrival = true;
    else cheer();
  }
});
watch(still, (on) => {
  if (!on) return;
  settle();
  stopCheer();
});
onBeforeUnmount(settle);
const dogPose = computed(() => {
  if (moving.value || !confirmed.value) return 'walk';
  return cheering.value ? 'jump' : 'sit';
});

const guide = computed(() => {
  switch (currentIndex.value) {
    case 0:
      return canManage.value
        ? { text: '여행 날짜를 정해요. 모두가 가능한 날을 고르면 겹치는 날을 보고 정할 수 있어요.', button: '날짜 정하러 가기', tab: 'dates' }
        : { text: '가능한 날을 골라 주세요. 방장이나 공동 방장이 겹치는 날로 여행 날짜를 정해요.', button: '가능한 날 고르기', tab: 'dates' };
    case 1:
      return { text: '가고 싶은 장소를 찜해서 모아 보세요. 마음에 드는 곳엔 👍를 눌러요.', button: '장소 찜하러 가기', tab: 'wishes' };
    case 2:
      return { text: '찜한 곳으로 계획안을 만들고, 마음에 드는 안에 투표해요.', button: '계획안 만들러 가기', tab: 'plans' };
    default:
      if (confirmed.value) {
        return { text: '확정됐어요! 계획안 탭에서 내 계획으로 가져갈 수 있어요.', button: '확정된 계획안 보기', tab: 'plans' };
      }
      return canManage.value
        ? { text: '투표 결과를 보고 한 안을 확정해요. 확정하면 방이 \'확정\'으로 바뀌어요.', button: '계획안 확정하러 가기', tab: 'plans' }
        : { text: '방장이나 공동 방장이 계획안 탭에서 한 안을 확정하면 방이 \'확정\'으로 바뀌어요.', button: '계획안 보기', tab: 'plans' };
  }
});
</script>

<template>
  <nav class="stage" aria-label="방 진행 단계">
    <div class="dog-lane" aria-hidden="true">
      <div class="dog-slot" :class="{ still }" :style="{ transform: `translateX(calc(${currentIndex} * (100% + 8px)))` }">
        <span class="dog-face" :style="{ transform: dogPose === 'walk' && facing < 0 ? 'scaleX(-1)' : 'none' }">
          <MascotDog :pose="dogPose" :size="44" />
        </span>
      </div>
    </div>
    <ol class="steps">
      <li
        v-for="(s, i) in steps" :key="s.key" class="step"
        :class="{ done: s.done, now: i === currentIndex }" :aria-current="i === currentIndex ? 'step' : null"
      >
        <span class="dot" aria-hidden="true">{{ s.done ? '✓' : i + 1 }}</span>
        <span class="lb">{{ s.label }}</span>
      </li>
    </ol>
    <div class="next">
      <p class="txt"><b>다음 할 일</b> {{ guide.text }}</p>
      <button class="btn btn-sm btn-yellow" type="button" @click="emit('goto', guide.tab)">{{ guide.button }}</button>
    </div>
    <p v-if="!confirmed" class="note">방 상태는 계획안을 확정할 때만 '계획 중'에서 '확정'으로 바뀌어요. 날짜를 정해도 바뀌지 않아요.</p>
    <p v-else-if="canManage" class="note">확정을 풀면 다시 '계획 중'이 되고 투표와 편집을 이어갈 수 있어요.</p>
  </nav>
</template>

<style scoped>
.stage { background: var(--lining); border: var(--bd); border-radius: var(--r-xl); box-shadow: var(--ledge); padding: 14px 18px; display: grid; gap: 10px; margin: 4px 0 10px; }
.dog-lane { height: 44px; margin-bottom: -8px; pointer-events: none; }
.dog-slot { width: calc((100% - 24px) / 4); display: flex; justify-content: center; transition: transform .8s linear; }
.dog-slot.still { transition: none; }
.dog-face { line-height: 0; }
@media (prefers-reduced-motion: reduce) {
  .dog-slot { transition: none; }
}
.steps { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 8px; }
.step { display: flex; align-items: center; gap: 8px; padding: 6px 10px; border-radius: 999px; border: 1.5px solid var(--line); color: var(--muted); font-weight: 700; font-size: 14px; }
.dot { display: grid; place-items: center; width: 24px; height: 24px; border-radius: 50%; background: var(--white); border: 1.5px solid var(--line); font-size: 12px; flex: none; }
.step.done { color: var(--forest); background: var(--forest-s); border-color: var(--forest); }
.step.done .dot { background: var(--forest); color: #fff; border-color: var(--forest); }
.step.now:not(.done) { color: var(--case-d); background: var(--case-s); border-color: var(--case); }
.step.now:not(.done) .dot { background: var(--case); color: var(--white); border-color: var(--case); }
.next { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.txt { margin: 0; font-size: 14px; }
.txt b { margin-right: 6px; }
.note { margin: 0; font-size: 12.5px; color: var(--muted); }
</style>
