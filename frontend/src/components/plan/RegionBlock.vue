<script setup>
import { computed, ref } from 'vue';
import { useAuthStore } from '@/stores/auth';
import { useSortable } from '@/composables/useSortable';
import { dayColor } from '@/utils/constants';
import { MODES, PLACE_KINDS, blockKey, dayKm, isCustom, kakaoPlaceUrl, modeOf } from '@/utils/plan';
import { fmtMinutes, routeStepLines, routeSummary } from '@/utils/route';
import RouteOptionsPanel from './RouteOptionsPanel.vue';
import StopParking from './StopParking.vue';
import ExternalMapLinks from '@/components/common/ExternalMapLinks.vue';
import { isCarArrival } from '@/utils/parking';
import { needsCoords, transitLine, transitStaleReason } from '@/utils/transit';
import { won } from '@/utils/format';
import { fmtClock, fmtHm, parseHm, stayOf } from '@/utils/schedule';
import { checkHoursWarning } from '@/utils/hours';

// 지역 블록 한 칸 : (앞 블록과 지역이 다르면) 연결 카드 + 블록 머리(지역·이동 수단·순서 최적화) + 장소 목록(사이사이 구간 칩)
const props = defineProps({
  d: { type: Number, required: true },
  b: { type: Number, required: true },
  block: { type: Object, required: true },
  /** prevBlock() 결과 { prev, same } */
  link: { type: Object, required: true },
  defaultMode: { type: String, default: 'TRANSIT' },
  active: { type: Boolean, default: false },
  /** Day 안 번호를 이어서 매기기 위한 시작 번호 */
  start: { type: Number, default: 1 },
  /** 도착 장소 uid → { leg, res } (구간 칩) */
  legs: { type: Object, default: () => ({}) },
  optimizing: { type: Boolean, default: false },
  /** 이 블록으로 오는 교통편 (연결 카드) */
  transit: { type: Object, default: null },
  /** 이 블록 Day 의 날짜 "YYYY-MM-DD" (교통편 날짜 확인) */
  date: { type: String, default: '' },
  /** 읽기 전용 (계획 보기 화면) */
  readonly: { type: Boolean, default: false },
  dayLabels: { type: Array, default: () => [] },
  /** 역까지 가는 길 { in, out } 각각 { leg, res } */
  access: { type: Object, default: () => ({}) },
  /** 장소 uid → 일정 { arrive, depart, stay, wait, late, night, fixed } */
  times: { type: Object, default: () => ({}) },
  /** 이 블록 일정 { start, end, leaveBy, dep, arr, until, slack, miss, transitMinutes, estimated } */
  sched: { type: Object, default: () => ({}) },
  /** 귀가 가짜 블록 (plan.withEndpoints) : 연결 카드와 도착 줄만 */
  endpoint: { type: Boolean, default: false },
  /** 관광지 번호 → 영업시간·휴무일·브레이크타임 캐시 (F4·D6) */
  hoursByNo: { type: Object, default: () => ({}) },
});
const emit = defineEmits(['moved', 'move-day', 'remove', 'update', 'activate', 'mode', 'leg-mode', 'pin', 'optimize', 'transit', 'relocate', 'choose', 'preview', 'parking-loaded', 'focus-parking']);

const guest = !useAuthStore().isLoggedIn; // 비로그인은 순서 최적화(서버 길찾기)를 쓸 수 없다
const listEl = ref(null);
const openUid = ref(null);

// 장소는 같은 지역 블록 사이에서만 옮길 수 있다 (data-key 비교). 구간 칩은 끌 수 없다
useSortable(listEl, {
  group: { name: 'stops', put: (to, from) => to.el.dataset.key === from.el.dataset.key },
  draggable: '.stop',
  onMoved: ({ fromEl, toEl, oldIndex, newIndex }) => emit('moved', {
    fromDay: Number(fromEl.dataset.d), fromBlock: Number(fromEl.dataset.b),
    toDay: Number(toEl.dataset.d), toBlock: Number(toEl.dataset.b), oldIndex, newIndex,
  }),
});

const toggle = (uid) => { openUid.value = openUid.value === uid ? null : uid; };
/**
 * 장소 카드 클릭 : 접혀 있으면 카드 어디를 눌러도 펼치고, 펼쳐져 있으면 위쪽 헤더(번호·사진·이름·시간 줄)를 눌러야 접는다.
 * 펼친 세부 설정 칸(입력칸) 안의 클릭은 무시 — 입력하다 접히지 않게
 */
function onStopClick(e, uid) {
  if (e.target.closest('.stop-detail, .stop-parking')) return;
  toggle(uid);
}
// 장소 값은 직접 바꾸지 않고 'update'(장소 uid, 바꿀 필드) 로 올린다 → 편집기가 UPDATE_ITEM op 로 적용
const onCost = (it, v) => emit('update', it.uid, { cost: v === '' ? null : Math.max(0, Number(v)) });
const onField = (it, f, v) => emit('update', it.uid, { [f]: v || null });
/** 직접 고른 위치 이름 고치기 (비우면 되돌림) */
function onPlaceName(it, el) {
  const v = el.value.trim().slice(0, 100);
  if (!v) { el.value = it.place.name; return; }
  if (v !== it.place.name) emit('update', it.uid, { placeName: v });
}
/** 체류 시간 "시:분" 입력 (Enter·칸 나가기) — 비우면 유형별 기본값, 못 읽으면 원래 값으로 되돌린다 */
function onStay(it, el) {
  const v = el.value.trim();
  if (v === '') { emit('update', it.uid, { stayMinutes: null }); return; }
  const m = parseHm(v);
  if (m == null) { el.value = it.stayMinutes != null ? fmtHm(it.stayMinutes) : ''; return; }
  emit('update', it.uid, { stayMinutes: m });
  el.value = fmtHm(m);
}
const isLastOfDay = (i) => i === props.block.items.length - 1; // 블록 마지막이면 그날 마지막일 수 있다 (숙소 기본 0분 안내용)

/** 장소 한 줄 시간 : "10:20 도착 · 1시간 30분" + 고정·기다림·늦음·숙박 */
function timeText(it) {
  const t = props.times[it.uid];
  if (!t) return it.visitTime || '시간 미정';
  const parts = [`${t.fixed ? '🔒' : ''}${fmtClock(t.arrive)} 도착`];
  parts.push(t.night ? '숙박' : t.stay ? fmtMinutes(t.stay) : '잠깐');
  if (t.wait) parts.push(`${fmtMinutes(t.wait)} 기다림`);
  if (t.late) parts.push(`⚠ ${fmtMinutes(t.late)} 늦음`);
  return parts.join(' · ');
}
const accessText = (v, from, to) => `↳ ${from} → ${to} · ${modeOf(v.res.mode).em} ${v.res.estimated ? '약 ' : ''}${fmtMinutes(v.res.minutes)}`;
/** 연결 카드 이름 : 출발지·귀가지 가짜 블록이면 🏠 위치 이름 */
const blockLabel = (blk) => (blk?.endpoint ? `🏠 ${blk.items[0]?.title || blk.name}` : blk?.name || '');
const lastTitle = computed(() => props.link.prev?.items[props.link.prev.items.length - 1]?.title || props.link.prev?.name || '');
/** 블록 시간 : "⏱ 10:30–15:10" */
const blockTime = computed(() => (props.sched.start != null && props.block.items.length
  ? `⏱ ${fmtClock(props.sched.start)}–${fmtClock(props.sched.end)}` : ''));
const inherited = () => modeOf(props.defaultMode);
const staleReason = computed(() => transitStaleReason(props.transit, props.link.prev, props.block, props.date));
const stale = computed(() => !!staleReason.value);
const transitMeta = computed(() => {
  const t = props.transit;
  if (!t) {
    const g = props.sched.transitMinutes;
    return g ? `＋ 이동 수단 고르기 · 자동차로 약 ${fmtMinutes(g)}(추정)` : '＋ 이동 수단 고르기';
  }
  if (staleReason.value === 'region') return '⚠ 블록 순서가 바뀌었어요 — 다시 선택 필요';
  if (staleReason.value === 'date') return `⚠ ${String(t.depTime).slice(5, 10).replace('-', '/')} 편이라 이 날짜와 맞지 않아요 — 다시 선택 필요`;
  return [t.minutes != null ? fmtMinutes(t.minutes) : '', t.fare ? won(t.fare) : ''].filter(Boolean).join(' · ') || '시간 미정';
});

/** 블록 안 이동 시간 합 (분) · 추정 포함 여부 */
const total = computed(() => {
  const vals = Object.values(props.legs);
  return { min: vals.reduce((a, v) => a + v.res.minutes, 0), estimated: vals.some((v) => v.res.estimated), n: vals.length };
});
const legText = (v) => {
  const m = modeOf(v.res.mode);
  const fare = v.res.fare ? ` · ${won(v.res.fare)}` : '';
  // 단계가 있는 고른 경로(대중교통)는 아래 줄(legSteps)에 하나씩 나눠 쓰고 첫 줄엔 시간·거리·요금만
  if (legSteps(v).length) return `${m.em} ${fmtMinutes(v.res.minutes)} · ${(v.res.meters / 1000).toFixed(1)}km${fare}`;
  const how = v.res.chosen ? routeSummary(v.res) : '';
  // 고른 대중교통 경로는 요약에 이미 🚇·🚌 가 있어 수단 이모지를 다시 붙이지 않는다
  const head = how ? `${how.startsWith('🚇') || how.startsWith('🚌') ? how : `${m.em} ${how}`} ·` : m.em;
  return `${head} ${v.res.estimated ? '약 ' : ''}${fmtMinutes(v.res.minutes)} · ${(v.res.meters / 1000).toFixed(1)}km${fare}`;
};
/** 고른 경로의 단계 줄 (걷기 · 지하철 · 버스 …) */
const legSteps = (v) => (v.res.chosen ? routeStepLines(v.res) : []);
const legTitle = (v) => (v.res.chosen ? '직접 고른 경로예요' : v.res.estimated ? '직선거리로 추정한 값이에요' : '자동 : 가장 빠른 경로예요')
  + ' · 눌러서 이동 방법을 보고 고를 수 있어요';

/** 펼친 "이동 방법" 패널 : { kind: 'inner', i } | { kind: 'in' } | { kind: 'out' } | null */
const panel = ref(null);
const isOpen = (kind, i) => panel.value?.kind === kind && (kind !== 'inner' || panel.value.i === i);
function togglePanel(kind, i) {
  panel.value = isOpen(kind, i) ? null : { kind, i };
  if (!panel.value) emit('preview', null);
}
function choose(choice) {
  emit('choose', props.d, props.b, panel.value, choice);
  emit('preview', null);
  panel.value = null;
}
/** 구간 메뉴의 "이 구간은 [자동차/대중교통/도보]" — 블록 기본 수단과 같으면 상속(null)으로 저장 */
function onLegMode(i, nextMode) {
  const it = props.block.items[i];
  const baseMode = props.block.mode || props.defaultMode || 'TRANSIT';
  const curLeg = it ? props.legs[it.uid]?.leg : null;
  const overridesAutoWalk = curLeg?.auto && curLeg.mode === 'WALK' && nextMode === baseMode && baseMode !== 'WALK';
  emit('leg-mode', props.d, props.b, i, nextMode === baseMode && !overridesAutoWalk ? null : nextMode);
}
const isCarStop = (it, i) => isCarArrival(it, i, {
  legs: props.legs,
  access: props.access,
  link: props.link,
  transit: props.transit,
  blockMode: props.block.mode,
  defaultMode: props.defaultMode,
});
const stopStay = (it, i) => props.times[it.uid]?.stay ?? stayOf(it, isLastOfDay(i));
const hoursInfo = (it) => (it?.attractionNo ? props.hoursByNo?.[it.attractionNo] || null : null);
const hoursWarn = (it) => checkHoursWarning(hoursInfo(it), props.date, props.times[it.uid]);
</script>

<template>
  <div class="region-block" :class="{ active, 'endpoint-block': endpoint }" :data-b-uid="block.uid" :style="{ '--c': dayColor(d) }"
       @click="endpoint || emit('activate', d, b)">
    <!-- 바깥은 div, 안쪽 버튼들은 형제로 둔다 (버튼 안에 버튼을 넣지 않기) -->
    <div v-if="link.prev && !link.same" class="region-link" :class="{ stale, empty: !transit }">
      <button type="button" class="region-link-main" :title="`${blockLabel(link.prev)} → ${blockLabel(block)} 이동 수단`" @click.stop="emit('transit', d, b)">
        <span>{{ transit ? transitLine(transit) : `🧭 ${blockLabel(link.prev)} → ${blockLabel(block)}` }}</span>
        <small>{{ transitMeta }}</small>
      </button>
      <template v-if="transit && !stale">
        <small v-if="sched.overnight" class="access">🌙 전날 밤 출발편 — 전날 일정에 출발 시각이 반영돼요</small>
        <button v-if="access.in" type="button" class="access pickable" title="눌러서 이동 방법 고르기"
                @click.stop="togglePanel('in')">
          {{ accessText(access.in, lastTitle, transit.fromName) }}{{ access.in.res.chosen && routeSummary(access.in.res) ? ` (${routeSummary(access.in.res)})` : '' }}{{ sched.leaveBy != null ? ` · ${fmtClock(sched.leaveBy)}까지 출발` : '' }} ▾
        </button>
        <small v-else-if="sched.leaveBy != null" class="access">↳ {{ fmtClock(sched.leaveBy) }}까지 {{ transit.fromName || '출발지' }}로 출발</small>
        <small v-if="sched.miss" class="access warn">⚠ 앞 일정이 길어 {{ fmtMinutes(sched.miss) }} 늦어요 — 체류 시간을 줄이거나 다른 편을 골라 주세요</small>
        <button v-if="access.out" type="button" class="access pickable" title="눌러서 이동 방법 고르기"
                @click.stop="togglePanel('out')">
          {{ accessText(access.out, transit.toName, block.items[0]?.title || block.name) }}{{ access.out.res.chosen && routeSummary(access.out.res) ? ` (${routeSummary(access.out.res)})` : '' }} ▾</button>
        <button v-if="!readonly && needsCoords(transit)" type="button" class="relocate"
                @click.stop="emit('relocate', d, b)">
          📍 {{ transit.fromLat == null ? transit.fromName : transit.toName }} 위치를 못 찾아 가는 시간이 빠졌어요 · 다시 찾기
        </button>
      </template>
    </div>
    <RouteOptionsPanel v-if="access.in && isOpen('in')" :leg="access.in.leg" :from-name="lastTitle" :to-name="transit?.fromName"
                       @choose="choose" @auto="choose(null)" @preview="(p) => emit('preview', p)" @close="togglePanel('in')" />
    <RouteOptionsPanel v-if="access.out && isOpen('out')" :leg="access.out.leg" :from-name="transit?.toName" :to-name="block.items[0]?.title"
                       @choose="choose" @auto="choose(null)" @preview="(p) => emit('preview', p)" @close="togglePanel('out')" />
    <p v-if="endpoint" class="endpoint-stop" :title="block.items[0]?.place?.addr || ''">
      <span class="ep-ic" aria-hidden="true">🏁</span>
      <b>{{ block.items[0]?.title }}</b> 도착<small v-if="times[block.items[0]?.uid]"> · {{ fmtClock(times[block.items[0].uid].arrive) }}</small>
    </p>
    <template v-else>
    <div class="block-head" title="잡고 끌어서 블록째 옮기기">
      <span class="grip" aria-hidden="true">⠿</span>
      <b>📍 {{ block.name }}<small v-if="b === 0 && link.same"> (이어서)</small></b>
      <small class="meta" title="블록 머리의 km 는 장소 사이 직선거리 합계이고, 아래 구간 칩은 도로·경로 기준 거리예요">
        <b v-if="blockTime" class="block-time">{{ blockTime }}</b>
        {{ block.items.length }}곳{{ block.items.length > 1 ? ` · 직선 ${dayKm(block.items).toFixed(1)}km` : '' }}{{ total.n ? ` · ${total.estimated ? '약 ' : ''}${fmtMinutes(total.min)}` : '' }}
      </small>
      <select :name="'region-mode-' + block.uid" class="mode-select" :value="block.mode || ''" aria-label="이 지역 이동 수단"
              @click.stop @change="emit('mode', d, b, $event.target.value || null)">
        <option value="">{{ inherited().em }} 기본({{ inherited().name }})</option>
        <option v-for="m in MODES" :key="m.id" :value="m.id">{{ m.em }} {{ m.name }}</option>
      </select>
      <select v-if="!readonly && dayLabels.length > 1" class="mode-select" aria-label="다른 날로 이동" value=""
              @click.stop @change="emit('move-day', Number($event.target.value)); $event.target.value = ''">
        <option value="" disabled>다른 날로 이동</option>
        <template v-for="(label, index) in dayLabels" :key="index">
          <option v-if="index !== d" :value="index">Day {{ index + 1 }} · {{ label }}</option>
        </template>
      </select>
      <button v-if="block.items.length > 2" class="btn btn-sm opt-btn" type="button" :disabled="optimizing || guest"
              :title="guest ? '로그인하면 볼 수 있어요' : '첫 장소·📌·숙소는 제자리, 방문 시각이 있는 곳은 시각 순서를 지켜요'" @click.stop="emit('optimize', d, b)">
        {{ optimizing ? '계산 중…' : '✨ 순서 최적화' }}
      </button>
    </div>
    <p v-if="sched.until != null" class="block-until" :class="{ warn: sched.slack < 0 }">
      {{ sched.slack < 0 ? `⚠ 다음 교통편까지 ${fmtMinutes(-sched.slack)} 모자라요` : `다음 교통편 전까지 ${fmtClock(sched.until)}에 떠나면 돼요 · 여유 ${fmtMinutes(sched.slack)}` }}
    </p>
    <div ref="listEl" class="stops" :data-d="d" :data-b="b" :data-key="blockKey(block)">
      <template v-for="(it, i) in block.items" :key="it.uid">
        <button v-if="legs[it.uid]" type="button" class="leg" :class="{ est: legs[it.uid].res.estimated, chosen: legs[it.uid].res.chosen, open: isOpen('inner', i) }"
                :title="legTitle(legs[it.uid])" :aria-expanded="isOpen('inner', i)" @click.stop="togglePanel('inner', i)">
          <span class="leg-text">
            <span>{{ legText(legs[it.uid]) }}</span>
            <span v-for="(line, k) in legSteps(legs[it.uid])" :key="k" class="leg-step">{{ line }}</span>
          </span>
          <small>{{ isOpen('inner', i) ? '▴' : '이동 방법 ▾' }}</small>
        </button>
        <RouteOptionsPanel v-if="legs[it.uid] && isOpen('inner', i)" :leg="legs[it.uid].leg"
                           :from-name="legs[it.uid].leg.from.title" :to-name="it.title"
                           :allow-leg-mode="!readonly" :current-leg-mode="legs[it.uid].res.mode"
                           @leg-mode="(m) => onLegMode(i, m)"
                           @choose="choose" @auto="choose(null)" @preview="(p) => emit('preview', p)" @close="togglePanel('inner', i)" />
        <div class="stop" :class="{ open: openUid === it.uid }" :style="{ '--c': dayColor(d) }"
             :title="openUid === it.uid ? '위쪽을 눌러 접기' : '눌러서 도착 고정·체류 시간·비용·메모'" @click="onStopClick($event, it.uid)">
          <span class="n">{{ start + i }}</span>
          <img v-if="it.firstImage1" :src="it.firstImage1" alt="" @error="$event.target.style.visibility = 'hidden'">
          <span v-else-if="isCustom(it)" class="stop-kind" :title="PLACE_KINDS[it.place.kind]?.name">{{ PLACE_KINDS[it.place.kind]?.em || '📍' }}</span>
          <img v-else alt="" style="visibility:hidden">
          <div>
            <b>{{ it.title }}<em v-if="isCustom(it)" class="custom-badge" title="관광지가 아닌 직접 고른 위치">직접</em></b>
            <small :class="{ warn: times[it.uid]?.late }">{{ timeText(it) }}{{ it.cost ? ' · ' + won(it.cost) : '' }}</small>
            <small v-if="hoursWarn(it).closedWarning" class="hours-warn" :title="hoursWarn(it).restDate || '휴무일 안내'">
              ⚠ {{ hoursWarn(it).closedWarning }}<template v-if="hoursWarn(it).restDate"> ({{ hoursWarn(it).restDate }})</template>
            </small>
            <small v-if="hoursWarn(it).breakWarning" class="hours-warn break" :title="hoursWarn(it).openHours || '브레이크타임 안내'">
              ⏰ {{ hoursWarn(it).breakWarning }}
            </small>
          </div>
          <div class="stop-acts">
            <button class="more" :class="{ on: openUid === it.uid }" type="button" :aria-expanded="openUid === it.uid"
                    :title="openUid === it.uid ? '세부 설정 접기' : '세부 설정 (도착 고정·체류 시간·비용·메모)'"
                    :aria-label="openUid === it.uid ? '세부 설정 접기' : '세부 설정 펼치기'" @click.stop="toggle(it.uid)">{{ openUid === it.uid ? '▴' : '▾' }}</button>
            <button class="pin" :class="{ on: it.pinned || i === 0 }" type="button" :disabled="i === 0"
                    :title="i === 0 ? '블록 최적화 때 첫 장소는 늘 제자리 (Day 최적화는 도착역·앞 블록을 알면 옮길 수 있어요)' : it.pinned ? '고정 풀기' : '최적화 때 제자리 고정'"
                    :aria-label="it.pinned ? '고정 풀기' : '제자리 고정'" @click.stop="emit('pin', d, b, i)">📌</button>
            <button class="x" type="button" title="빼기" aria-label="빼기" @click.stop="emit('remove', d, b, i)">✕</button>
          </div>
          <StopParking v-if="!readonly && isCarStop(it, i)" :item="it" :stay="stopStay(it, i)"
                       @loaded="(e) => emit('parking-loaded', e)" @focus-parking="(e) => emit('focus-parking', e)" />
          <div class="stop-detail" :class="{ hidden: openUid !== it.uid }" @keydown.esc.stop="openUid = null">
            <template v-if="isCustom(it)">
              <label class="place-name">이름<input :name="'place-name-' + it.uid" type="text" maxlength="100" :value="it.place.name" aria-label="위치 이름"
                                                  @change="onPlaceName(it, $event.target)" @keydown.enter.prevent="$event.target.blur()"></label>
              <small class="place-addr">{{ it.place.addr || '주소 없음' }}
                <a v-if="kakaoPlaceUrl(it)" :href="kakaoPlaceUrl(it)" target="_blank" rel="noopener noreferrer" @click.stop>카카오맵에서 보기 ↗</a></small>
            </template>
            <label>도착 고정<input :name="'visit-time-' + it.uid" type="time" :value="it.visitTime || ''" aria-label="도착 시각 고정 (비우면 자동)" @input="onField(it, 'visitTime', $event.target.value)"></label>
            <label title="구경·식사·쉬는 시간까지 이곳에서 보내는 시간 · 시:분 (예 1:30), 숫자만 쓰면 분 · 비우면 유형별 기본값">체류 시간
              <input :name="'stay-' + it.uid" type="text" inputmode="numeric" maxlength="5" :value="it.stayMinutes != null ? fmtHm(it.stayMinutes) : ''"
                     :placeholder="`기본 ${fmtHm(stayOf({ ...it, stayMinutes: null }, isLastOfDay(i)))}`" aria-label="체류 시간 (시:분)"
                     @change="onStay(it, $event.target)" @keydown.enter.prevent="$event.target.blur()"></label>
            <label>1인 비용<input :name="'cost-' + it.uid" type="number" min="0" step="1000" :value="it.cost ?? ''" placeholder="0" aria-label="1인 비용" @input="onCost(it, $event.target.value)"></label>
            <input :name="'memo-' + it.uid" class="memo" maxlength="300" :value="it.memo || ''" placeholder="메모" aria-label="메모" @input="onField(it, 'memo', $event.target.value)">
            <div v-if="hoursInfo(it)?.available" class="stop-hours">
              <small v-if="hoursInfo(it).openHours">🕒 {{ hoursInfo(it).openHours }}</small>
              <small v-if="hoursInfo(it).restDate">🗓 휴무 · {{ hoursInfo(it).restDate }}</small>
              <small v-if="hoursInfo(it).breakTime && !(hoursInfo(it).openHours || '').includes(hoursInfo(it).breakTime)">☕ 브레이크타임 · {{ hoursInfo(it).breakTime }}</small>
            </div>
            <div class="stop-directions">
              <ExternalMapLinks :to="it" :from="i > 0 ? block.items[i - 1] : null" :mode="legs[it.uid]?.res?.mode || block.mode || defaultMode" label="🧭 길찾기" compact />
            </div>
            <button class="detail-close" type="button" title="접기 (Esc)" @click.stop="openUid = null">▴ 접기</button>
          </div>
        </div>
      </template>
    </div>
    </template>
  </div>
</template>
