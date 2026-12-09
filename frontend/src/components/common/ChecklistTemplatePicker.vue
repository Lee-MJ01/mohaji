<script setup>
import { computed, ref, watch } from 'vue';
import { COMPANIONS, SEASONS, TRANSPORTS, buildTemplateItems, detectSeason, detectTransport } from '@/utils/checklistTemplates';

// 계절·교통·동행별 여행 준비물 템플릿 선택기 (여행방 할 일 · 개인 계획 체크리스트 공용)
const props = defineProps({
  /** 이미 들어 있는 항목 제목 배열 (중복 표시·자동 제외용) */
  existingTitles: { type: Array, default: () => [] },
  /** 여행 시작일 (있으면 계절 자동 선택) */
  startDate: { type: String, default: '' },
  /** 기본 이동 수단 (CAR / TRANSIT / WALK) */
  defaultMode: { type: String, default: '' },
  /** 제출 중 비활성화 */
  busy: { type: Boolean, default: false },
  /** 버튼 문구 */
  submitLabel: { type: String, default: '한 번에 넣기' },
});
const emit = defineEmits(['apply', 'close']);

const season = ref(detectSeason(props.startDate));
const transport = ref(detectTransport(props.defaultMode));
const companion = ref('friends');
const includeBase = ref(true);
const deselected = ref(new Set());

watch(() => props.startDate, (v) => { if (v) season.value = detectSeason(v); });
watch(() => props.defaultMode, (v) => { if (v) transport.value = detectTransport(v); });

const existingSet = computed(() => new Set((props.existingTitles || []).map((t) => String(t || '').trim().toLowerCase())));
const candidates = computed(() => buildTemplateItems({
  season: season.value,
  transport: transport.value,
  companion: companion.value,
  includeBase: includeBase.value,
}).map((it) => {
  const exists = existingSet.value.has(it.title.toLowerCase());
  return { ...it, exists, checked: !exists && !deselected.value.has(it.title) };
}));

const selectedItems = computed(() => candidates.value.filter((it) => it.checked));

function toggleItem(title) {
  const next = new Set(deselected.value);
  if (next.has(title)) next.delete(title);
  else next.add(title);
  deselected.value = next;
}

function submit() {
  if (!selectedItems.value.length || props.busy) return;
  emit('apply', selectedItems.value.map(({ title, category }) => ({ title, category })));
}
</script>

<template>
  <section class="tpl-box" aria-label="준비물 템플릿 고르기">
    <div class="tpl-head">
      <b>🧳 조건별 준비물 추천</b>
      <button type="button" class="btn btn-sm btn-ghost" @click="emit('close')">닫기</button>
    </div>

    <div class="tpl-groups">
      <div class="tpl-row">
        <span class="tpl-label">계절</span>
        <div class="tpl-chips" role="group" aria-label="계절 선택">
          <button v-for="s in SEASONS" :key="s.id" type="button" class="tpl-chip" :class="{ on: season === s.id }" @click="season = s.id">{{ s.label }}</button>
        </div>
      </div>
      <div class="tpl-row">
        <span class="tpl-label">교통</span>
        <div class="tpl-chips" role="group" aria-label="교통 수단 선택">
          <button v-for="t in TRANSPORTS" :key="t.id" type="button" class="tpl-chip" :class="{ on: transport === t.id }" @click="transport = t.id">{{ t.label }}</button>
        </div>
      </div>
      <div class="tpl-row">
        <span class="tpl-label">동행</span>
        <div class="tpl-chips" role="group" aria-label="동행 선택">
          <button v-for="c in COMPANIONS" :key="c.id" type="button" class="tpl-chip" :class="{ on: companion === c.id }" @click="companion = c.id">{{ c.label }}</button>
        </div>
      </div>
      <label class="tpl-base">
        <input v-model="includeBase" type="checkbox" name="tpl-include-base">
        기본 필수품 포함
      </label>
    </div>

    <ul class="tpl-list">
      <li v-for="it in candidates" :key="it.title" :class="{ exists: it.exists }">
        <label>
          <input type="checkbox" :checked="it.checked" :disabled="it.exists" @change="toggleItem(it.title)">
          <span class="tpl-cat">{{ it.category }}</span>
          <span class="tpl-ttl">{{ it.title }}</span>
          <small v-if="it.exists" class="muted">이미 있음</small>
        </label>
      </li>
    </ul>

    <div class="tpl-foot">
      <small class="muted">고른 항목 {{ selectedItems.length }}개 (이미 있는 항목은 빼고 넣어요)</small>
      <button type="button" class="btn btn-coral btn-sm" :disabled="!selectedItems.length || busy" @click="submit">
        {{ busy ? '넣는 중…' : `${selectedItems.length}개 ${submitLabel}` }}
      </button>
    </div>
  </section>
</template>

<style scoped>
.tpl-box { background: var(--paper); border: var(--bd); border-radius: var(--r); padding: 12px; display: grid; gap: 10px; }
.tpl-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.tpl-groups { display: grid; gap: 8px; }
.tpl-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.tpl-label { font-size: 12px; font-weight: 800; color: var(--muted); min-width: 34px; }
.tpl-chips { display: flex; gap: 6px; flex-wrap: wrap; }
.tpl-chip {
  border: 1.5px solid var(--ink); background: var(--white); color: var(--ink);
  border-radius: 999px; padding: 4px 10px; font-size: 12.5px; font-weight: 700; cursor: pointer;
}
.tpl-chip.on { background: var(--yellow); box-shadow: 0 2px 0 var(--ink); }
.tpl-base { display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; font-weight: 700; cursor: pointer; }
.tpl-list {
  list-style: none; margin: 0; padding: 8px; background: var(--white); border: 1px dashed var(--line);
  border-radius: 10px; display: grid; grid-template-columns: repeat(auto-fill, minmax(190px, 1fr)); gap: 6px 10px;
  max-height: 220px; overflow: auto;
}
.tpl-list label { display: flex; align-items: center; gap: 6px; font-size: 13px; cursor: pointer; }
.tpl-list li.exists { opacity: .55; }
.tpl-list li.exists label { cursor: default; }
.tpl-cat {
  font-size: 10.5px; font-weight: 800; padding: 1px 5px; border-radius: 999px;
  background: var(--paper); border: 1px solid var(--line); color: var(--muted); flex: none;
}
.tpl-ttl { overflow-wrap: anywhere; }
.tpl-foot { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
</style>
