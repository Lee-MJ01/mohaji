<script setup>
import { computed, ref, useId } from 'vue';
import { MODES, ORIGIN, RETURN, modeOf } from '@/utils/plan';
import { won } from '@/utils/format';
import { costBreakdownText, costText } from '@/utils/planCost';

const props = defineProps({
  plan: { type: Object, required: true },
  room: Boolean,
  loggedIn: Boolean,
  titleInvalid: Boolean,
  dateInvalid: Boolean,
  /** 경비 (1인 기준, utils/planCost.planCost) */
  cost: { type: Object, required: true },
  /** 요금이 경비에 빠진 지역 간 이동 수 */
  unpricedLinks: { type: Number, default: 0 },
});
const emit = defineEmits(['set-plan', 'dates', 'public-change', 'open-endpoint', 'return-mode', 'add-day', 'remove-day']);

const SETTINGS_KEY = 'enjoytrip.planSettingsOpen';
const settingsId = useId();
const publicHintId = useId();
const settingsOpen = ref(false);
try { settingsOpen.value = localStorage.getItem(SETTINGS_KEY) === 'true'; } catch { /* 읽지 못해도 동작 */ }
function toggleSettings() {
  settingsOpen.value = !settingsOpen.value;
  try { localStorage.setItem(SETTINGS_KEY, String(settingsOpen.value)); } catch { /* 저장하지 못해도 동작 */ }
}
const mode = computed(() => modeOf(props.plan.defaultMode));
const ratio = computed(() => props.plan.budget > 0 ? Math.min(100, 100 * props.cost.total / props.plan.budget) : 0);
const over = computed(() => props.plan.budget > 0 && props.cost.total > props.plan.budget);
const set = (values, opts) => emit('set-plan', values, opts);
function changeDayStart(input) {
  if (input.value) set({ dayStart: input.value }, { redraw: false });
  else input.value = props.plan.dayStart;
}
</script>

<template>
  <div class="planner-head">
    <div class="plan-title-row">
      <input name="plan-title" :value="plan.title" class="title-input" :class="{ invalid: titleInvalid }" aria-label="여행 제목" maxlength="100"
             placeholder="여행 제목" @input="set({ title: $event.target.value }, { redraw: false })">
      <slot name="title-end" />
      <label v-if="!room" class="switch">
        <input name="plan-public" :checked="plan.isPublic" type="checkbox" :aria-describedby="publicHintId" @change="emit('public-change', $event.target.checked)"> 공개
      </label>
    </div>
    <small v-if="!room" :id="publicHintId" class="muted plan-public-note">공개하면 누구나 일정·장소·메모·경비를 볼 수 있어요. 출발지·귀가지는 숨겨져요.</small>
    <div v-if="room" class="dates">
      <button class="btn btn-sm" type="button" @click="emit('add-day')">하루 추가</button>
      <button class="btn btn-sm" type="button" @click="emit('remove-day')">선택한 날 삭제</button>
    </div>
    <div v-else class="dates">
      <input name="plan-start-date" type="date" :value="plan.startDate" :class="{ invalid: dateInvalid }" aria-label="출발일" @change="emit('dates', 'start', $event.target.value)"> ~
      <input name="plan-end-date" type="date" :value="plan.endDate" :class="{ invalid: dateInvalid }" aria-label="도착일" @change="emit('dates', 'end', $event.target.value)">
      <small v-if="plan.days.length" class="muted plan-duration">{{ plan.days.length - 1 }}박 {{ plan.days.length }}일</small>
      <button class="btn btn-sm" type="button" @click="emit('add-day')">+ 하루 추가</button>
      <button v-if="plan.days.length > 1" class="btn btn-sm btn-ghost" type="button" @click="emit('remove-day')">선택한 날 삭제</button>
    </div>
    <button class="plan-settings-toggle" type="button" :aria-expanded="settingsOpen" :aria-controls="settingsId" @click="toggleSettings">
      <b>⚙️ 여행 설정</b>
      <span class="plan-setting-chip">{{ mode.em }} {{ mode.name }}</span>
      <span class="plan-setting-chip">{{ plan.dayStart }} 시작</span>
      <span v-if="!room" class="plan-setting-chip plan-origin-chip" :title="plan.origin?.name">🏠 {{ plan.origin?.name || '출발지 미정' }}</span>
      <span class="plan-setting-chip" :class="{ over }">💰 {{ plan.budget > 0 ? '1인 ' + won(plan.budget) : '예산 미정' }}</span>
      <span class="plan-settings-arrow" aria-hidden="true">{{ settingsOpen ? '▴' : '▾' }}</span>
    </button>
    <div v-show="settingsOpen" :id="settingsId" class="plan-settings">
      <div class="plan-budget-row">
        경비 <b>{{ costText(cost) }}</b>
        <label> / 1인 예산
          <input name="plan-budget" type="number" min="0" step="10000" placeholder="0"
                 :value="plan.budget || ''" @input="set({ budget: Number($event.target.value) || 0 }, { redraw: false })">
        </label>
      </div>
      <div class="budget-bar" :class="{ over }"><i :style="{ width: ratio + '%' }"></i></div>
      <div v-if="!room" class="endpoint-row" :title="loggedIn ? '' : '로그인하면 정할 수 있어요'">
        <button class="ep-btn" :class="{ set: !!plan.origin }" type="button" :disabled="!loggedIn"
                :title="plan.origin ? `${plan.origin.addr || ''} · 눌러서 바꾸기` : '집·숙소 등 여행을 시작하는 곳'" @click="emit('open-endpoint', ORIGIN)">
          🏠 출발 <b>{{ plan.origin ? plan.origin.name : '정하기' }}</b>
        </button>
        <span class="ep-sep">귀가</span>
        <select name="return-mode" class="mode-select" :value="plan.returnMode" :disabled="!loggedIn" aria-label="귀가 방식"
                @change="emit('return-mode', $event.target.value, $event.target)">
          <option value="SAME">출발지로</option>
          <option value="PLACE">다른 곳</option>
          <option value="NONE">편도 (없음)</option>
        </select>
        <button v-if="plan.returnMode === 'PLACE'" class="ep-btn set" type="button" :disabled="!loggedIn"
                :title="`${plan.returnTo?.addr || ''} · 눌러서 바꾸기`" @click="emit('open-endpoint', RETURN)">
          🏁 <b>{{ plan.returnTo?.name || '고르기' }}</b>
        </button>
        <small v-else-if="plan.returnMode === 'SAME' && !plan.origin" class="muted">출발지를 정하면 돌아오는 길도 계산해요</small>
      </div>
      <small class="muted plan-cost-note">1인 기준<template v-if="costBreakdownText(cost)"> · {{ costBreakdownText(cost) }}</template><template v-if="cost.parking || cost.local"> (통행료·주차비는 차 1대 기준)</template></small>
      <small v-if="unpricedLinks" class="cost-warn">요금을 모르는 지역 간 이동 {{ unpricedLinks }}곳은 경비에 빠져 있어요. 연결 카드에서 교통편을 골라 주세요.</small>
      <div class="mode-row">
        기본 이동
        <select name="default-mode" :value="plan.defaultMode" class="mode-select" aria-label="기본 이동 수단" @change="set({ defaultMode: $event.target.value })">
          <option v-for="m in MODES" :key="m.id" :value="m.id">{{ m.em }} {{ m.name }}</option>
        </select>
        <label class="switch"><input name="auto-walk" :checked="plan.autoWalk" type="checkbox" @change="set({ autoWalk: $event.target.checked })"> 가까우면 도보</label>
        <label class="plan-day-start">하루 시작
          <input name="default-day-start" :value="plan.dayStart" type="time" class="mode-select" @change="changeDayStart($event.target)">
        </label>
      </div>
    </div>
  </div>
</template>

<style scoped>
.plan-public-note { display: block; font-size: 12px; line-height: 1.45; margin-top: -2px; }
</style>
