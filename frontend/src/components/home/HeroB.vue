<script setup>
import { computed, onMounted, ref } from 'vue';
import { regionsApi } from '@/api/regions';
import { toMarqueeLabels, useStartPlan } from '@/composables/useStartPlan';
import startTasteImg from '@/assets/home/start-taste.webp';
import startAiImg from '@/assets/home/start-ai.webp';
import startRoomImg from '@/assets/home/start-room.webp';

const props = defineProps({
  sidos: { type: Array, default: null },
});

const START_CARDS = [
  {
    key: 'taste',
    to: '/taste',
    emoji: '🎮',
    title: '취향 게임',
    desc: '12문제 밸런스 게임, 1분이면 끝나요',
    cls: 'card-1',
    img: startTasteImg,
  },
  {
    key: 'ai',
    to: '/ai?mode=form',
    emoji: '💬',
    title: 'AI에게 묻기',
    desc: '지역·기간 고르면 코스를 짜 줘요',
    cls: 'card-2',
    img: startAiImg,
  },
  {
    key: 'rooms',
    to: '/rooms',
    emoji: '🤝',
    title: '친구와 여행방',
    desc: '장소 찜·투표·공동 편집까지 한 방에',
    cls: 'card-3',
    img: startRoomImg,
  },
];

const { sido, start, end, startPlan } = useStartPlan();
const ownSidos = ref([]);
const marqueePaused = ref(false);

const sidoList = computed(() => (props.sidos !== null ? props.sidos : ownSidos.value));
const marqueeItems = computed(() => toMarqueeLabels(sidoList.value));

onMounted(() => {
  if (props.sidos === null) {
    regionsApi.sidos().then((s) => { ownSidos.value = s || []; }).catch(() => {});
  }
});
</script>

<template>
  <div class="hero-b-wrap">
    <section class="hero">
      <div class="wrap hero-grid">
        <div class="hero-copy">
          <span class="stamp">✈ 지역과 날짜만 고르면 시작</span>
          <h1>어디로<br><span class="mark">떠나</span> 볼까요? <span class="wave" aria-hidden="true">👋</span></h1>
          <p class="lead">
            지역과 날짜만 고르면 여행 계획 만들기가 바로 시작돼요.
            <span class="hand">지역은 나중에 골라도 돼요!</span>
          </p>

          <form class="searchbar plan-bar" @submit.prevent="startPlan">
            <select name="region" v-model="sido" aria-label="지역">
              <option value="">어느 지역? (나중에 골라도 돼요)</option>
              <option v-for="s in sidoList" :key="s.sidoCode" :value="s.sidoCode">{{ s.sidoName }}</option>
            </select>
            <div class="plan-bottom">
              <div class="date-range">
                <label class="date-field" for="hero-b-start-date">
                  <span>출발</span>
                  <input id="hero-b-start-date" name="start-date" v-model="start" type="date">
                </label>
                <span class="date-sep" aria-hidden="true">~</span>
                <label class="date-field" for="hero-b-end-date">
                  <span>도착</span>
                  <input id="hero-b-end-date" name="end-date" v-model="end" type="date" :min="start">
                </label>
              </div>
              <button class="btn btn-coral" type="submit">계획 시작</button>
            </div>
          </form>
        </div>

        <aside class="polaroid-stage" aria-labelledby="hero-b-alt-title">
          <h2 id="hero-b-alt-title" class="stage-prompt hand">아직 못 정했다면 ↓</h2>
          <div class="polaroid-board">
            <RouterLink v-for="card in START_CARDS" :key="card.key"
                        class="polaroid-card" :class="card.cls" :to="card.to">
              <span class="tape" aria-hidden="true"></span>
              <div class="frame">
                <img :src="card.img" alt="" width="640" height="640" loading="eager">
              </div>
              <div class="card-foot">
                <span class="card-head">
                  <b class="hand"><span aria-hidden="true">{{ card.emoji }}</span> {{ card.title }}</b>
                  <span class="go" aria-hidden="true">→</span>
                </span>
                <small>{{ card.desc }}</small>
              </div>
            </RouterLink>
          </div>
        </aside>
      </div>
    </section>

    <div class="marquee" :class="{ paused: marqueePaused }">
      <div class="marquee-viewport" aria-hidden="true">
        <div class="track">
          <span v-for="(name, i) in marqueeItems" :key="`${name}-${i}`">{{ name }}</span>
        </div>
      </div>
      <button
        type="button"
        class="marquee-toggle"
        :aria-pressed="String(marqueePaused)"
        @click="marqueePaused = !marqueePaused"
      >
        <span aria-hidden="true">{{ marqueePaused ? '▶' : '❚❚' }}</span>
        {{ marqueePaused ? '다시 흐르기' : '띠 멈추기' }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.hero { padding: 48px 0 32px; position: relative; }
.hero-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.02fr) minmax(0, 1.08fr);
  gap: 38px;
  align-items: center;
}
.hero-copy { min-width: 0; }

.stamp {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  border: 2px dashed var(--coral);
  color: var(--coral);
  border-radius: 999px;
  padding: 4px 14px;
  font-weight: 700;
  font-size: 13px;
  background: var(--paper);
  transform: rotate(-2deg);
}

.hero h1 {
  font-family: var(--disp);
  font-weight: 400;
  font-size: clamp(40px, 5.2vw, 70px);
  line-height: 1.06;
  color: var(--ink);
  margin: 18px 0 16px;
  letter-spacing: -.01em;
}
.hero h1 .mark { position: relative; display: inline-block; z-index: 0; }
.hero h1 .mark::after {
  content: "";
  position: absolute;
  left: -4%;
  right: -4%;
  bottom: 6%;
  height: 32%;
  background: var(--mustard);
  z-index: -1;
  border-radius: 6px;
  transform: scaleX(0);
  transform-origin: left;
  animation: mk .9s .35s var(--ease) forwards;
}
@keyframes mk { to { transform: scaleX(1); } }

.wave {
  display: inline-block;
  animation: wv 2.4s ease-in-out 2;
  transform-origin: 70% 70%;
}
@keyframes wv {
  0%, 60%, 100% { transform: rotate(0); }
  10%, 30% { transform: rotate(14deg); }
  20% { transform: rotate(-8deg); }
}

.lead { font-size: 17px; max-width: 480px; color: var(--text); }
.lead .hand {
  display: inline-block;
  font-family: var(--hand);
  font-weight: 700;
  font-size: 24px;
  color: var(--coral);
  margin-left: 4px;
}

/* 계획 시작 검색 막대 */
.plan-bar {
  display: grid;
  gap: 8px;
  margin-top: 26px;
  max-width: 560px;
  background: var(--white);
  border: var(--bd);
  border-radius: var(--r-lg);
  padding: 10px;
  box-shadow: var(--sh);
}
.plan-bar select {
  width: 100%;
  max-width: none;
  height: 44px;
  border: 0;
  background: var(--cream);
  border-radius: var(--r-sm);
  padding: 0 12px;
  color: var(--ink);
  font-weight: 600;
}
.plan-bar select:focus-visible {
  outline: 2px solid var(--coral);
  outline-offset: 2px;
}
.plan-bottom {
  display: flex;
  align-items: center;
  gap: 8px;
}
.date-range {
  flex: 1 1 0;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 6px;
}
.date-field {
  flex: 1 1 0;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 8px 0 10px;
  border: var(--bd);
  border-radius: var(--r-sm);
  background: var(--white);
  height: 44px;
}
.date-field:focus-within {
  border-color: var(--coral);
  box-shadow: 0 0 0 2px var(--coral-s);
}
.date-field span {
  font-size: 12.5px;
  font-weight: 800;
  color: var(--muted);
  white-space: nowrap;
}
.date-field input[type="date"] {
  flex: 1 1 0;
  min-width: 0;
  width: 100%;
  border: 0;
  background: transparent;
  height: 36px;
  padding: 0;
  font-size: 13.5px;
  color: var(--ink);
}
.plan-bar .date-field input[type="date"]:focus-visible {
  outline: 2px solid var(--coral);
  outline-offset: 2px;
  border-radius: 4px;
}
.date-sep { font-weight: 800; color: var(--muted); flex: none; }
.plan-bar .btn-coral { height: 44px; padding: 0 20px; flex: none; }
.plan-bar .btn-coral:focus-visible {
  outline: 2px solid var(--coral);
  outline-offset: 3px;
}

/* 오른쪽: 폴라로이드 3장 시작 카드 */
.polaroid-stage { min-width: 0; }
.stage-prompt {
  display: inline-block;
  font-family: var(--hand);
  font-weight: 700;
  font-size: 26px;
  color: var(--coral);
  transform: rotate(-2deg);
  margin: 0 0 18px 8px;
}
.polaroid-board {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 24px 22px;
  align-items: start;
}
.polaroid-card {
  --tilt: 0deg;
  position: relative;
  display: grid;
  background: var(--white);
  padding: 11px 11px 14px;
  border: var(--bd);
  box-shadow: var(--sh);
  rotate: var(--tilt);
  transition: rotate .45s var(--spring), translate .45s var(--spring), scale .45s var(--spring), box-shadow .35s var(--ease);
}
.card-1 { --tilt: -3deg; }
.card-2 { --tilt: 2.8deg; margin-top: 16px; }
.card-3 {
  grid-column: 1 / -1;
  width: 58%;
  justify-self: center;
  margin-top: -6px;
  --tilt: -1.5deg;
}
.polaroid-card:hover,
.polaroid-card:focus-visible {
  rotate: 0deg;
  translate: 0 -10px;
  scale: 1.03;
  box-shadow: var(--sh-lg);
  z-index: 6;
}
.polaroid-card:focus-visible {
  outline: 3px solid var(--coral);
  outline-offset: 4px;
}

.tape {
  position: absolute;
  top: -12px;
  left: 50%;
  width: 78px;
  height: 22px;
  background: var(--mustard);
  opacity: .8;
  transform: translateX(-50%) rotate(-3deg);
  border: 1px solid var(--line);
}
.card-2 .tape { background: var(--coral-s); transform: translateX(-50%) rotate(4deg); }
.card-3 .tape { background: var(--forest-s); transform: translateX(-50%) rotate(-2deg); }

.frame {
  width: 100%;
  aspect-ratio: 16 / 10;
  overflow: hidden;
  background: var(--cream);
  border: 1px solid var(--line);
}
.frame img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform .7s var(--ease);
}
.polaroid-card:hover .frame img { transform: scale(1.05); }

.card-foot {
  padding: 10px 4px 2px;
  display: grid;
  gap: 2px;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}
.card-head b {
  font-family: var(--hand);
  font-weight: 700;
  font-size: 24px;
  line-height: 1.15;
  color: var(--ink);
}
.card-head .go {
  font-weight: 800;
  color: var(--coral);
  transition: transform var(--t-fast) var(--ease);
}
.polaroid-card:hover .card-head .go,
.polaroid-card:focus-visible .card-head .go { transform: translateX(4px); }
.card-foot small {
  font-size: 12.5px;
  color: var(--muted);
  line-height: 1.35;
}

/* 시·도 흐르는 띠 */
.marquee {
  display: flex;
  align-items: center;
  background: var(--ink);
  color: var(--cream);
  rotate: -1.5deg;
  margin: 24px -20px 10px;
  overflow: hidden;
  border-top: var(--bd);
  border-bottom: var(--bd);
}
.marquee-viewport {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
}
.marquee .track {
  display: flex;
  gap: 34px;
  width: max-content;
  padding: 12px 0;
  font-family: var(--disp);
  font-size: 22px;
  animation: marquee 28s linear infinite;
}
.marquee:hover .track,
.marquee:focus-within .track,
.marquee.paused .track {
  animation-play-state: paused;
}
.marquee .track span::after {
  content: "✺";
  margin-left: 34px;
  color: var(--mustard);
}
.marquee-toggle {
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin: 0 32px 0 12px;
  padding: 5px 11px;
  border: 1.5px solid var(--cream);
  border-radius: 999px;
  background: var(--ink);
  color: var(--cream);
  font-size: 12px;
  font-weight: 700;
  line-height: 1.2;
  white-space: nowrap;
  cursor: pointer;
  transition: background var(--t-fast), color var(--t-fast), border-color var(--t-fast);
}
.marquee-toggle:hover,
.marquee.paused .marquee-toggle {
  background: var(--mustard);
  color: var(--ink);
  border-color: var(--mustard);
}
.marquee-toggle:focus-visible {
  outline: 2px solid var(--mustard);
  outline-offset: 2px;
}
@keyframes marquee { to { transform: translateX(-50%); } }

@media (max-width: 1024px) {
  .hero-grid { grid-template-columns: minmax(0, 1fr); gap: 30px; }
  .plan-bar { max-width: none; }
  .polaroid-stage { max-width: 640px; width: 100%; margin-inline: auto; }
}
@media (max-width: 640px) {
  .hero { padding: 28px 0 22px; }
  .plan-bottom { flex-direction: column; align-items: stretch; }
  .date-range { width: 100%; }
  .plan-bar .btn-coral { width: 100%; }
  .polaroid-board { grid-template-columns: minmax(0, 1fr); gap: 22px; }
  .card-1 { --tilt: -1.2deg; }
  .card-2 { --tilt: 1.2deg; margin-top: 0; }
  .card-3 { grid-column: auto; width: 100%; margin-top: 0; --tilt: -1deg; }
}
@media (max-width: 420px) {
  .date-range { flex-direction: column; align-items: stretch; }
  .date-sep { display: none; }
  .date-field { width: 100%; }
}
@media (prefers-reduced-motion: reduce) {
  .hero h1 .mark::after { animation: none; transform: scaleX(1); }
  .wave, .marquee .track { animation: none; }
  .polaroid-card, .frame img, .card-head .go, .marquee-toggle { transition: none; }
  .polaroid-card:hover,
  .polaroid-card:focus-visible {
    rotate: var(--tilt);
    translate: 0 0;
    scale: 1;
  }
  .polaroid-card:hover .frame img { transform: none; }
  .polaroid-card:hover .card-head .go,
  .polaroid-card:focus-visible .card-head .go { transform: none; }
}
</style>
