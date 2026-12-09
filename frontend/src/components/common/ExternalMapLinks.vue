<script setup>
import { computed } from 'vue';
import { buildDirectionLinks } from '@/utils/externalMap';

// 외부 지도 길찾기 링크 모음 (카카오맵 · 네이버지도 · 구글지도)
const props = defineProps({
  to: { type: Object, required: true },
  from: { type: Object, default: null },
  mode: { type: String, default: '' },
  label: { type: String, default: '길찾기' },
  compact: { type: Boolean, default: false },
});

const links = computed(() => buildDirectionLinks(props.to, props.from, props.mode));
</script>

<template>
  <span v-if="links.length" class="ext-map-links" :class="{ compact }" @click.stop>
    <span v-if="label" class="ext-map-label">{{ label }}</span>
    <a v-for="l in links" :key="l.id"
       :class="compact ? 'ext-map-chip' : 'btn btn-sm ext-map-btn'"
       :href="l.href" target="_blank" rel="noopener noreferrer"
       :title="`${l.label}에서 길찾기 열기`"
       @click.stop>
      {{ compact ? l.short : l.label }} ↗
    </a>
  </span>
</template>

<style scoped>
.ext-map-links { display: inline-flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.ext-map-label { font-size: 12px; font-weight: 700; color: var(--muted); }
.ext-map-links.compact { gap: 4px; }
.ext-map-chip {
  display: inline-flex; align-items: center; padding: 2px 7px; border-radius: 999px;
  border: 1px solid rgba(43, 33, 24, .22); background: var(--white); color: var(--ink);
  font-size: 11px; font-weight: 700; text-decoration: none; line-height: 1.4;
}
.ext-map-chip:hover { background: var(--yellow); border-color: var(--ink); }
</style>
