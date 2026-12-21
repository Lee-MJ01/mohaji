<script setup>
import { computed, ref, watch } from 'vue';
import { plansApi } from '@/api/plans';
import { useToastStore } from '@/stores/toast';
import ChecklistTemplatePicker from '@/components/common/ChecklistTemplatePicker.vue';

// F6 개인 여행 계획 준비물 체크리스트 (DB 저장, 소유자 전용)
const props = defineProps({
  planId: { type: Number, required: true },
  startDate: { type: String, default: '' },
  defaultMode: { type: String, default: '' },
  offline: { type: Boolean, default: false },
});

const toast = useToastStore();

const items = ref([]);
const loading = ref(false);
const unavailable = ref(false);
const title = ref('');
const adding = ref(false);
const batchAdding = ref(false);
const showTemplate = ref(false);

const doneCount = computed(() => items.value.filter((it) => it.checked).length);
const progressPct = computed(() => (items.value.length ? Math.round((doneCount.value / items.value.length) * 100) : 0));
const existingTitles = computed(() => items.value.map((it) => it.title));
const canAdd = computed(() => !props.offline && title.value.trim().length > 0 && title.value.length <= 60 && !adding.value);

async function load() {
  if (!props.planId) return;
  loading.value = true;
  unavailable.value = false;
  try {
    items.value = (await plansApi.checklist(props.planId)) || [];
  } catch {
    // DB 테이블 미적용 또는 오프라인 캐시 미보유 시 전체 화면을 막지 않는다
    unavailable.value = true;
    items.value = [];
  } finally {
    loading.value = false;
  }
}

watch(() => props.planId, load, { immediate: true });

async function addItem() {
  if (!canAdd.value) return;
  adding.value = true;
  try {
    const saved = await plansApi.addChecklistItem(props.planId, title.value.trim());
    items.value = [...items.value, saved];
    title.value = '';
  } catch (e) {
    toast.show(e?.message || '준비물을 추가하지 못했어요.', 'err');
  } finally {
    adding.value = false;
  }
}

async function applyTemplate(selected) {
  if (props.offline || !selected.length || batchAdding.value) return;
  batchAdding.value = true;
  try {
    const res = await plansApi.addChecklistBatch(props.planId, selected);
    const added = res?.added || [];
    if (added.length) items.value = [...items.value, ...added];
    const skipped = res?.skippedCount || 0;
    if (added.length) {
      toast.show(skipped ? `준비물 ${added.length}개를 넣었어요 (이미 있는 ${skipped}개 제외)` : `준비물 ${added.length}개를 넣었어요.`, 'ok');
    } else {
      toast.show('고른 준비물이 이미 모두 들어 있어요.', 'ok');
    }
    showTemplate.value = false;
  } catch (e) {
    toast.show(e?.message || '템플릿 준비물을 넣지 못했어요.', 'err');
  } finally {
    batchAdding.value = false;
  }
}

async function toggleItem(it, ev) {
  if (props.offline) {
    ev.target.checked = !!it.checked;
    toast.show('오프라인에서는 체크 상태를 바꿀 수 없어요.', 'err');
    return;
  }
  const next = ev.target.checked;
  const prev = !!it.checked;
  it.checked = next;
  try {
    const updated = await plansApi.updateChecklistItem(props.planId, it.itemId, { checked: next });
    it.checked = !!updated.checked;
  } catch (e) {
    it.checked = prev;
    ev.target.checked = prev;
    toast.show(e?.message || '준비물 상태를 바꾸지 못했어요.', 'err');
  }
}

async function removeItem(it) {
  if (props.offline) return;
  try {
    await plansApi.removeChecklistItem(props.planId, it.itemId);
    items.value = items.value.filter((x) => x.itemId !== it.itemId);
  } catch (e) {
    toast.show(e?.message || '준비물을 지우지 못했어요.', 'err');
  }
}
</script>

<template>
  <section class="panel plan-checklist" aria-label="여행 준비물 체크리스트">
    <div class="pc-head">
      <div>
        <h2>🧳 준비물 체크리스트</h2>
        <p class="muted pc-sub">
          <template v-if="items.length">{{ doneCount }} / {{ items.length }}개 챙겼어요 ({{ progressPct }}%)</template>
          <template v-else>계절·교통·동행에 맞는 준비물을 한 번에 채워 보세요.</template>
        </p>
      </div>
      <button v-if="!offline && !unavailable" type="button" class="btn btn-sm" @click="showTemplate = !showTemplate">
        {{ showTemplate ? '템플릿 닫기' : '✨ 템플릿으로 채우기' }}
      </button>
    </div>

    <p v-if="offline" class="muted pc-note">오프라인에서는 저장된 준비물 보기만 가능해요.</p>
    <p v-else-if="unavailable" class="muted pc-note">지금은 준비물 목록을 불러올 수 없어요. 잠시 뒤 다시 시도해 주세요.</p>

    <template v-else>
      <div v-if="items.length" class="budget-bar pc-bar"><i :style="{ width: `${progressPct}%` }"></i></div>

      <ChecklistTemplatePicker
        v-if="showTemplate && !offline"
        :existing-titles="existingTitles"
        :start-date="startDate"
        :default-mode="defaultMode"
        :busy="batchAdding"
        submit-label="준비물 넣기"
        @apply="applyTemplate"
        @close="showTemplate = false"
      />

      <form v-if="!offline" class="pc-add no-print" @submit.prevent="addItem">
        <input v-model="title" name="plan-checklist-title" class="input" maxlength="60"
               placeholder="챙길 준비물을 적어요 (예: 보조배터리, 우산)" aria-label="챙길 준비물">
        <button class="btn btn-coral btn-sm" type="submit" :disabled="!canAdd">추가</button>
      </form>

      <p v-if="loading" class="muted pc-note">준비물을 불러오는 중…</p>
      <ul v-else-if="items.length" class="pc-list">
        <li v-for="it in items" :key="it.itemId" :class="{ done: it.checked }">
          <label class="pc-item">
            <input type="checkbox" class="pc-chk" :checked="it.checked" :disabled="offline"
                   :aria-label="`${it.title} 챙겼어요`" @change="toggleItem(it, $event)">
            <span v-if="it.category" class="pc-cat">{{ it.category }}</span>
            <span class="pc-ttl">{{ it.title }}</span>
          </label>
          <button v-if="!offline" type="button" class="btn btn-sm btn-ghost no-print"
                  :aria-label="`${it.title} 지우기`" @click="removeItem(it)">지우기</button>
        </li>
      </ul>
      <p v-else class="muted pc-note">아직 준비물이 없어요. 위 <b>✨ 템플릿으로 채우기</b>로 빠르게 시작해 보세요.</p>
    </template>
  </section>
</template>

<style scoped>
.plan-checklist { margin-top: 18px; display: grid; gap: 10px; }
.pc-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 10px; flex-wrap: wrap; }
.pc-head h2 { margin: 0; font-family: var(--disp); font-weight: 400; font-size: 20px; color: var(--navy); }
.pc-sub { margin: 2px 0 0; font-size: 13px; }
.pc-note { margin: 0; font-size: 13px; }
.pc-bar { height: 8px; }
.pc-add { display: flex; gap: 8px; flex-wrap: wrap; }
.pc-add .input { flex: 1 1 220px; }
.pc-list { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
.pc-list li {
  display: flex; align-items: center; justify-content: space-between; gap: 8px;
  padding: 9px 12px; border: 1.5px solid var(--line); border-radius: 12px; background: var(--white);
  box-shadow: 0 3px 0 #d7e2f1;
}
.pc-item { display: flex; align-items: center; gap: 8px; flex: 1; min-width: 0; cursor: pointer; }
.pc-chk { width: 18px; height: 18px; accent-color: var(--case); flex: none; }
.pc-cat {
  font-size: 11px; font-weight: 800; padding: 2px 7px; border-radius: 999px;
  background: var(--case-s); border: 1px solid transparent; color: var(--case-d); flex: none;
}
.pc-ttl { font-weight: 700; font-size: 14px; color: var(--navy); overflow-wrap: anywhere; }
.pc-list li.done .pc-ttl { text-decoration: line-through; color: var(--navy-2); }
</style>
