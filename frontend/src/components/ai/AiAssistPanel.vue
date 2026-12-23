<script setup>
import { computed, nextTick, onBeforeUnmount, reactive, ref, useId, watch } from 'vue';
import { aiApi } from '@/api/ai';
import { useDraggable } from '@/composables/useDraggable';
import MascotDog from '@/components/common/MascotDog.vue';

const props = defineProps({
  page: { type: String, required: true },
  context: { type: Object, default: () => ({}) },
  chips: { type: Array, default: () => [] },
  actionLabel: { type: String, default: '＋ 담기' },
  title: { type: String, default: 'AI 장소 추천' },
  inline: { type: Boolean, default: false },
  hideResults: { type: Boolean, default: false },
  placeholder: { type: String, default: '원하는 장소나 분위기를 말해 주세요' },
  submitLabel: { type: String, default: '✨ 골라 줘' },
  triggerLabel: { type: String, default: '✨ AI에게 추천받기' },
  addedNos: { type: Array, default: () => [] },
  days: { type: Array, default: () => [] },
  selectedDay: { type: Number, default: 0 },
});

const emit = defineEmits(['results', 'action', 'focus', 'close', 'select-day']);

const inputId = `${useId()}-ai-query`;
const inputEl = ref(null);
const open = ref(false);
// 서랍형 : 머리를 잡고 끌어 옮기고, 접으면 제목 줄만 남는다 (위치는 기억)
const panelEl = ref(null);
const collapsed = ref(false);
const drag = useDraggable(panelEl, { storageKey: 'mohaji.aiPanelPos', top: 84 });
const query = ref('');
const loading = ref(false);
const error = ref('');
const searched = ref(false);
const message = ref('');
const aiUsed = ref(true);
const items = ref([]);
const broken = reactive({});
// 인라인(챗봇) 모드의 대화 : 최근 몇 턴만 보인다
const MAX_BUBBLES = 8;
const turns = ref([]); // [{ id, role: 'user' | 'bot', text, kind, query }]
const notice = ref(null); // 장소 추천이 아닌 답 (서랍형) : { text, kind, query }
const helperLink = (q) => `/ai?${new URLSearchParams({ q, send: '1' })}`;
const logEl = ref(null);
let turnSeq = 0;

let controller = null;
let inFlightKey = '';
let lastSuccessKey = '';

const addedSet = computed(() => new Set((props.addedNos || []).map(Number)));
const isAdded = (no) => addedSet.value.has(Number(no));

function cleanReason(item) {
  const raw = String(item?.reason || '').replace(/\*\*/g, '').replace(/^#+\s*/, '').trim();
  if (!raw) return '';
  // "음식점 · 기장군"처럼 바로 위 주소 줄과 겹치는 문구는 중복 노출하지 않는다
  const type = String(item?.contentType || '').trim();
  const addr = String(item?.addr || '').trim();
  if (type && raw.startsWith(`${type} ·`) && addr && raw.split('·').slice(1).every((p) => addr.includes(p.trim()))) {
    return '';
  }
  return raw;
}

function pushTurn(role, text, extra = {}) {
  if (!props.inline) return;
  turns.value = [...turns.value, { id: ++turnSeq, role, text, ...extra }].slice(-MAX_BUBBLES);
}

function scrollLogDown() {
  nextTick(() => {
    const el = logEl.value;
    if (el) el.scrollTop = el.scrollHeight;
  });
}
watch([turns, () => loading.value], scrollLogDown, { deep: true });

function buildBody(q) {
  const ctx = props.context || {};
  const sidoCode = ctx.sidoCode !== '' && ctx.sidoCode != null ? Number(ctx.sidoCode) : null;
  const gugunCode = sidoCode && ctx.gugunCode !== '' && ctx.gugunCode != null ? Number(ctx.gugunCode) : null;
  const body = {
    query: q,
    page: props.page,
    sidoCode: Number.isFinite(sidoCode) ? sidoCode : null,
    gugunCode: Number.isFinite(gugunCode) ? gugunCode : null,
    bounds: ctx.bounds || null,
    nearLat: ctx.near?.lat ?? null,
    nearLng: ctx.near?.lng ?? null,
    excludeNos: Array.isArray(ctx.excludeNos) ? ctx.excludeNos : [],
    contextNote: ctx.contextNote ? String(ctx.contextNote).slice(0, 300) : null,
    limit: ctx.limit || 6,
  };
  return body;
}

function keyOf(body) {
  return JSON.stringify([
    body.query, body.sidoCode, body.gugunCode, body.bounds, body.nearLat, body.nearLng, body.contextNote, body.limit,
  ]);
}

function cancelPending() {
  if (controller) {
    controller.abort();
    controller = null;
  }
  inFlightKey = '';
  loading.value = false;
}

async function ask(rawText) {
  const q = String(rawText ?? query.value).trim();
  if (!q) {
    error.value = '무엇을 찾는지 알려 주세요.';
    inputEl.value?.focus({ preventScroll: true });
    return;
  }
  if (q.length > 200) {
    error.value = '질문은 200자 이하로 입력해 주세요.';
    return;
  }
  query.value = q;
  const body = buildBody(q);
  const key = keyOf(body);

  // 같은 질문 연타 방지 : 진행 중이거나 방금 같은 조건으로 받은 결과가 그대로 있으면 무시
  if (loading.value && inFlightKey === key) return;
  if (!loading.value && searched.value && !error.value && lastSuccessKey === key) return;

  pushTurn('user', q);
  if (props.inline) query.value = '';
  if (controller) controller.abort();
  const current = new AbortController();
  controller = current;
  inFlightKey = key;
  loading.value = true;
  error.value = '';

  try {
    const res = await aiApi.recommend(body, { signal: current.signal });
    if (controller !== current || current.signal.aborted) return;
    notice.value = null;
    // 인사·날씨·여행과 무관한 질문 등은 서버 안내만 보여 준다. 인라인은 앞서 찾은 결과를 지우지 않는다
    if (res?.kind && res.kind !== 'PLACE') {
      const extra = { kind: res.kind, query: q };
      lastSuccessKey = key;
      pushTurn('bot', res.message, extra);
      if (!props.inline) {
        notice.value = { text: res.message, ...extra };
        items.value = [];
        searched.value = true;
        emit('results', [], { query: q, message: res.message, ai: res.ai !== false });
      }
      return;
    }
    items.value = Array.isArray(res?.items) ? res.items : [];
    message.value = res?.message || '';
    aiUsed.value = res?.ai !== false;
    searched.value = true;
    lastSuccessKey = key;
    pushTurn('bot', items.value.length
      ? `말씀하신 '${q}'에 맞는 곳 ${items.value.length}곳을 찾았어요. 지도와 목록에 보여 드릴게요!`
      : `'${q}'에 맞는 곳을 못 찾았어요. 지역을 넓혀 보거나 다르게 물어봐 주세요.`);
    emit('results', items.value, { query: q, message: message.value, ai: aiUsed.value });
  } catch (e) {
    if (controller !== current || current.signal.aborted) return;
    error.value = e?.message || '추천을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.';
    pushTurn('bot', `앗, ${error.value}`);
  } finally {
    if (controller === current) {
      controller = null;
      inFlightKey = '';
      loading.value = false;
    }
  }
}

function pickChip(chip) {
  ask(chip);
}

function openDrawer() {
  open.value = true;
  nextTick(() => inputEl.value?.focus({ preventScroll: true }));
}

function closeDrawer() {
  if (!open.value) return;
  cancelPending();
  open.value = false;
  emit('close');
}

function reset() {
  cancelPending();
  turns.value = [];
  searched.value = false;
  error.value = '';
  message.value = '';
  items.value = [];
  notice.value = null;
  lastSuccessKey = '';
}

function onWindowKeydown(e) {
  if (e.key === 'Escape' && open.value) {
    e.preventDefault();
    closeDrawer();
  }
}

watch(open, (val) => {
  if (typeof window === 'undefined') return;
  if (val) window.addEventListener('keydown', onWindowKeydown);
  else window.removeEventListener('keydown', onWindowKeydown);
});

onBeforeUnmount(() => {
  cancelPending();
  if (typeof window !== 'undefined') window.removeEventListener('keydown', onWindowKeydown);
});

defineExpose({ reset, openDrawer, closeDrawer, ask });
</script>

<template>
  <!-- 인라인 모드 (/attractions 목록 위) : 작은 대화창 -->
  <section v-if="inline" class="ai-assist-inline ai-chat" aria-label="AI 장소 추천">
    <header class="aic-head">
      <img class="aic-logo" :src="'/icons/logo-mark.svg'" alt="" width="22" height="21">
      <b>{{ title }}</b>
      <button v-if="turns.length" type="button" class="linkish aic-new" @click="reset">새로 묻기</button>
    </header>
    <div ref="logEl" class="aic-log" role="log" aria-live="polite" aria-label="대화">
      <div class="aic-row bot">
        <span class="aic-avatar" aria-hidden="true">
          <MascotDog pose="think" :size="32" :animated="false" />
        </span>
        <p class="aic-bubble">어떤 여행을 하고 싶어요? 지역이나 분위기, 하고 싶은 걸 말하면 여행지·맛집·숙소를 골라 드려요 😊</p>
      </div>
      <div v-if="chips.length" class="aic-row bot">
        <span class="aic-avatar ghost" aria-hidden="true"></span>
        <div class="aic-bubble aic-suggest">
          <span class="aic-suggest-lbl">이렇게 물어봐도 돼요</span>
          <div class="ai-assist-chips">
            <button v-for="chip in chips" :key="chip" type="button" class="sticker ai-chip"
                    :disabled="loading" @click="pickChip(chip)">{{ chip }}</button>
          </div>
        </div>
      </div>
      <div v-for="t in turns" :key="t.id" class="aic-row" :class="t.role">
        <span v-if="t.role === 'bot'" class="aic-avatar" aria-hidden="true">
          <MascotDog pose="think" :size="32" :animated="false" />
        </span>
        <div v-if="t.kind" class="aic-bubble aic-suggest">
          <span>{{ t.text }}</span>
          <a v-if="t.kind === 'HELP'" class="linkish" :href="helperLink(t.query)" target="_blank" rel="noopener noreferrer">AI 여행 도우미에게 물어보기 →</a>
          <div v-else-if="t.kind !== 'TALK' && chips.length" class="ai-assist-chips" role="group" aria-label="물어볼 수 있는 예시">
            <button v-for="chip in chips" :key="chip" type="button" class="sticker ai-chip"
                    :disabled="loading" @click="pickChip(chip)">{{ chip }}</button>
          </div>
        </div>
        <p v-else class="aic-bubble">{{ t.text }}</p>
      </div>
      <div v-if="loading" class="aic-row bot">
        <span class="aic-avatar" aria-hidden="true">
          <MascotDog pose="think" :size="32" />
        </span>
        <p class="aic-bubble typing" role="status" aria-label="AI가 고르는 중이에요"><i></i><i></i><i></i></p>
        <button type="button" class="linkish aic-cancel" @click="cancelPending">취소</button>
      </div>
    </div>
    <form class="aic-form" @submit.prevent="ask()">
      <label :for="inputId" class="sr-only">{{ title }}</label>
      <input :id="inputId" ref="inputEl" v-model="query" name="ai-recommend-query" class="aic-input"
             type="text" maxlength="200" :placeholder="placeholder" autocomplete="off">
      <button class="aic-send" type="submit" :disabled="loading || !query.trim()" aria-label="보내기">
        <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true"><path d="M12 19V6M12 6l-6 6M12 6l6 6" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/></svg>
      </button>
    </form>
    <template v-if="!hideResults && !loading && searched && items.length">
      <p v-if="!aiUsed" class="ai-assist-fallback">{{ message || '지금은 AI 대신 조건에 맞는 곳을 골랐어요.' }}</p>
      <p v-else-if="message" class="ai-assist-msg">{{ message }}</p>
      <div class="ai-assist-cards">
        <article v-for="item in items" :key="item.attractionNo" class="ai-card">
          <button type="button" class="ai-card-main" @click="emit('focus', item)">
            <img v-if="item.image && !broken[item.attractionNo]" :src="item.image" :alt="item.name"
                 width="64" height="64" loading="lazy" @error="broken[item.attractionNo] = true">
            <span v-else class="noimg" aria-hidden="true">·</span>
            <span class="ai-card-body">
              <b>{{ item.name }}</b>
              <small>{{ item.contentType }}<template v-if="item.addr"> · {{ item.addr }}</template></small>
              <span v-if="item.reason" class="ai-card-reason">{{ item.reason }}</span>
            </span>
          </button>
          <div class="ai-card-actions">
            <button type="button" class="btn btn-sm" :class="isAdded(item.attractionNo) ? 'btn-ghost' : 'btn-yellow'"
                    :disabled="isAdded(item.attractionNo)" @click="emit('action', item)">
              {{ isAdded(item.attractionNo) ? '담았어요 ✓' : actionLabel }}
            </button>
            <a class="ai-card-detail" :href="`/attractions/${item.attractionNo}`"
               target="_blank" rel="noopener noreferrer">자세히</a>
          </div>
        </article>
      </div>
    </template>
  </section>

  <!-- 서랍형 모드 (편집기·여행방) -->
  <div v-else class="ai-assist-wrap">
    <button v-if="!open" type="button" class="btn btn-coral ai-assist-fab" @click="openDrawer">
      {{ triggerLabel }}
    </button>

    <aside v-if="open" ref="panelEl" class="ai-assist-drawer" :class="{ collapsed, dragging: drag.dragging.value }"
           :style="drag.style.value" role="dialog" aria-modal="false" :aria-label="title"
           @keydown.escape.stop="closeDrawer">
      <header class="ai-drawer-head" title="끌어서 옮길 수 있어요" @pointerdown="drag.onPointerDown">
        <h2>{{ title }}</h2>
        <span class="ai-drawer-btns">
          <button type="button" class="ai-drawer-close" :aria-label="collapsed ? '추천 패널 펼치기' : '추천 패널 접기'"
                  :aria-expanded="!collapsed" @click="collapsed = !collapsed">{{ collapsed ? '＋' : '–' }}</button>
          <button type="button" class="ai-drawer-close" aria-label="추천 패널 닫기" @click="closeDrawer">×</button>
        </span>
      </header>

      <div v-show="!collapsed" class="ai-drawer-controls">
        <div v-if="days.length" class="ai-day-pick" role="group" aria-label="담을 날 선택">
          <span class="ai-day-lbl">담을 날</span>
          <button v-for="(dLabel, idx) in days" :key="dLabel" type="button" class="sticker ai-day-btn"
                  :class="{ on: idx === selectedDay }" :aria-pressed="idx === selectedDay"
                  @click="emit('select-day', idx)">{{ dLabel }}</button>
        </div>
        <div v-if="chips.length" class="ai-assist-chips">
          <button v-for="chip in chips" :key="chip" type="button" class="sticker ai-chip"
                  :disabled="loading" @click="pickChip(chip)">{{ chip }}</button>
        </div>
        <form class="ai-assist-form" @submit.prevent="ask()">
          <label :for="inputId" class="sr-only">{{ title }} 질문</label>
          <div class="ai-assist-input-row">
            <input :id="inputId" ref="inputEl" v-model="query" name="ai-recommend-query" class="input"
                   type="text" maxlength="200" :placeholder="placeholder">
            <button class="btn btn-coral btn-sm" type="submit" :disabled="loading">{{ submitLabel }}</button>
          </div>
        </form>
      </div>

      <div v-show="!collapsed" class="ai-drawer-body">
        <div v-if="loading" class="ai-assist-loading" role="status">
          <div class="ai-assist-status">
            <span>AI가 고르는 중이에요… 🔎</span>
            <button type="button" class="linkish" @click="cancelPending">취소</button>
          </div>
          <div v-for="n in 3" :key="n" class="ai-card skeleton" aria-hidden="true">
            <div class="ai-sk-thumb"></div>
            <div class="ai-sk-lines">
              <div class="sk-line"></div>
              <div class="sk-line short"></div>
            </div>
          </div>
        </div>

        <p v-else-if="error" class="ai-assist-error" role="alert">{{ error }}</p>

        <div v-else-if="notice" class="ai-assist-notice" role="status">
          <p>{{ notice.text }}</p>
          <a v-if="notice.kind === 'HELP'" class="linkish" :href="helperLink(notice.query)" target="_blank" rel="noopener noreferrer">AI 여행 도우미에게 물어보기 →</a>
          <p v-else-if="notice.kind !== 'TALK' && chips.length" class="muted">위의 빠른 질문을 눌러 보세요.</p>
        </div>

        <p v-else-if="searched && !items.length" class="muted ai-assist-empty" role="status">
          조건에 맞는 곳을 못 찾았어요. 지역을 넓혀 보거나 다르게 물어봐 주세요.
        </p>

        <template v-else-if="searched && items.length">
          <p v-if="!aiUsed" class="ai-assist-fallback">{{ message || '지금은 AI 대신 조건에 맞는 곳을 골랐어요.' }}</p>
          <p v-else-if="message" class="ai-assist-msg">{{ message }}</p>

          <div class="ai-assist-cards">
            <article v-for="item in items" :key="item.attractionNo" class="ai-card">
              <button type="button" class="ai-card-main" @click="emit('focus', item)">
                <img v-if="item.image && !broken[item.attractionNo]" :src="item.image" :alt="item.name"
                     width="64" height="64" loading="lazy" @error="broken[item.attractionNo] = true">
                <span v-else class="noimg" aria-hidden="true">·</span>
                <span class="ai-card-body">
                  <b>{{ item.name }}</b>
                  <small>{{ item.contentType }}<template v-if="item.addr"> · {{ item.addr }}</template></small>
                  <span v-if="cleanReason(item)" class="ai-card-reason">{{ cleanReason(item) }}</span>
                </span>
              </button>
              <div class="ai-card-actions">
                <button type="button" class="btn btn-sm" :class="isAdded(item.attractionNo) ? 'btn-ghost' : 'btn-yellow'"
                        :disabled="isAdded(item.attractionNo)" @click="emit('action', item)">
                  {{ isAdded(item.attractionNo) ? '담았어요 ✓' : actionLabel }}
                </button>
                <a class="ai-card-detail" :href="`/attractions/${item.attractionNo}`"
                   target="_blank" rel="noopener noreferrer">자세히</a>
              </div>
            </article>
          </div>
        </template>

        <p v-else class="muted ai-assist-hint">
          여행지·맛집·숙소를 골라 드려요. 위의 빠른 질문을 누르거나 원하는 조건을 입력해 보세요.
        </p>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.aic-avatar {
  width: 36px;
  height: 36px;
  border: 0;
  border-radius: 0;
  background: transparent;
  overflow: hidden;
}
.ai-assist-notice { display: grid; gap: 6px; }
.ai-assist-notice p { margin: 0; }
.ai-day-pick { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin-bottom: 8px; }
.ai-day-lbl { font-size: 12px; font-weight: 700; color: var(--muted); }
.ai-day-btn { padding: 3px 9px; font-size: 12px; }
</style>
