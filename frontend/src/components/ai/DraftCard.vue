<script setup>
import { computed, nextTick, ref, useId, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import http from '@/api/http';
import { aiApi } from '@/api/ai';
import { useAuthStore } from '@/stores/auth';
import { useToastStore } from '@/stores/toast';
import { durationText, todayInKorea } from '@/utils/tripRequest';
import { fmtMinutes } from '@/utils/route';
import DraftMapPreview from './DraftMapPreview.vue';

// 일정 초안 카드 : 모든 문구는 텍스트 바인딩, 링크는 새 탭. 지도 미리보기·장소 1클릭 교체(F3) 지원
const props = defineProps({ draft: { type: Object, required: true } });
const emit = defineEmits(['update:draft']);

const currentDraft = ref(props.draft);
watch(() => props.draft, (next) => { currentDraft.value = next; });

const draftId = computed(() => currentDraft.value?.draftId ?? currentDraft.value?.id ?? '');
const avoids = computed(() => (currentDraft.value.issues || []).filter((i) => i.kind === 'AVOID'));
const recommends = computed(() => (currentDraft.value.issues || []).filter((i) => i.kind === 'RECOMMEND'));
const period = computed(() => {
  const { startDate, endDate } = currentDraft.value;
  if (!startDate) return '';
  return endDate && endDate !== startDate ? `${startDate} ~ ${endDate}` : startDate;
});
const hasMapPoints = computed(() => (currentDraft.value.days || []).some(
  (d) => (d.items || []).some((it) => Number.isFinite(Number(it.lat)) && Number.isFinite(Number(it.lng))),
));
const safeLink = (u) => (typeof u === 'string' && /^https?:\/\//i.test(u) ? u : '');
const auth = useAuthStore();
const toast = useToastStore();
const router = useRouter();
const route = useRoute();
const saving = ref(false);
const savedPlanId = ref(null);
const pickingDate = ref(false);
const chosenDate = ref('');
const dateInput = ref(null);
const dateId = `${useId()}-draft-start-date`;
const today = todayInKorea();
const validDate = computed(() => chosenDate.value && chosenDate.value >= today);

// 장소 1클릭 교체 상태 (LLM 호출 없이 근처 같은 종류 후보 2~3곳 조회)
const focusKey = ref('');
const swapTarget = ref(null); // { dayNo, seq }
const swapLoading = ref(false);
const swapBusy = ref(false);
const swapError = ref('');
const alternatives = ref([]);

const isSwapOpen = (dayNo, seq) => swapTarget.value?.dayNo === dayNo && swapTarget.value?.seq === seq;
const hasCoords = (item) => Number.isFinite(Number(item?.lat)) && Number.isFinite(Number(item?.lng));

function focusOnMap(dayNo, seq) {
  focusKey.value = '';
  nextTick(() => { focusKey.value = `${dayNo}:${seq}`; });
}

async function openSwap(dayNo, seq) {
  if (!draftId.value || swapBusy.value) return;
  if (isSwapOpen(dayNo, seq)) {
    closeSwap();
    return;
  }
  swapTarget.value = { dayNo, seq };
  swapLoading.value = true;
  swapError.value = '';
  alternatives.value = [];
  try {
    const res = await aiApi.getDraftAlternatives(draftId.value, { dayNo, seq });
    if (!isSwapOpen(dayNo, seq)) return;
    alternatives.value = Array.isArray(res?.items) ? res.items : [];
  } catch (e) {
    if (!isSwapOpen(dayNo, seq)) return;
    swapError.value = e?.message || '비슷한 장소를 불러오지 못했어요.';
  } finally {
    if (isSwapOpen(dayNo, seq)) swapLoading.value = false;
  }
}

function closeSwap() {
  swapTarget.value = null;
  swapLoading.value = false;
  swapError.value = '';
  alternatives.value = [];
}

async function applySwap(dayNo, seq, cand) {
  if (!draftId.value || swapBusy.value) return;
  swapBusy.value = true;
  try {
    const updated = await aiApi.swapDraftItem(draftId.value, { dayNo, seq, attractionNo: cand.attractionNo });
    currentDraft.value = updated;
    savedPlanId.value = null;
    emit('update:draft', updated);
    closeSwap();
    toast.show(`'${cand.name}'(으)로 바꿨어요`, 'ok');
  } catch (e) {
    toast.show(e?.message || '장소를 바꾸지 못했어요.', 'err');
  } finally {
    swapBusy.value = false;
  }
}

async function requestDate() {
  pickingDate.value = true;
  await nextTick();
  dateInput.value?.focus();
}

function cancelDate() {
  pickingDate.value = false;
  chosenDate.value = '';
}

async function save() {
  if (saving.value || savedPlanId.value != null) return;
  if (currentDraft.value.undated && !pickingDate.value) return requestDate();
  if (currentDraft.value.undated && !validDate.value) return;
  saving.value = true;
  try {
    const id = draftId.value;
    const res = currentDraft.value.undated ? await aiApi.saveDraftAsPlan(id, chosenDate.value) : await aiApi.saveDraftAsPlan(id);
    savedPlanId.value = res.planId;
    pickingDate.value = false;
    toast.show('여행 계획으로 저장했어요', 'ok');
  } catch (e) {
    toast.show(e?.message || '저장하지 못했어요. 잠시 후 다시 시도해 주세요.', 'err');
  } finally {
    saving.value = false;
  }
}
async function propose() {
  if (saving.value) return;
  saving.value = true;
  try {
    const roomId = route.query.roomId;
    await http.post('/rooms/' + encodeURIComponent(roomId) + '/proposals', { draftId: draftId.value });
    toast.show('여행방에 계획안을 만들었어요', 'ok');
    await router.push({name:'room',params:{id:roomId},query:{tab:'plans'}});
  } catch(e) { toast.show(e.message,'err'); }
  finally { saving.value = false; }
}
function goLogin() {
  router.push({ name: 'login', query: { redirect: route.fullPath } });
}
const md = (d) => (d ? String(d).slice(5).replace('-', '/') : '');

// 여러 도시 일정 표시 (시도가 2곳 이상일 때만 일차 도시 이름과 이동 줄을 보여 준다)
const isMultiCity = computed(() => {
  const regions = currentDraft.value?.dayRegions;
  if (!Array.isArray(regions) || regions.length < 2) return false;
  return new Set(regions.map((r) => r?.sidoCode).filter((c) => c != null)).size >= 2;
});
const dayCityName = (dayNo) => (isMultiCity.value ? (currentDraft.value?.dayRegions?.[dayNo - 1]?.name || '') : '');
const MOVE_ICON = { TRAIN: '🚄', EXPRESS: '🚌', INTERCITY: '🚌', AIR: '✈️', CAR: '🚗', TRANSIT: '🚄' };
const movesByDay = computed(() => {
  const map = new Map();
  const list = currentDraft.value?.moves;
  if (!Array.isArray(list)) return map;
  for (const m of list) {
    if (m && m.dayNo != null && !map.has(m.dayNo)) map.set(m.dayNo, m);
  }
  return map;
});
const moveOf = (dayNo) => movesByDay.value.get(dayNo) || null;
const moveIcon = (m) => MOVE_ICON[m?.mode] || '🚄';
const moveTime = (m) => {
  if (!m || m.estimated) return '';
  if (m.depTime && m.arrTime) return `${m.depTime} → ${m.arrTime}`;
  return m.depTime || m.arrTime || '';
};
const moveMeta = (m) => {
  if (!m) return '';
  const parts = [];
  if (!m.estimated) {
    const ride = [m.carrier, m.vehicleNo].filter(Boolean).join(' ');
    if (ride) parts.push(ride);
    else if (m.mode === 'CAR') parts.push('자동차');
    const stations = m.depName && m.arrName ? `${m.depName} → ${m.arrName}` : (m.depName || m.arrName || '');
    if (stations) parts.push(stations);
  }
  const mins = Number(m.minutes);
  if (Number.isFinite(mins) && mins > 0) parts.push(`${m.estimated ? '약 ' : ''}${fmtMinutes(mins)}`);
  if (!m.estimated && m.fare != null && Number(m.fare) > 0) parts.push(`${Number(m.fare).toLocaleString()}원`);
  return parts.join(' · ');
};
</script>

<template>
  <section class="ai-draft" aria-label="일정 초안">
    <header class="ai-draft-head">
      <h2 class="ai-h">{{ currentDraft.title || '일정 초안' }}</h2>
      <span v-if="currentDraft.undated" class="tag">📅 날짜 미정 · {{ durationText(Math.max(0, (currentDraft.days?.length || 0) - 1)) }}</span>
      <span v-if="currentDraft.mode === 'SIMPLE'" class="tag">간단하게 만들었어요</span>
    </header>
    <p v-if="period || currentDraft.people" class="muted">{{ period }}<template v-if="currentDraft.people"><template v-if="period"> · </template>{{ currentDraft.people }}명</template></p>

    <ul v-if="currentDraft.assumptions && currentDraft.assumptions.length" class="ai-assume">
      <li v-for="(a, i) in currentDraft.assumptions" :key="i">가정: {{ a }}</li>
    </ul>

    <ul v-if="avoids.length || recommends.length" class="ai-issues">
      <li v-for="(it, i) in avoids" :key="'a' + i" class="ai-issue avoid">
        <b>⚠ 피하기: {{ it.target }}</b> <span>{{ it.reason }}</span>
        <a v-if="it.source && safeLink(it.source.link)" class="ai-issue-source" :href="safeLink(it.source.link)"
           :title="it.source.title || '뉴스 기사'" target="_blank" rel="noopener noreferrer">출처: 뉴스</a>
      </li>
      <li v-for="(it, i) in recommends" :key="'r' + i" class="ai-issue recommend">
        <b>★ 추천: {{ it.target }}</b> <span>{{ it.reason }}</span>
        <a v-if="it.source && safeLink(it.source.link)" class="ai-issue-source" :href="safeLink(it.source.link)"
           :title="it.source.title || '뉴스 기사'" target="_blank" rel="noopener noreferrer">출처: 뉴스</a>
      </li>
    </ul>

    <DraftMapPreview v-if="hasMapPoints" :days="currentDraft.days || []"
                     :day-regions="isMultiCity ? (currentDraft.dayRegions || []) : []" :focus-key="focusKey" />

    <p class="muted ai-time-note">🕐 시각은 이동 거리로 어림한 예상 시각이에요. 계획으로 저장하면 길찾기 결과로 다시 계산해요.</p>

    <div v-for="day in currentDraft.days || []" :key="day.dayNo" class="ai-day">
      <h3 class="ai-day-h">
        {{ day.dayNo }}일차 <span v-if="dayCityName(day.dayNo)" class="ai-day-city">{{ dayCityName(day.dayNo) }}</span><span v-if="!currentDraft.undated" class="muted">{{ md(day.date) }}</span>
        <span v-if="!currentDraft.undated && day.weather?.summary" class="ai-weather">{{ day.weather.icon }} {{ day.weather.summary }}</span>
      </h3>
      <div v-if="moveOf(day.dayNo)" class="ai-move" role="note" aria-label="도시 이동편">
        <div class="ai-move-main">
          <b>{{ moveIcon(moveOf(day.dayNo)) }} {{ moveOf(day.dayNo).from }} → {{ moveOf(day.dayNo).to }}</b>
          <span v-if="moveTime(moveOf(day.dayNo))" class="ai-move-time">{{ moveTime(moveOf(day.dayNo)) }}</span>
          <span v-if="moveOf(day.dayNo).estimated" class="ai-move-badge est">어림값</span>
          <span v-else-if="moveOf(day.dayNo).reference" class="ai-move-badge ref">참고 시간표</span>
        </div>
        <p v-if="moveMeta(moveOf(day.dayNo))" class="ai-move-meta muted">{{ moveMeta(moveOf(day.dayNo)) }}</p>
      </div>
      <ol class="ai-items">
        <li v-for="item in day.items || []" :key="`${day.dayNo}-${item.seq}-${item.attractionNo}`" class="ai-item">
          <span class="ai-time">{{ item.time }}</span>
          <div class="ai-item-body">
            <div class="ai-item-top">
              <div class="ai-item-name">
                <a :href="`/attractions/${item.attractionNo}`" target="_blank" rel="noopener noreferrer"><b>{{ item.name }}</b></a>
                <span v-if="item.stayMin" class="muted"> · {{ item.stayMin }}분</span>
              </div>
              <div class="ai-item-acts">
                <button v-if="hasCoords(item)" type="button" class="ai-mini-btn"
                        :title="`${item.name} 지도에서 보기`" :aria-label="`${item.name} 지도에서 보기`"
                        @click="focusOnMap(day.dayNo, item.seq)">📍</button>
                <button v-if="draftId" type="button" class="ai-mini-btn ai-swap-btn"
                        :class="{ on: isSwapOpen(day.dayNo, item.seq) }"
                        :aria-expanded="isSwapOpen(day.dayNo, item.seq)"
                        :disabled="swapBusy"
                        @click="openSwap(day.dayNo, item.seq)">
                  {{ isSwapOpen(day.dayNo, item.seq) ? '닫기' : '🔄 바꾸기' }}
                </button>
              </div>
            </div>
            <p v-if="item.reason" class="ai-reason">{{ item.reason }}</p>
            <p v-if="item.indoorAlt" class="ai-alt muted">
              비 오면 대신 <a :href="`/attractions/${item.indoorAlt.attractionNo}`" target="_blank" rel="noopener noreferrer">{{ item.indoorAlt.name }}</a>
            </p>
            <div v-if="isSwapOpen(day.dayNo, item.seq)" class="ai-swap-box" role="region" :aria-label="`${item.name} 교체 후보`">
              <div class="ai-swap-head">
                <span>근처 비슷한 곳으로 바로 바꾸기</span>
                <button type="button" class="ai-swap-close" aria-label="후보 닫기" @click="closeSwap">✕</button>
              </div>
              <p v-if="swapLoading" class="muted ai-swap-msg">근처 비슷한 곳을 찾고 있어요…</p>
              <p v-else-if="swapError" class="ai-swap-err">{{ swapError }}</p>
              <p v-else-if="!alternatives.length" class="muted ai-swap-msg">근처에 바꿀 만한 비슷한 장소가 없어요.</p>
              <ul v-else class="ai-swap-list">
                <li v-for="cand in alternatives" :key="cand.attractionNo" class="ai-swap-cand">
                  <img v-if="cand.image" :src="cand.image" alt="" class="ai-swap-thumb" loading="lazy" width="44" height="44"
                       @error="$event.target.style.display = 'none'">
                  <div class="ai-swap-info">
                    <b>{{ cand.name }}</b>
                    <small class="muted">
                      {{ cand.contentType }} · 약 {{ cand.distanceKm }}km<template v-if="cand.addr"> · {{ cand.addr }}</template>
                    </small>
                  </div>
                  <button type="button" class="btn btn-sm btn-yellow" :disabled="swapBusy"
                          @click="applySwap(day.dayNo, item.seq, cand)">
                    {{ swapBusy ? '바꾸는 중…' : '이곳으로' }}
                  </button>
                </li>
              </ul>
            </div>
          </div>
        </li>
      </ol>
    </div>

    <ul v-if="currentDraft.warnings && currentDraft.warnings.length" class="ai-warn">
      <li v-for="(w, i) in currentDraft.warnings" :key="i">{{ w }}</li>
    </ul>

    <div class="ai-draft-foot">
      <button v-if="auth.isLoggedIn && route?.query?.roomId"
              type="button" class="btn" :disabled="saving" @click="propose">여행방에 제안</button>
      <template v-if="savedPlanId != null">
        <span class="muted">저장했어요 · </span>
        <router-link class="btn" :to="{ name: 'plan-view', params: { id: savedPlanId } }">계획 열기</router-link>
      </template>
      <button v-else-if="auth.isLoggedIn && !pickingDate" type="button" class="btn" :disabled="saving" @click="save">
        {{ saving ? '저장하는 중…' : '여행 계획으로 저장' }}
      </button>
      <button v-else-if="!auth.isLoggedIn" type="button" class="btn" @click="goLogin">로그인하고 저장</button>
    </div>
    <form v-if="auth.isLoggedIn && pickingDate" class="ai-draft-foot" @submit.prevent="save">
      <label :for="dateId">언제 떠나세요?</label>
      <input :id="dateId" ref="dateInput" v-model="chosenDate" class="input draft-date" type="date" name="startDate"
             :min="today" :disabled="saving" required>
      <button type="submit" class="btn" :disabled="saving || !validDate">
        {{ saving ? '저장하는 중…' : '저장' }}
      </button>
      <button type="button" class="btn btn-ghost" :disabled="saving" @click="cancelDate">취소</button>
    </form>
  </section>
</template>

<style scoped>
#ai .ai-draft-foot { flex-wrap: wrap; }
.draft-date { width: auto; max-width: 100%; }
.ai-issue-source { margin-left: 6px; font-size: 12px; color: var(--muted); text-decoration: underline; white-space: nowrap; }
.ai-item-body { min-width: 0; }
.ai-item-top { display: flex; align-items: flex-start; justify-content: space-between; gap: 8px; }
.ai-item-name { min-width: 0; overflow-wrap: anywhere; }
.ai-item-acts { display: inline-flex; align-items: center; gap: 4px; flex: none; }
.ai-mini-btn {
  height: 26px; padding: 0 8px; border: 1.5px solid var(--line); border-radius: 999px;
  background: var(--white); color: var(--ink); font-size: 12px; font-weight: 700; cursor: pointer; white-space: nowrap;
}
.ai-mini-btn:hover, .ai-mini-btn.on { background: var(--mustard); }
.ai-mini-btn:disabled { opacity: .6; cursor: default; }
.ai-swap-box {
  margin-top: 8px; padding: 10px 12px; background: var(--paper); border: 1.5px solid var(--line);
  border-radius: 10px; display: grid; gap: 8px;
}
.ai-swap-head {
  display: flex; align-items: center; justify-content: space-between; gap: 8px;
  font-size: 12.5px; font-weight: 800;
}
.ai-swap-close {
  border: 0; background: none; color: var(--muted); font-size: 14px; cursor: pointer; padding: 0 4px;
}
.ai-swap-close:hover { color: var(--ink); }
.ai-swap-msg { margin: 0; font-size: 13px; }
.ai-swap-err { margin: 0; font-size: 13px; color: var(--danger); font-weight: 700; }
.ai-swap-list { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
.ai-swap-cand {
  display: flex; align-items: center; gap: 10px; padding: 8px; background: var(--white);
  border: 1px solid var(--line); border-radius: 8px;
}
.ai-swap-thumb {
  width: 44px; height: 44px; border-radius: 8px; object-fit: cover; flex: none; border: 1px solid var(--line);
}
.ai-swap-info { flex: 1; min-width: 0; display: grid; gap: 2px; }
.ai-swap-info b { font-size: 13.5px; overflow-wrap: anywhere; }
.ai-swap-info small { font-size: 12px; overflow-wrap: anywhere; }
.ai-day-city {
  font-size: 13px; font-weight: 700; padding: 1px 8px; border-radius: 999px;
  background: var(--paper); border: 1px solid var(--line); color: var(--ink);
}
.ai-move {
  margin: 0 0 10px; padding: 8px 10px; background: var(--paper);
  border: 1.5px solid var(--line); border-radius: 10px; display: grid; gap: 3px;
}
.ai-move-main { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 14px; }
.ai-move-time { font-weight: 700; color: var(--ink); }
.ai-move-meta { margin: 0; font-size: 13px; overflow-wrap: anywhere; }
.ai-move-badge {
  font-size: 11.5px; font-weight: 700; padding: 1px 7px; border-radius: 999px;
  border: 1px solid var(--line); background: var(--white); color: var(--ink); white-space: nowrap;
}
.ai-move-badge.ref { background: var(--mustard); }
</style>
