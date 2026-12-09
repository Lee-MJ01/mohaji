<script setup>
/* 일반 멤버용 빠른 요청 버튼: 재촉하기 + (선택) 공동 방장 권한 요청하기 */
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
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
const remainSec = ref(0);
let timer = null;

function startCountdown(sec) {
  const s = Math.max(0, Math.ceil(Number(sec) || 0));
  remainSec.value = s;
  if (timer) { clearInterval(timer); timer = null; }
  if (s <= 0) return;
  timer = setInterval(() => {
    if (remainSec.value <= 1) {
      remainSec.value = 0;
      clearInterval(timer);
      timer = null;
    } else {
      remainSec.value -= 1;
    }
  }, 1000);
}

const remainText = computed(() => {
  const s = remainSec.value;
  if (s <= 0) return '';
  const m = Math.ceil(s / 60);
  return s < 60 ? `${s}초 남음` : `${m}분 남음`;
});

async function loadCooldown() {
  if (!roomId.value) return;
  try {
    const map = await roomsApi.nudgeCooldowns(roomId.value);
    const sec = map?.[props.topic?.toUpperCase?.()] ?? 0;
    startCountdown(sec);
  } catch { /* 조회 실패는 무시하고 버튼만 열어 둔다 */ }
}

onMounted(loadCooldown);
watch([roomId, () => props.topic], loadCooldown);
onBeforeUnmount(() => { if (timer) clearInterval(timer); });

async function sendNudge() {
  if (nudging.value || remainSec.value > 0 || !roomId.value) return;
  nudging.value = true;
  try {
    const res = await roomsApi.nudge(roomId.value, props.topic);
    startCountdown(res?.cooldownSeconds || 1800);
    toast.show(res?.message || '방장님께 살짝 재촉했어요!', 'ok');
  } catch (e) {
    if (e?.status === 429) {
      const m = String(e.message || '').match(/(\d+)\s*분/);
      if (m) startCountdown(Number(m[1]) * 60);
      else loadCooldown();
    }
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
    <button
      class="btn btn-sm" type="button" :disabled="nudging || remainSec > 0"
      :title="remainText ? `${remainText} 뒤에 다시 재촉할 수 있어요` : ''"
      @click="sendNudge"
    >
      {{ remainText ? `${nudgeLabel} (${remainText})` : nudgeLabel }}
    </button>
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
