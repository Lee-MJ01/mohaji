<script setup>
/* 1인 예산: 방장·공동 방장이 바꿀 수 있고(0~1,000만 원), 비우면 "미정"이 된다 */
import { computed, inject, ref, watch } from 'vue';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { formatWon } from '@/utils/room';
import MemberActionBar from './MemberActionBar.vue';

const MAX = 10000000;
const room = useRoomStore();
const toast = useToastStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const r = computed(() => room.snapshot.room);
const current = computed(() => r.value.budgetPerPerson ?? null);
const canEdit = computed(() => room.isManager && r.value.status === 'PLANNING');
const editing = ref(false);
const draft = ref('');
const saving = ref(false);

watch(current, () => { if (!editing.value) draft.value = current.value == null ? '' : String(current.value); }, { immediate: true });
watch(canEdit, (ok) => { if (!ok) editing.value = false; });

const parsed = computed(() => {
  const s = String(draft.value).replace(/[,\s]/g, '');
  if (s === '') return { ok: true, value: null };
  if (!/^\d+$/.test(s)) return { ok: false, msg: '숫자만 입력해 주세요.' };
  const n = Number(s);
  if (n > MAX) return { ok: false, msg: '1,000만 원까지 입력할 수 있어요.' };
  return { ok: true, value: n };
});

function open() {
  if (!canEdit.value) return;
  draft.value = current.value == null ? '' : String(current.value);
  editing.value = true;
}

async function save() {
  if (!parsed.value.ok || saving.value) return;
  saving.value = true;
  try {
    const res = await roomsApi.setBudget(r.value.roomId, parsed.value.value);
    room.applyEvent({ type: 'BUDGET_SET', roomId: r.value.roomId, payload: { budgetPerPerson: res?.budgetPerPerson ?? parsed.value.value } });
    editing.value = false;
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <div class="budget" :class="{ 'rm-flash': flashes.budget }">
    <div v-if="!editing" class="view">
      <div>
        <span class="lbl">1인 예산</span>
        <b class="val" :class="{ none: current == null }">{{ formatWon(current) }}</b>
        <span v-if="flashes.budget" class="rm-who">{{ flashes.budget }}</span>
      </div>
      <button v-if="canEdit" class="btn btn-sm" type="button" @click="open">{{ current == null ? '정하기' : '바꾸기' }}</button>
    </div>
    <div v-if="!editing && !room.isManager && r.status === 'PLANNING'" class="member-help">
      <p v-if="current == null" class="muted">방장이나 공동 방장이 정하면 여기에 보여요.</p>
      <MemberActionBar topic="BUDGET" />
    </div>
    <form v-else-if="editing" class="edit" @submit.prevent="save">
      <label class="lbl" for="budget-input">1인 예산 (원)</label>
      <div class="row">
        <input id="budget-input" v-model="draft" name="budgetPerPerson" class="input" inputmode="numeric" placeholder="예: 300000 (비우면 미정)" autofocus @keydown.esc="editing = false">
        <button class="btn btn-sm btn-coral" type="submit" :disabled="!parsed.ok || saving">저장</button>
        <button class="btn btn-sm btn-ghost" type="button" @click="editing = false">취소</button>
      </div>
      <p v-if="!parsed.ok" class="hint err">{{ parsed.msg }}</p>
      <p v-else class="hint">{{ formatWon(parsed.value) }}</p>
    </form>
  </div>
</template>

<style scoped>
.budget { display: grid; gap: 8px; }
.view { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.lbl { display: block; font-size: 13px; font-weight: 700; color: var(--muted); }
.val { font-family: var(--disp); font-weight: 400; font-size: 26px; color: var(--forest); }
.val.none { color: var(--muted); font-size: 20px; }
.member-help { display: grid; gap: 6px; font-size: 13px; }
.edit { display: grid; gap: 6px; }
.row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
.row .input { flex: 1; min-width: 160px; height: 38px; }
</style>
