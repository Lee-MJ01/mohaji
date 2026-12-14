<script setup>
import { computed, nextTick, onMounted, reactive, ref, useId, watch } from 'vue';
import { regionsApi } from '@/api/regions';
import { useToastStore } from '@/stores/toast';
import { buildTripMessage, durationText, lastTripDate, todayInKorea, tripFormPrefill, tripNights, tripPlaces } from '@/utils/tripRequest';

const props = defineProps({ disabled: Boolean, chatRequest: { type: String, default: '' } });
const emit = defineEmits(['submit']);
const toast = useToastStore();
const prefix = useId();
const field = (name) => `${prefix}-${name}`;
const formEl = ref(null);
const form = reactive({
  sido: '', gugun: '', recommend: false, dateMode: 'undated', startDate: '', endDate: '', nights: 1,
  people: 2, companion: '', styles: [], transport: '', places: '', budget: '', note: '',
});
const errors = ref({});
const sidos = ref([]);
const guguns = ref([]);
const loadingSidos = ref(true);
const loadingGuguns = ref(false);
const today = todayInKorea();
const lastDate = computed(() => form.startDate ? lastTripDate(form.startDate) : undefined);
const companions = ['혼자', '친구', '연인', '가족', '아이와', '부모님과'];
const styles = ['맛집', '바다', '자연·산', '역사·문화', '카페', '액티비티', '쇼핑', '힐링·휴식', '사진 명소'];
const transports = [
  { value: '자동차', label: '자동차' }, { value: '대중교통', label: '대중교통' }, { value: '', label: '상관없어요' },
];

watch([() => props.chatRequest, loadingSidos], ([text, loading]) => {
  if (!text || loading) return;
  Object.assign(form, { recommend: false, dateMode: 'undated', startDate: '', endDate: '' }, tripFormPrefill(text, sidos.value));
  errors.value = {};
});

onMounted(async () => {
  try {
    sidos.value = (await regionsApi.sidos()) ?? [];
  } catch {
    toast.show('지역 목록을 불러오지 못했어요.', 'err');
  } finally {
    loadingSidos.value = false;
  }
});

watch(() => form.sido, async (code, _old, onCleanup) => {
  form.gugun = '';
  guguns.value = [];
  loadingGuguns.value = Boolean(code);
  if (!code) return;
  let current = true;
  onCleanup(() => { current = false; });
  try {
    const list = await regionsApi.guguns(code);
    if (current) guguns.value = list ?? [];
  } catch {
    if (current) toast.show('구군 목록을 불러오지 못했어요.', 'err');
  } finally {
    if (current) loadingGuguns.value = false;
  }
});

function changePeople(delta) {
  form.people = Math.min(20, Math.max(1, (Number(form.people) || 1) + delta));
}

function toggleStyle(style) {
  if (form.styles.includes(style)) {
    form.styles = form.styles.filter((value) => value !== style);
  } else if (form.styles.length < 3) {
    form.styles.push(style);
  } else {
    toast.show('3개까지 고를 수 있어요.', 'err');
  }
}

const errorAttrs = (name) => errors.value[name]
  ? { 'aria-invalid': true, 'aria-describedby': field(name + '-error') }
  : {};

async function submit() {
  if (props.disabled) return;
  const nextErrors = {};
  if (!form.recommend && !form.sido) nextErrors.sido = '어디로 갈지 골라 주세요.';
  if (form.dateMode === 'undated' && form.nights === '') nextErrors.nights = '여행 기간을 골라 주세요.';
  if (form.dateMode === 'dated') {
    if (!form.startDate || form.startDate < today) nextErrors.start = '여행 시작일을 오늘 이후로 골라 주세요.';
    if (!form.endDate) nextErrors.end = '여행 마지막 날을 골라 주세요.';
    else if (form.endDate < form.startDate) nextErrors.end = '마지막 날은 시작일보다 빠를 수 없어요.';
    else if (tripNights(form.startDate, form.endDate) > 9) nextErrors.end = '일정은 최대 10일까지 만들 수 있어요.';
  }
  if (form.people !== '' && (!Number.isInteger(form.people) || form.people < 1 || form.people > 20)) {
    nextErrors.people = '인원은 1명부터 20명까지 정할 수 있어요.';
  }
  if (tripPlaces(form.places).length > 5) nextErrors.places = '꼭 가고 싶은 곳은 5곳까지 적어 주세요.';
  if (form.budget !== '' && (!Number.isFinite(form.budget) || form.budget < 0 || form.budget % 10_000 !== 0)) {
    nextErrors.budget = '예산을 만 원 단위로 적어 주세요.';
  }
  errors.value = nextErrors;
  const first = Object.keys(nextErrors)[0];
  if (first) {
    await nextTick();
    const input = formEl.value?.elements.namedItem(first);
    (input?.disabled && first === 'sido' ? formEl.value.elements.namedItem('recommend') : input)?.focus();
    return;
  }
  const region = form.recommend ? undefined : {
    sidoName: sidos.value.find((s) => s.sidoCode === form.sido)?.sidoName,
    gugunName: guguns.value.find((g) => g.gugunCode === form.gugun)?.gugunName,
  };
  emit('submit', buildTripMessage(form, region));
}
</script>

<template>
  <form ref="formEl" class="trip-form" novalidate @submit.prevent="submit">
    <p class="muted">* 표시만 채우면 돼요. 나머지는 비워도 알아서 짜 드려요 🙌</p>

    <fieldset>
      <legend>어디로 가요? <span class="req" aria-hidden="true">*</span></legend>
      <div v-if="!form.recommend" class="trip-pair">
        <div class="trip-field">
          <label :for="field('sido')">시도</label>
          <select :id="field('sido')" v-model="form.sido" class="input" name="sido" required
                  :disabled="loadingSidos" v-bind="errorAttrs('sido')">
            <option value="">{{ loadingSidos ? '지역 불러오는 중…' : '시도를 골라 주세요' }}</option>
            <option v-for="s in sidos" :key="s.sidoCode" :value="s.sidoCode">{{ s.sidoName }}</option>
          </select>
          <p v-if="errors.sido" :id="field('sido-error')" class="trip-error" role="alert">{{ errors.sido }}</p>
        </div>
        <div class="trip-field">
          <label :for="field('gugun')">구군</label>
          <select :id="field('gugun')" v-model="form.gugun" class="input" name="gugun" :disabled="!form.sido || loadingGuguns">
            <option value="">구군 전체</option>
            <option v-for="g in guguns" :key="g.gugunCode" :value="g.gugunCode">{{ g.gugunName }}</option>
          </select>
        </div>
      </div>
      <label class="trip-choice" :for="field('recommend')">
        <input :id="field('recommend')" v-model="form.recommend" type="checkbox" name="recommend">
        아직 몰라요, 추천해 주세요
      </label>
    </fieldset>

    <fieldset>
      <legend>언제 가요? <span class="req" aria-hidden="true">*</span></legend>
      <div class="trip-options">
        <label v-for="option in [{ value: 'dated', label: '날짜 정했어요' }, { value: 'undated', label: '아직 미정이에요' }]"
               :key="option.value" class="trip-choice" :for="field(option.value)">
          <input :id="field(option.value)" v-model="form.dateMode" type="radio" name="date-mode" :value="option.value" required>
          {{ option.label }}
        </label>
      </div>
      <div v-if="form.dateMode === 'dated'" class="trip-pair">
        <div class="trip-field">
          <label :for="field('start')">시작일 <span class="req" aria-hidden="true">*</span></label>
          <input :id="field('start')" v-model="form.startDate" class="input" type="date" name="start" :min="today" required v-bind="errorAttrs('start')">
          <p v-if="errors.start" :id="field('start-error')" class="trip-error" role="alert">{{ errors.start }}</p>
        </div>
        <div class="trip-field">
          <label :for="field('end')">마지막 날 <span class="req" aria-hidden="true">*</span></label>
          <input :id="field('end')" v-model="form.endDate" class="input" type="date" name="end" :min="form.startDate || today"
                 :max="lastDate" required v-bind="errorAttrs('end')">
          <p v-if="errors.end" :id="field('end-error')" class="trip-error" role="alert">{{ errors.end }}</p>
        </div>
      </div>
      <div v-else class="trip-field">
        <label :for="field('nights')">여행 기간</label>
        <select :id="field('nights')" v-model="form.nights" class="input" name="nights" required v-bind="errorAttrs('nights')">
          <option value="" disabled>기간을 골라 주세요</option>
          <option v-for="n in 10" :key="n - 1" :value="n - 1">{{ durationText(n - 1) }}</option>
        </select>
        <p v-if="errors.nights" :id="field('nights-error')" class="trip-error" role="alert">{{ errors.nights }}</p>
      </div>
    </fieldset>

    <div class="trip-field">
      <label :for="field('people')">몇 명이에요?</label>
      <div class="trip-options">
        <button type="button" class="btn trip-step" aria-label="인원 줄이기" :disabled="form.people <= 1" @click="changePeople(-1)">−</button>
        <input :id="field('people')" v-model.number="form.people" class="input trip-people" type="number" name="people" min="1" max="20"
               v-bind="errorAttrs('people')">
        <button type="button" class="btn trip-step" aria-label="인원 늘리기" :disabled="form.people >= 20" @click="changePeople(1)">+</button>
      </div>
      <p v-if="errors.people" :id="field('people-error')" class="trip-error" role="alert">{{ errors.people }}</p>
    </div>

    <fieldset>
      <legend>누구와 가요?</legend>
      <div class="trip-options">
        <button v-for="value in companions" :key="value" type="button" class="btn trip-chip" :aria-pressed="form.companion === value"
                @click="form.companion = form.companion === value ? '' : value">{{ value }}</button>
      </div>
    </fieldset>

    <fieldset>
      <legend>어떤 여행이 좋아요?</legend>
      <div class="trip-options">
        <button v-for="value in styles" :key="value" type="button" class="btn trip-chip" :aria-pressed="form.styles.includes(value)"
                @click="toggleStyle(value)">{{ value }}</button>
      </div>
    </fieldset>

    <fieldset>
      <legend>이동은요?</legend>
      <div class="trip-options">
        <button v-for="{ value, label } in transports" :key="label" type="button" class="btn trip-chip" :aria-pressed="form.transport === value"
                @click="form.transport = value">{{ label }}</button>
      </div>
    </fieldset>

    <div class="trip-pair">
      <div class="trip-field">
        <label :for="field('places')">꼭 가고 싶은 곳</label>
        <input :id="field('places')" v-model="form.places" class="input" name="places" placeholder="쉼표로 나눠 최대 5곳"
               v-bind="errorAttrs('places')">
        <p v-if="errors.places" :id="field('places-error')" class="trip-error" role="alert">{{ errors.places }}</p>
      </div>
      <div class="trip-field">
        <label :for="field('budget')">예산(1인)</label>
        <input :id="field('budget')" v-model.number="form.budget" class="input" type="number" name="budget" min="0"
               step="10000" placeholder="원 단위로 적어 주세요" v-bind="errorAttrs('budget')">
        <p v-if="errors.budget" :id="field('budget-error')" class="trip-error" role="alert">{{ errors.budget }}</p>
      </div>
    </div>

    <div class="trip-field">
      <label :for="field('note')">더 하고 싶은 말</label>
      <textarea :id="field('note')" v-model="form.note" class="textarea" name="note" rows="2" maxlength="150"></textarea>
    </div>
    <button type="submit" class="btn btn-coral trip-submit" :disabled="disabled">✨ 이 조건으로 일정 짜 줘</button>
  </form>
</template>

<style scoped>
.trip-form { display: grid; gap: 16px; min-width: 0; }
fieldset { min-width: 0; margin: 0; padding: 0; border: 0; }
legend { margin-bottom: 6px; padding: 0; }
legend, .trip-field > label { font-weight: 700; }
.trip-field { display: grid; gap: 4px; min-width: 0; }
.trip-pair { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.trip-options { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
.trip-options + .trip-pair, .trip-options + .trip-field { margin-top: 8px; }
.trip-choice { display: inline-flex; gap: 6px; align-items: center; }
.trip-pair + .trip-choice { margin-top: 8px; }
.input, .textarea { width: 100%; min-width: 0; }
.textarea { min-height: 64px; resize: vertical; }
#ai .trip-people { width: 5rem; }
#ai .trip-chip, #ai .trip-step { padding: 6px 10px; font-size: .875rem; }
.trip-chip[aria-pressed="true"] { background: var(--mustard-s); }
.trip-submit { justify-self: start; max-width: 100%; white-space: normal; }
.req, .trip-error { color: var(--danger); }
.trip-error { margin: 0; font-size: .875rem; }
@media (max-width: 480px) {
  .trip-pair { grid-template-columns: minmax(0, 1fr); }
}
</style>
