<script setup>
import { onMounted, ref } from 'vue';
import { feedsApi } from '@/api/feeds';
import { WEATHER_EMOJI, WEEK_KR } from '@/utils/constants';

// 날씨 5일 예보 (F111) — 좌표로 독립 로딩
const props = defineProps({ lat: Number, lng: Number });

const res = ref(null);
const error = ref('');
const todayIso = new Date().toISOString().slice(0, 10);
const dayName = (d) => (d.date === todayIso ? '오늘' : WEEK_KR[new Date(d.date + 'T00:00:00').getDay()]);

onMounted(async () => {
  try {
    res.value = await feedsApi.weather({ lat: props.lat, lng: props.lng });
  } catch (e) {
    error.value = e.message || '날씨 정보를 잠시 불러올 수 없어요.';
  }
});
</script>

<template>
  <div class="panel">
    <div class="panel-head"><h3>여행 날씨</h3><span class="tag sky">5일</span></div>
    <p v-if="error" class="muted">{{ error }}</p>
    <div v-else-if="!res"><div class="skeleton sk-line" style="height:90px"></div></div>
    <div v-else-if="!res.available" class="empty" style="padding:22px 12px">
      <b style="font-size:20px">날씨 안내</b><p style="margin:4px 0 0">{{ res.message || '지금은 날씨를 볼 수 없어요. 나중에 다시 확인해 주세요' }}</p>
    </div>
    <template v-else>
      <div class="weather-row">
        <div v-for="d in res.days" :key="d.date">
          {{ dayName(d) }}<b :title="d.description">{{ WEATHER_EMOJI[String(d.icon).slice(0, 2)] || '🌡' }}</b>
          <span class="t">{{ d.max }}° / {{ d.min }}°</span><br><span class="pop">☔ {{ d.pop }}%</span>
        </div>
      </div>
      <p v-if="res.message" class="muted" style="font-size:12px;margin-top:8px">※ 예시 날씨예요. 실제와 다를 수 있어요.</p>
    </template>
  </div>
</template>
