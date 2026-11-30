<script setup>
import { computed } from 'vue';

// 일정 초안 카드 : 모든 문구는 텍스트 바인딩, 링크는 새 탭
const props = defineProps({ draft: { type: Object, required: true } });

const avoids = computed(() => (props.draft.issues || []).filter((i) => i.kind === 'AVOID'));
const recommends = computed(() => (props.draft.issues || []).filter((i) => i.kind === 'RECOMMEND'));
const period = computed(() => {
  const { startDate, endDate } = props.draft;
  if (!startDate) return '';
  return endDate && endDate !== startDate ? `${startDate} ~ ${endDate}` : startDate;
});
const safeLink = (u) => (typeof u === 'string' && /^https?:\/\//i.test(u) ? u : '');
const md = (d) => (d ? String(d).slice(5).replace('-', '/') : '');
</script>

<template>
  <section class="ai-draft" aria-label="일정 초안">
    <header class="ai-draft-head">
      <h2 class="ai-h">{{ draft.title || '일정 초안' }}</h2>
      <span v-if="draft.mode === 'SIMPLE'" class="tag">간단 모드로 만들었어요</span>
    </header>
    <p v-if="period || draft.people" class="muted">{{ period }}<template v-if="draft.people"> · {{ draft.people }}명</template></p>

    <ul v-if="draft.assumptions && draft.assumptions.length" class="ai-assume">
      <li v-for="(a, i) in draft.assumptions" :key="i">가정: {{ a }}</li>
    </ul>

    <ul v-if="avoids.length || recommends.length" class="ai-issues">
      <li v-for="(it, i) in avoids" :key="'a' + i" class="ai-issue avoid">
        <b>⚠ 피하기: {{ it.target }}</b> <span>{{ it.reason }}</span>
        <a v-if="it.source && safeLink(it.source.link)" :href="safeLink(it.source.link)" target="_blank" rel="noopener noreferrer">[{{ it.source.title || '기사' }}]</a>
      </li>
      <li v-for="(it, i) in recommends" :key="'r' + i" class="ai-issue recommend">
        <b>★ 추천: {{ it.target }}</b> <span>{{ it.reason }}</span>
        <a v-if="it.source && safeLink(it.source.link)" :href="safeLink(it.source.link)" target="_blank" rel="noopener noreferrer">[{{ it.source.title || '기사' }}]</a>
      </li>
    </ul>

    <div v-for="day in draft.days || []" :key="day.dayNo" class="ai-day">
      <h3 class="ai-day-h">
        {{ day.dayNo }}일차 <span class="muted">{{ md(day.date) }}</span>
        <span v-if="day.weather && day.weather.summary" class="ai-weather">{{ day.weather.icon }} {{ day.weather.summary }}</span>
      </h3>
      <ol class="ai-items">
        <li v-for="item in day.items || []" :key="item.seq" class="ai-item">
          <span class="ai-time">{{ item.time }}</span>
          <div>
            <a :href="`/attractions/${item.attractionNo}`" target="_blank" rel="noopener noreferrer"><b>{{ item.name }}</b></a>
            <span v-if="item.stayMin" class="muted"> · {{ item.stayMin }}분</span>
            <p v-if="item.reason" class="ai-reason">{{ item.reason }}</p>
            <p v-if="item.indoorAlt" class="ai-alt muted">
              비 오면 대신 <a :href="`/attractions/${item.indoorAlt.attractionNo}`" target="_blank" rel="noopener noreferrer">{{ item.indoorAlt.name }}</a>
            </p>
          </div>
        </li>
      </ol>
    </div>

    <ul v-if="draft.warnings && draft.warnings.length" class="ai-warn">
      <li v-for="(w, i) in draft.warnings" :key="i">{{ w }}</li>
    </ul>

    <div class="ai-draft-foot">
      <button type="button" class="btn" disabled>여행 계획으로 저장</button>
      <span class="muted">곧 열려요</span>
    </div>
  </section>
</template>
