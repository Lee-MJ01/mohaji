<script setup>
import { computed } from 'vue';
import { fmtMinutes } from '@/utils/route';
import { barSegments, optionMeta, timelineRows } from '@/utils/routeSteps';

// 길찾기 결과 카드 목록 (카카오맵·네이버지도 길찾기처럼)
// 카드마다 : 걸리는 시간 · 환승/도보/요금 · 수단 색 막대 / 고른 카드는 세로 노선도(출발 → 타는 곳 → 내리는 곳 → 도착)까지 펼친다
// 후보가 많으면 목록 안에서 스크롤
const props = defineProps({
  options: { type: Array, required: true },
  modelValue: { type: Number, default: 0 },
  fromName: { type: String, default: '' },
  toName: { type: String, default: '' },
});
const emit = defineEmits(['update:modelValue']);

const cards = computed(() => props.options.map((o, i) => ({
  o, i, meta: optionMeta(o), bar: barSegments(o), rows: i === props.modelValue ? timelineRows(o, props.fromName, props.toName) : [],
})));
</script>

<template>
  <div class="journey" role="radiogroup" aria-label="경로 후보">
    <div v-for="c in cards" :key="c.i" class="journey-card" :class="{ on: c.i === modelValue }">
      <button type="button" class="journey-head" role="radio" :aria-checked="c.i === modelValue" @click="emit('update:modelValue', c.i)">
        <span class="journey-top">
          <b class="journey-time">{{ c.o.estimated ? '약 ' : '' }}{{ fmtMinutes(c.o.minutes) }}</b>
          <span class="journey-label">{{ c.o.label }}</span>
          <small class="journey-meta">{{ c.meta.join(' · ') }}</small>
        </span>
        <span v-if="c.bar.length" class="journey-bar" aria-hidden="true">
          <i v-for="(s, k) in c.bar" :key="k" :class="{ walk: s.walk }" :style="{ width: `${s.pct}%`, '--c': s.color }" :title="s.title">
            <span>{{ s.label }}</span>
          </i>
        </span>
      </button>

      <ol v-if="c.i === modelValue && c.rows.length > 2" class="journey-line" aria-label="가는 방법">
        <li v-for="(r, k) in c.rows" :key="k" :class="`jl-${r.kind}`" :style="r.color ? { '--c': r.color } : null">
          <template v-if="r.kind === 'node'">
            <span class="jl-dot" :class="{ end: r.end }" />
            <span class="jl-name">{{ r.name }}</span>
            <small class="jl-sub">{{ r.sub }}</small>
          </template>
          <template v-else-if="r.kind === 'ride'">
            <span class="jl-rail" />
            <span class="jl-badge">{{ r.em }} {{ r.badge }}</span>
            <small class="jl-info">{{ r.info }}</small>
            <small v-if="r.all" class="jl-all">{{ r.all }} 중 하나</small>
          </template>
          <template v-else-if="r.kind === 'road'">
            <span class="jl-rail" />
            <span class="jl-roadname">🛣 {{ r.name }}</span>
            <small class="jl-info">{{ r.info }}</small>
          </template>
          <template v-else>
            <span class="jl-rail walk" />
            <small class="jl-info">🚶 {{ r.info }}</small>
          </template>
        </li>
      </ol>
      <p v-else-if="c.i === modelValue && c.o.mode === 'CAR'" class="journey-empty muted">지나는 큰 도로 정보가 없어요 (가까운 거리)</p>
    </div>
  </div>
</template>
