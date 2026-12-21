<script setup>
/* 할 일: 추가, 담당자 고르기, 완료 체크, 삭제 (멤버 누구나) */
import { computed, inject, ref } from 'vue';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import ChecklistTemplatePicker from '@/components/common/ChecklistTemplatePicker.vue';

const MAX = 60;
const room = useRoomStore();
const toast = useToastStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const roomId = computed(() => room.snapshot.room.roomId);
const tasks = computed(() => room.snapshot.tasks);
const members = computed(() => room.snapshot.members);
const doneCount = computed(() => tasks.value.filter((t) => t.done).length);

const title = ref('');
const assignee = ref('');
const adding = ref(false);
const showTemplate = ref(false);
const batchAdding = ref(false);
const existingTitles = computed(() => tasks.value.map((t) => t.title));
const tripStart = computed(() => room.snapshot?.room?.tripStart || room.snapshot?.room?.dateWindowStart || '');
const canAdd = computed(() => title.value.trim().length > 0 && title.value.length <= MAX && !adding.value);

async function add() {
  if (!canAdd.value) return;
  adding.value = true;
  try {
    const task = await roomsApi.addTask(roomId.value, title.value.trim(), assignee.value || undefined);
    room.applyEvent({ type: 'TASK_ADDED', roomId: roomId.value, payload: { task } });
    title.value = '';
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    adding.value = false;
  }
}

async function update(t, body) {
  try {
    const task = await roomsApi.updateTask(roomId.value, t.taskId, body);
    room.applyEvent({ type: 'TASK_UPDATED', roomId: roomId.value, payload: { task } });
    return true;
  } catch (e) {
    toast.show(e.message, 'err');
    return false;
  }
}

// 실패하면 체크칸·선택칸을 원래 값으로 되돌린다
const setDone = async (t, ev) => { if (!(await update(t, { done: ev.target.checked }))) ev.target.checked = t.done; };
const setAssignee = async (t, ev) => {
  if (!(await update(t, ev.target.value ? { assigneeId: ev.target.value } : { clearAssignee: true }))) ev.target.value = t.assigneeId || '';
};

async function remove(t) {
  try {
    await roomsApi.removeTask(roomId.value, t.taskId);
    room.applyEvent({ type: 'TASK_REMOVED', roomId: roomId.value, payload: { taskId: t.taskId } });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

async function applyTemplate(selected) {
  if (!selected.length || batchAdding.value) return;
  batchAdding.value = true;
  try {
    const res = await roomsApi.addTasksBatch(roomId.value, selected.map((it) => it.title));
    const added = res?.added || [];
    added.forEach((task) => {
      room.applyEvent({ type: 'TASK_ADDED', roomId: roomId.value, payload: { task } });
    });
    const skipped = res?.skippedCount || 0;
    if (added.length) {
      toast.show(skipped ? `할 일 ${added.length}개를 한 번에 넣었어요 (이미 있는 ${skipped}개 제외)` : `할 일 ${added.length}개를 한 번에 넣었어요.`, 'ok');
    } else {
      toast.show('고른 항목이 이미 모두 들어 있어요.', 'ok');
    }
    showTemplate.value = false;
  } catch (e) {
    toast.show(e.message || '템플릿 할 일을 넣지 못했어요.', 'err');
  } finally {
    batchAdding.value = false;
  }
}
</script>

<template>
  <div class="tl">
    <form class="add" @submit.prevent="add">
      <input v-model="title" class="input" maxlength="60" placeholder="할 일을 적어요 (예: 숙소 알아보기)" aria-label="할 일">
      <select v-model="assignee" class="select" aria-label="담당자">
        <option value="">담당자 없음</option>
        <option v-for="m in members" :key="m.userId" :value="m.userId">{{ m.userName }}</option>
      </select>
      <button class="btn btn-coral" type="submit" :disabled="!canAdd">추가</button>
    </form>

    <div class="sum">
      <span>{{ doneCount }} / {{ tasks.length }}개 끝냈어요</span>
      <span v-if="flashes.tasks" class="rm-who">{{ flashes.tasks }}</span>
      <button type="button" class="btn btn-sm tpl-toggle" @click="showTemplate = !showTemplate">
        {{ showTemplate ? '템플릿 닫기' : '🧳 준비물 템플릿으로 채우기' }}
      </button>
    </div>

    <ChecklistTemplatePicker
      v-if="showTemplate"
      :existing-titles="existingTitles"
      :start-date="tripStart"
      :busy="batchAdding"
      submit-label="할 일에 넣기"
      @apply="applyTemplate"
      @close="showTemplate = false"
    />
    <p v-if="!tasks.length" class="muted">아직 할 일이 없어요. 숙소·교통·예약처럼 나눌 일을 적어 보세요.</p>

    <ul class="list">
      <li v-for="t in tasks" :key="t.taskId" :class="{ done: t.done, 'rm-flash': flashes['task:' + t.taskId] }">
        <input type="checkbox" class="chk" :checked="t.done" :aria-label="`${t.title} 끝냈어요`" @change="setDone(t, $event)">
        <div class="mid">
          <span class="ttl">{{ t.title }}</span>
          <span v-if="flashes['task:' + t.taskId]" class="rm-who">{{ flashes['task:' + t.taskId] }}</span>
        </div>
        <select class="select sm" :value="t.assigneeId || ''" :aria-label="`${t.title} 담당자`" @change="setAssignee(t, $event)">
          <option value="">담당자 없음</option>
          <option v-for="m in members" :key="m.userId" :value="m.userId">{{ m.userName }}</option>
        </select>
        <button class="btn btn-sm btn-danger" type="button" :aria-label="`${t.title} 지우기`" @click="remove(t)">지우기</button>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.tl { display: grid; gap: 14px; padding: 16px; background: var(--lining); border: var(--bd); border-radius: var(--r-xl); box-shadow: var(--ledge); }
.add { display: flex; gap: 8px; flex-wrap: wrap; }
.add .input { flex: 1 1 220px; }
.add .select { width: 150px; }
.sum { display: flex; align-items: center; gap: 10px; font-weight: 700; font-size: 14px; flex-wrap: wrap; }
.tpl-toggle { margin-left: auto; }
.list { list-style: none; margin: 0; padding: 0 0 6px; display: grid; gap: 14px; }
.list:empty { display: none; }
.list li { display: flex; align-items: center; gap: 10px; background: var(--white); border: var(--bd); border-radius: var(--r); box-shadow: var(--ledge); padding: 8px 12px; flex-wrap: wrap; }
.chk { width: 20px; height: 20px; accent-color: var(--case); flex: none; }
.mid { flex: 1; min-width: 140px; display: grid; }
.ttl { font-weight: 700; overflow-wrap: anywhere; }
.done .ttl { text-decoration: line-through; color: var(--muted); }
.select.sm { width: 130px; height: 34px; font-size: 13px; }
</style>
