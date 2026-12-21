<script setup>
import { computed, onMounted, ref } from 'vue';
import { feedsApi } from '@/api/feeds';

// 일출·일몰 (F113) — 현재 해 위치를 2차 베지어 아크 위에 표시
const props = defineProps({ lat: Number, lng: Number });

const s = ref(null);
const error = ref(false);

onMounted(async () => {
  try {
    s.value = await feedsApi.sun({ lat: props.lat, lng: props.lng });
  } catch {
    error.value = true;
  }
});

const toMin = (hhmm) => Number(hhmm.slice(0, 2)) * 60 + Number(hhmm.slice(3, 5));
const sunPos = computed(() => {
  const now = new Date();
  const span = toMin(s.value.sunset) - toMin(s.value.sunrise);
  const t = Math.min(1, Math.max(0, (now.getHours() * 60 + now.getMinutes() - toMin(s.value.sunrise)) / span));
  return {
    x: ((1 - t) ** 2 * 15 + 2 * (1 - t) * t * 150 + t ** 2 * 285).toFixed(1),
    y: ((1 - t) ** 2 * 80 + 2 * (1 - t) * t * -30 + t ** 2 * 80).toFixed(1),
  };
});
</script>

<template>
  <div class="panel sun-arc">
    <div class="panel-head"><h3>일출 · 일몰</h3><span class="tag sky">오늘</span></div>
    <p v-if="error" class="muted">일출·일몰을 불러오지 못했어요.</p>
    <div v-else-if="!s"><div class="skeleton sk-line" style="height:90px"></div></div>
    <template v-else>
      <svg viewBox="0 0 300 90" role="img" aria-label="오늘의 해 위치">
        <path d="M15 80 Q150 -30 285 80" fill="none" stroke="var(--navy)" stroke-width="2" stroke-dasharray="5 6" />
        <line x1="0" y1="80" x2="300" y2="80" stroke="var(--navy)" stroke-width="2" />
        <circle :cx="sunPos.x" :cy="sunPos.y" r="10" fill="var(--go)" stroke="var(--navy)" stroke-width="2" />
      </svg>
      <div class="times">
        <span>🌅 {{ s.sunrise }}</span>
        <span class="muted" style="font-weight:600">낮 {{ Math.floor(s.dayLengthMinutes / 60) }}시간 {{ s.dayLengthMinutes % 60 }}분</span>
        <span>🌇 {{ s.sunset }}</span>
      </div>
    </template>
  </div>
</template>
