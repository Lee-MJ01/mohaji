<script setup>
import { onBeforeUnmount, ref, watch } from 'vue';
import http from '@/api/http';
import PlanEditorView from '@/views/plan/PlanEditorView.vue';

const props = defineProps({ roomId: String, proposalId: Number, revision: Number, locked: Boolean });
const snapshot = ref(null);
const error = ref('');
const pending = ref(0);
const queue = [];
let active = true;
let request = 0;
let version = 0;
const url = `/rooms/${props.roomId}/proposals/${props.proposalId}`;

async function reload() {
  const seq = ++request;
  try {
    const { data } = await http.get(url);
    if (active && seq === request && !pending.value && data.version >= version) {
      version = data.version;
      snapshot.value = data;
    }
  } catch (e) {
    if (active && seq === request) error.value = e.message;
  }
}
watch(() => props.revision, reload, { immediate: true });
onBeforeUnmount(() => { active = false; });

async function submit(op) {
  queue.push({ opId: crypto.randomUUID(), baseVersion: version, op: JSON.parse(JSON.stringify(op)) });
  pending.value++;
  if (pending.value > 1) return;
  while (queue.length) {
    const entry = queue[0];
    try {
      let response;
      try {
        response = await http.post(url + '/ops', entry);
      } catch (e) {
        if (e.status) throw e;
        response = await http.post(url + '/ops', entry);
      }
      version = Math.max(version, response.data.version);
    } catch (e) {
      error.value = e.message;
    } finally {
      queue.shift();
      pending.value--;
    }
  }
  await reload();
}
</script>
<template>
  <p v-if="error" role="alert">{{ error }}</p>
  <p v-if="pending" role="status">편집 내용을 저장하고 있어요.</p>
  <PlanEditorView v-if="snapshot && !locked" :room-snapshot="snapshot" @op="submit" />
  <section v-else-if="snapshot">
    <h3>{{ snapshot.plan.title }}</h3>
    <div v-for="(day, i) in snapshot.days" :key="i">
      <h4>{{ i + 1 }}일차</h4>
      <ol v-for="b in day" :key="b.uid">
        <li v-for="item in b.items" :key="item.uid">{{ item.place?.name || item.title }}</li>
      </ol>
    </div>
  </section>
</template>
