<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { routesApi } from '@/api/routes';
import { useAuthStore } from '@/stores/auth';
import { MODES, modeOf } from '@/utils/plan';
import { estimateMinutes, fmtMinutes, toChoice } from '@/utils/route';
import { won } from '@/utils/format';
import { barSegments } from '@/utils/routeSteps';
import ExternalMapLinks from '@/components/common/ExternalMapLinks.vue';

// 구간 칩을 눌러 여는 "이동 방법" : 수단 탭(시간 비교) → 경로 후보 카드(단계·환승·요금) → 고르기 / 자동
// 마우스를 올린 후보는 preview(path) 로 알려 지도에 진하게 그린다
const props = defineProps({
  /** buildLegs() 의 구간 { from, to, km, mode, choice } */
  leg: { type: Object, required: true },
  fromName: { type: String, default: '' },
  toName: { type: String, default: '' },
  /** 장소 사이 구간에서 수단 바로 바꾸기 버튼 표시 여부 */
  allowLegMode: { type: Boolean, default: false },
  /** 이 구간의 현재 실제 이동 수단 (버튼 강조용) */
  currentLegMode: { type: String, default: '' },
});
const emit = defineEmits(['choose', 'auto', 'preview', 'close', 'leg-mode']);

const activeLegMode = computed(() => props.currentLegMode || props.leg.choice?.mode || props.leg.mode);
function selectTab(nextMode) {
  mode.value = nextMode;
  if (props.allowLegMode) emit('leg-mode', nextMode);
}

const auth = useAuthStore();
const SHOW = 3;
const MAX = 10;
const mode = ref(props.leg.choice?.mode || props.leg.mode);
const cache = ref({}); // mode → { options, live } | 'loading' | { error }
const sort = ref('time');
const filter = ref('ALL');
const more = ref(false);

async function load(m) {
  if (!auth.isLoggedIn) { cache.value = { ...cache.value, [m]: { guest: true } }; return; } // 비로그인은 서버에 묻지 않는다
  if (cache.value[m] && cache.value[m] !== 'error') return;
  cache.value = { ...cache.value, [m]: 'loading' };
  try {
    cache.value = { ...cache.value, [m]: await routesApi.options(props.leg.from, props.leg.to, m) };
  } catch (e) {
    cache.value = { ...cache.value, [m]: { error: e.message } };
  }
}
watch(mode, (m) => { more.value = false; filter.value = 'ALL'; load(m); });
watch(() => props.leg.choice?.mode || props.leg.mode, (m) => { if (m && m !== mode.value) mode.value = m; });
onMounted(() => load(mode.value));

const cur = computed(() => cache.value[mode.value]);
/** 탭에 보일 시간 : 불러온 탭은 가장 빠른 후보, 아니면 직선거리 추정 */
const tabTime = (m) => {
  const c = cache.value[m];
  if (c?.options?.length) return fmtMinutes(Math.min(...c.options.map((o) => o.minutes)));
  return `약 ${fmtMinutes(estimateMinutes(props.leg.km, m))}`;
};
const hasType = (o, t) => (o.steps || []).some((s) => s.type === t);
const list = computed(() => {
  let l = cur.value?.options ? [...cur.value.options] : [];
  if (mode.value === 'TRANSIT') {
    if (filter.value === 'SUBWAY') l = l.filter((o) => hasType(o, 'SUBWAY') && !hasType(o, 'BUS'));
    if (filter.value === 'BUS') l = l.filter((o) => hasType(o, 'BUS') && !hasType(o, 'SUBWAY'));
    const by = { time: (o) => o.minutes, transfer: (o) => (o.transfers ?? 0) * 1000 + o.minutes, walk: (o) => (o.walkMinutes ?? 0) * 1000 + o.minutes };
    l.sort((a, b) => by[sort.value](a) - by[sort.value](b));
  }
  return l.slice(0, more.value ? MAX : SHOW);
});
const total = computed(() => cur.value?.options?.length || 0);
const sameAsChoice = (o) => {
  const c = props.leg.choice;
  return !!c && c.mode === o.mode && c.minutes === o.minutes && c.meters === o.meters && (c.label === o.label);
};
const RIDE_EM = { SUBWAY: '🚇', BUS: '🚌', WALKING: '🚶' };
const stepText = (s) => {
  if (s.type === 'WALKING') return `🚶${fmtMinutes(s.minutes)}`;
  const span = s.from && s.to ? ` ${s.from}→${s.to}` : '';
  return `${RIDE_EM[s.type] || ''}${s.name || ''}${span}${s.stops ? ` (${s.stops}정거장)` : ''}`;
};
const meta = (o) => [
  fmtMinutes(o.minutes),
  o.transfers != null ? `환승 ${o.transfers}` : '',
  o.fare ? won(o.fare) : '',
  o.taxiFare ? `택시 약 ${won(o.taxiFare)}` : '',
  mode.value === 'TRANSIT' && o.walkMinutes != null ? `걷기 ${fmtMinutes(o.walkMinutes)}` : '',
  `${(o.meters / 1000).toFixed(1)}km`,
].filter(Boolean).join(' · ');

const extFrom = computed(() => (props.leg?.from ? { ...props.leg.from, title: props.fromName || props.leg.from.title || '출발' } : null));
const extTo = computed(() => (props.leg?.to ? { ...props.leg.to, title: props.toName || props.leg.to.title || '도착' } : null));

function pick(o) { emit('choose', toChoice(o, props.leg)); }

// 좁은 화면에서는 아래에서 올라오는 시트 : 사이드 시트 안에 있으면 지도 위로 못 올라가서 body 로 옮긴다
const MOBILE = '(max-width: 760px)';
const mq = typeof window !== 'undefined' && window.matchMedia ? window.matchMedia(MOBILE) : null;
const mobile = ref(!!mq?.matches);
const onMq = (e) => { mobile.value = e.matches; };
onMounted(() => mq?.addEventListener?.('change', onMq));
onBeforeUnmount(() => mq?.removeEventListener?.('change', onMq));
</script>

<template>
  <Teleport to="body" :disabled="!mobile">
  <div class="route-panel" :class="{ sheet: mobile }" role="dialog" aria-label="이동 방법 고르기" @click.stop>
    <div class="rp-head">
      <b>{{ fromName || '출발' }} → {{ toName || '도착' }}</b>
      <button class="x" type="button" aria-label="닫기" @click="emit('close')">✕</button>
    </div>
    <div class="rp-tabs" role="tablist" aria-label="이 구간 이동 수단">
      <button v-for="m in MODES" :key="m.id" type="button" role="tab" :aria-selected="mode === m.id"
              :class="{ on: mode === m.id, active: allowLegMode && activeLegMode === m.id }" @click="selectTab(m.id)">
        {{ m.em }} {{ m.name }} <small>{{ tabTime(m.id) }}</small>
      </button>
    </div>
    <div v-if="mode === 'TRANSIT' && total > 1" class="rp-tools">
      <span>정렬</span>
      <button v-for="s in [['time', '빠른 순'], ['transfer', '환승 적은 순'], ['walk', '덜 걷는 순']]" :key="s[0]" type="button" :class="{ on: sort === s[0] }" @click="sort = s[0]">{{ s[1] }}</button>
      <span style="margin-left:8px">필터</span>
      <button v-for="f in [['ALL', '전체'], ['SUBWAY', '지하철'], ['BUS', '버스']]" :key="f[0]" type="button" :class="{ on: filter === f[0] }" @click="filter = f[0]">{{ f[1] }}</button>
    </div>

    <p v-if="cur === 'loading'" class="muted rp-msg">경로를 찾는 중…</p>
    <p v-else-if="cur?.guest" class="muted rp-msg">로그인하면 볼 수 있어요</p>
    <p v-else-if="cur?.error" class="muted rp-msg">{{ cur.error }} <button type="button" class="linkish" @click="cache[mode] = null; load(mode)">다시 시도</button></p>
    <template v-else-if="cur">
      <p v-if="cur.live === false" class="muted rp-msg">길찾기 정보를 받지 못해 직선거리로 어림잡았어요.</p>
      <p v-else-if="!list.length" class="muted rp-msg">조건에 맞는 경로가 없어요.</p>
      <button v-for="(o, i) in list" :key="i" type="button" class="rp-opt" :class="{ on: sameAsChoice(o), est: o.estimated }"
              @mouseenter="emit('preview', o.path)" @mouseleave="emit('preview', null)" @focus="emit('preview', o.path)" @blur="emit('preview', null)"
              @click="pick(o)">
        <span class="rp-top">
          <b>{{ o.estimated ? '약 ' : '' }}{{ meta(o) }}</b>
          <span class="rp-label">{{ sameAsChoice(o) ? '✔ 선택됨' : o.label }}</span>
        </span>
        <span v-if="barSegments(o).length" class="journey-bar" :title="o.steps.map(stepText).join(' ─ ')">
          <i v-for="(sg, k) in barSegments(o)" :key="k" :class="{ walk: sg.walk }" :style="{ width: `${sg.pct}%`, '--c': sg.color }"><span>{{ sg.label }}</span></i>
        </span>
        <span v-if="o.steps?.length && o.mode === 'TRANSIT'" class="rp-steps">{{ o.steps.filter((st) => st.type !== 'WALKING').map(stepText).join(' ─ ') }}</span>
      </button>
      <button v-if="!more && total > SHOW && (mode !== 'TRANSIT' || filter === 'ALL')" type="button" class="linkish rp-more" @click="more = true">
        경로 {{ Math.min(total, MAX) - SHOW }}개 더 보기 ▾
      </button>
    </template>

    <div class="rp-foot">
      <button type="button" class="btn btn-sm" :class="{ 'btn-yellow': !leg.choice }" @click="emit('auto')">
        {{ leg.choice ? '자동으로 돌리기 (가장 빠른 경로)' : '✔ 자동 (가장 빠른 경로)' }}
      </button>
      <ExternalMapLinks v-if="extTo" :to="extTo" :from="extFrom" :mode="mode" label="외부 길찾기" compact />
    </div>
  </div>
  </Teleport>
</template>
