<script setup>
import { onBeforeUnmount, ref, watch } from 'vue';
import http from '@/api/http';
import PlanEditorView from '@/views/plan/PlanEditorView.vue';
import ProposalReadView from './ProposalReadView.vue';

// wishes : 방 찜 목록 — 편집기 검색 패널 위에 "방 찜" 줄로 보여 바로 담게 한다
const props = defineProps({ roomId: String, proposalId: Number, revision: Number, locked: Boolean, wishes: { type: Array, default: () => [] } });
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

/** 편집 화면이 계산한 경비 값(시내 교통비·주차비) 저장 — 계획안 카드 경비에 들어간다. 실패해도 편집은 그대로 */
async function saveCost(cost) {
  try { await http.put(url + '/cost', cost); } catch { /* 다음에 값이 바뀌면 다시 보낸다 */ }
}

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
  <PlanEditorView v-if="snapshot && !locked" :room-snapshot="snapshot" :wishes="wishes" @op="submit" @cost="saveCost" />
  <ProposalReadView v-else-if="snapshot" :snapshot="snapshot" />
</template>
