<script setup>
/* 일반 멤버용 빠른 요청 버튼: 재촉하기 + (선택) 공동 방장 권한 요청하기 */
import { computed, ref } from 'vue';
import { roomsApi } from '@/api/rooms';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';

const props = defineProps({
  topic: { type: String, required: true },
  nudgeLabel: { type: String, default: '🔔 재촉하기' },
  showRequest: { type: Boolean, default: true },
});

const room = useRoomStore();
const toast = useToastStore();

const roomId = computed(() => room.snapshot?.room?.roomId);
const nudging = ref(false);
const requesting = ref(false);

async function sendNudge() {
  if (nudging.value || !roomId.value) return;
  nudging.value = true;
  try {
    await roomsApi.nudge(roomId.value, props.topic);
    toast.show('방장님께 살짝 재촉했어요!', 'ok');
  } catch (e) {
    toast.show(e?.message || '잠시 뒤에 다시 눌러 주세요.', 'err');
  } finally {
    nudging.value = false;
  }
}

async function sendRequest() {
  if (requesting.value || room.myPermissionPending || !roomId.value) return;
  requesting.value = true;
  try {
    await roomsApi.requestPermission(roomId.value);
    room.myPermissionPending = true;
    toast.show('방장님께 권한을 요청했어요!', 'ok');
  } catch (e) {
    if (e?.status === 409) room.myPermissionPending = true;
    toast.show(e?.message || '권한 요청을 보내지 못했어요.', 'err');
  } finally {
    requesting.value = false;
  }
}
</script>

<template>
  <span class="mab">
    <button class="btn btn-sm" type="button" :disabled="nudging" @click="sendNudge">{{ nudgeLabel }}</button>
    <button
      v-if="showRequest" class="btn btn-sm btn-yellow" type="button"
      :disabled="requesting || room.myPermissionPending" @click="sendRequest"
    >
      {{ room.myPermissionPending ? '요청 보냄 · 기다리는 중' : '🙋 권한 요청하기' }}
    </button>
  </span>
</template>

<style scoped>
.mab { display: inline-flex; gap: 6px; flex-wrap: wrap; align-items: center; }
</style>
