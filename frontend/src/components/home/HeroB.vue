<script setup>
import { computed, onMounted, ref } from 'vue';
import { regionsApi } from '@/api/regions';
import { toMarqueeLabels, useStartPlan } from '@/composables/useStartPlan';
import heroJejuImg from '@/assets/home/carrier/hero-jeju.svg';
import luggageTagImg from '@/assets/home/carrier/luggage-tag.svg';
import startTasteImg from '@/assets/home/carrier/start-taste.svg?no-inline';
import startAiImg from '@/assets/home/carrier/start-ai.svg?no-inline';
import startRoomImg from '@/assets/home/carrier/start-room.svg?no-inline';

const props = defineProps({
  sidos: { type: Array, default: null },
});

const START_CARDS = [
  {
    key: 'taste',
    to: '/taste',
    title: '취향 게임',
    desc: '12문제 밸런스 게임, 1분이면 끝나요',
    cls: 'card-1',
    img: startTasteImg,
  },
  {
    key: 'ai',
    to: '/ai?mode=form',
    title: 'AI에게 묻기',
    desc: '지역·기간 고르면 코스를 짜 줘요',
    cls: 'card-2',
    img: startAiImg,
  },
  {
    key: 'rooms',
    to: '/rooms',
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
    <section class="hero carrier-stage">
      <div class="wrap carrier-wrap">
        <div class="carrier-case">
          <i class="carrier-wheel" aria-hidden="true"></i>
          <i class="carrier-wheel b" aria-hidden="true"></i>
          <i class="carrier-wheel c" aria-hidden="true"></i>
          <i class="carrier-wheel b c" aria-hidden="true"></i>
          <i class="carrier-handle" aria-hidden="true"></i>

          <div class="carrier-half carrier-lid">
            <div class="carrier-view">
              <img
                class="carrier-island"
                :src="heroJejuImg"
                alt="한라산과 등대가 보이는 제주 해안도로, 귤을 실은 주황 자동차에서 강아지가 바람을 맞는다"
                width="580"
                height="460"
                loading="eager"
              >
            </div>
          </div>

          <div class="carrier-half carrier-base">
            <form class="carrier-lining carrier-lined" @submit.prevent="startPlan">
              <p class="carrier-kicker">
                <svg viewBox="0 0 44 44" aria-hidden="true">
                  <path d="M16 13V7q0-3 3-3h6q3 0 3 3v6M11 35v5m22-5v5" stroke="#102e59" stroke-width="5" fill="none" stroke-linecap="round" />
                  <rect x="2" y="10" width="40" height="28" rx="8" fill="#174bc4" />
                  <path d="M11 10v28m22-28v28" stroke="#80b9ff" stroke-width="3" />
                  <path fill="#ffdf57" d="m24 14 1 6 6 2-6 3-2 7-2-6-7-2 7-3z" />
                </svg>
                친구와 함께 짜는 국내 여행
              </p>

              <h1 class="carrier-title">우리, <em>어디로</em> 갈까?</h1>

              <label class="carrier-field carrier-region">
                <span class="field-top">
                  <span>지역 선택</span>
                  <span class="field-note">지역은 나중에 골라도 돼요!</span>
                </span>
                <svg class="field-pin" viewBox="0 0 24 24" aria-hidden="true">
                  <path d="M12 23Q3 14 3 10a9 9 0 1 1 18 0q0 4-9 13" fill="currentColor" />
                  <circle cx="12" cy="10" r="3.6" fill="white" />
                </svg>
                <select name="region" v-model="sido" aria-label="지역">
                  <option value="">어느 지역? (나중에 골라도 돼요)</option>
                  <option v-for="s in sidoList" :key="s.sidoCode" :value="s.sidoCode">{{ s.sidoName }}</option>
                </select>
              </label>

              <div class="carrier-dates">
                <label class="carrier-field" for="hero-b-start-date">
                  <span class="field-label">출발 날짜</span>
                  <input id="hero-b-start-date" name="start-date" v-model="start" type="date">
                </label>
                <label class="carrier-field" for="hero-b-end-date">
                  <span class="field-label">도착 날짜</span>
                  <input id="hero-b-end-date" name="end-date" v-model="end" type="date" :min="start">
                </label>
              </div>

              <button class="carrier-action" type="submit">
                계획 시작
                <svg viewBox="0 0 28 24" aria-hidden="true">
                  <path d="M2 12H25M16 3l9 9-9 9" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
              </button>
            </form>
          </div>

          <i class="carrier-hinge" aria-hidden="true"></i>
          <i class="carrier-hinge" aria-hidden="true"></i>
          <img
            class="carrier-tag"
            :src="luggageTagImg"
            alt=""
            aria-hidden="true"
            width="185"
            height="167"
            loading="eager"
          >
        </div>

        <aside class="carrier-methods" aria-label="다른 방법으로 시작하기">
          <RouterLink
            v-for="card in START_CARDS"
            :key="card.key"
            class="carrier-pocket carrier-lined polaroid-card"
            :class="card.cls"
            :to="card.to"
          >
            <span class="pocket-art frame">
              <img :src="card.img" alt="" width="88" height="88" loading="eager">
            </span>
            <span class="pocket-copy">
              <strong class="pocket-title">{{ card.title }}</strong>
              <small>{{ card.desc }}</small>
            </span>
          </RouterLink>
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
.carrier-stage {
  background:
    linear-gradient(124deg, #ffffff50 10%, transparent 10% 26%, #ffffff36 26% 38%, transparent 38%),
    linear-gradient(#ffffff61 1px, transparent 1px) 50% 0 / 46px 46px,
    linear-gradient(90deg, #ffffff61 1px, transparent 1px) 50% 0 / 46px 46px,
    var(--sky-bg);
  overflow: hidden;
  padding: 64px 0 58px;
  position: relative;
}
.carrier-stage::before,
.carrier-stage::after {
  content: "";
  position: absolute;
  width: 400px;
  height: 420px;
  background: repeating-conic-gradient(from 213deg at 100% 0, #4589a629 0 5deg, transparent 6deg 12deg);
  filter: blur(10px);
  right: -135px;
  top: -80px;
  transform: rotate(18deg);
  pointer-events: none;
}
.carrier-stage::after {
  left: -120px;
  right: auto;
  top: auto;
  bottom: -120px;
  transform: rotate(195deg);
}

.carrier-wrap {
  width: min(var(--wrap), 90%);
  margin-inline: auto;
}

/* 펼친 캐리어 두 칸 (52 : 48) */
.carrier-case {
  position: relative;
  display: grid;
  grid-template-columns: 52% 48%;
  isolation: isolate;
  filter: drop-shadow(var(--sh-case));
  z-index: 1;
}

.carrier-half {
  border-radius: var(--r-case);
  padding: 17px;
  position: relative;
  background: linear-gradient(145deg, #649aff, #225cf0 40%, #123eb7 88%);
  box-shadow: inset 0 3px 2px #a4d6ff, inset 0 -3px 1px #133891, 0 9px #153b98, 0 13px #102f78;
}
.carrier-half::before,
.carrier-lined::before {
  content: "";
  position: absolute;
  inset: 8px;
  pointer-events: none;
  border: 2px dashed #98c6ff99;
  border-radius: 56px;
  z-index: 2;
}
.carrier-lid {
  border-radius: var(--r-case) var(--r-hinge) var(--r-hinge) var(--r-case);
}
.carrier-lid::before {
  border-radius: 56px 30px 30px 56px;
}
.carrier-base {
  border-radius: var(--r-hinge) var(--r-case) var(--r-case) var(--r-hinge);
}
.carrier-base::before {
  border-radius: 30px 56px 56px 30px;
}

/* 왼쪽 풍경 칸 */
.carrier-view {
  position: relative;
  height: 100%;
  min-height: 440px;
  border-radius: 48px 23px 23px 48px;
  overflow: hidden;
  background: #80dfff;
}
.carrier-view::after {
  content: "";
  position: absolute;
  inset: 0;
  box-shadow: inset 1px 4px 12px #0d296e55;
  border-radius: inherit;
  pointer-events: none;
}
.carrier-island {
  width: 100%;
  height: 100%;
  position: absolute;
  inset: 0;
  object-fit: cover;
  display: block;
}

/* 오른쪽 안감·입력 칸 */
.carrier-lined {
  position: relative;
}
.carrier-lining {
  height: 100%;
  padding: 44px 48px 42px;
  background: radial-gradient(#d8e4f3 1px, transparent 1.2px) 0 0 / 8px 8px, var(--lining);
  border-radius: 23px 48px 48px 23px;
  box-shadow: inset 0 4px 9px #30509645;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.carrier-lining::before {
  border-color: #b2c9e1;
  border-radius: 16px 40px 40px 16px;
}

/* 경첩·손잡이·받침·짐표 */
.carrier-hinge {
  position: absolute;
  z-index: 2;
  top: 19%;
  left: 52%;
  width: 46px;
  height: 66px;
  transform: translateX(-50%);
  border: 3px solid #132e72;
  border-radius: 9px;
  background: linear-gradient(90deg, #153a94, #3673ed 20%, #163995 44%, #183674 53%, #588dfe 56%, #2149aa);
  box-shadow: 0 5px 4px #14358066;
}
.carrier-hinge + .carrier-hinge {
  top: auto;
  bottom: 19%;
}
.carrier-handle {
  position: absolute;
  right: -36px;
  top: 33%;
  width: 50px;
  height: 34%;
  border: 17px solid #153265;
  border-left: 0;
  border-radius: 0 28px 28px 0;
  z-index: -1;
  box-shadow: 4px 4px #0e2147, inset 0 5px #214883;
}
.carrier-wheel {
  position: absolute;
  z-index: -1;
  background: linear-gradient(90deg, #183261, #3e5788 65%, #142d5a 66%);
  height: 54px;
  width: 44px;
  border-radius: 12px;
  top: -17px;
  left: 7%;
  box-shadow: inset 5px 2px #0e285c;
}
.carrier-wheel.b {
  top: auto;
  bottom: -24px;
}
.carrier-wheel.c {
  left: auto;
  right: 7%;
}
.carrier-tag {
  position: absolute;
  left: -66px;
  bottom: -27px;
  width: 185px;
  height: auto;
  filter: drop-shadow(2px 7px 4px #06276650);
  z-index: 3;
  pointer-events: none;
}

/* 머리말·제목 */
.carrier-kicker {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--case);
  font-weight: 800;
  font-size: 15px;
  letter-spacing: -.03em;
}
.carrier-kicker svg {
  width: 24px;
  height: 24px;
  flex: none;
  display: block;
}

.carrier-title {
  font-family: var(--disp);
  font-weight: 400;
  font-size: clamp(32px, 3.6vw, 53px);
  line-height: 1.15;
  letter-spacing: -.055em;
  color: var(--navy);
  margin: 12px 0 22px;
  white-space: nowrap;
  -webkit-text-stroke: 1px;
}
.carrier-title em {
  font-style: normal;
  color: var(--case);
}

/* 입력 칸 */
.carrier-field {
  display: block;
  background: var(--white);
  border-radius: var(--r-input);
  box-shadow: 0 3px 0 #d7e2f1;
  border: 1.5px solid #6F8FC4; /* 흰 면·안감 대비 3:1 이상 */
  padding: 10px 17px;
  position: relative;
}
.carrier-field:focus-within {
  border-color: var(--case);
}
.field-top {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  font-size: 13px;
  color: var(--navy-2);
  font-weight: 700;
}
.field-note {
  font-size: 12px;
  font-weight: 600;
  color: var(--navy-2);
  white-space: nowrap;
}
.field-label {
  display: block;
  font-size: 13px;
  color: var(--navy-2);
  font-weight: 700;
}
.carrier-field select,
.carrier-field input {
  width: 100%;
  display: block;
  font-size: 18px;
  font-weight: 800;
  color: var(--navy);
  background: none;
  border: none;
  padding: 0;
  min-height: 32px;
  min-width: 0;
  letter-spacing: -.04em;
  cursor: pointer;
}
.carrier-field select {
  appearance: none;
  padding: 0 24px 0 29px;
}
.carrier-field select:focus-visible,
.carrier-field input:focus-visible {
  outline: 3px solid var(--focus);
  outline-offset: 4px;
  border-radius: 8px;
}
.field-pin {
  position: absolute;
  width: 23px;
  height: 23px;
  bottom: 14px;
  left: 16px;
  color: var(--case);
  pointer-events: none;
  display: block;
}
.carrier-region::after {
  content: "";
  position: absolute;
  right: 21px;
  bottom: 22px;
  width: 8px;
  height: 8px;
  border-right: 2px solid var(--navy);
  border-bottom: 2px solid var(--navy);
  transform: rotate(45deg);
  pointer-events: none;
}

.carrier-dates {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin: 13px 0 20px;
}
.carrier-dates .carrier-field {
  min-width: 0;
}
.carrier-dates input {
  font-size: 17px;
  letter-spacing: -.045em;
}
.carrier-dates input::-webkit-calendar-picker-indicator {
  cursor: pointer;
  opacity: .75;
  margin-left: 0;
}

/* 노란 잠금쇠 '계획 시작' 버튼 */
.carrier-action {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 15px;
  background: var(--go);
  color: var(--navy);
  border: 0;
  border-radius: var(--r-btn);
  font-family: var(--disp);
  font-weight: 400;
  font-size: 24px;
  letter-spacing: -.055em;
  height: 62px;
  cursor: pointer;
  box-shadow: 0 5px var(--go-d), inset 0 2px #fff6a3;
  -webkit-text-stroke: .65px;
  transition: transform var(--t-fast) var(--ease), background-color var(--t-fast) var(--ease);
}
.carrier-action svg {
  width: 28px;
  height: 24px;
  display: block;
}
.carrier-action:hover {
  background: #ffe97f;
  transform: translateY(var(--lift));
}
.carrier-action:focus-visible {
  outline: 3px solid var(--focus);
  outline-offset: 4px;
}

/* 아래 시작 카드 3장 — 캐리어 포켓 */
.carrier-methods {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  position: relative;
  margin-top: 66px;
  z-index: 2;
  gap: 20px;
}
.carrier-pocket {
  display: flex;
  align-items: center;
  position: relative;
  border-radius: 20px 20px 34px 34px;
  background: linear-gradient(#fff, #f3f9ff);
  padding: 20px 16px 20px 99px;
  min-height: 112px;
  box-shadow: 0 6px #a4c9e2, 0 12px 14px #27518820;
  transition: transform var(--t-fast) var(--ease), box-shadow var(--t-fast) var(--ease);
}
.carrier-pocket::before {
  border-radius: 14px 14px 27px 27px;
  border-color: #acc9e6;
  inset: 6px;
  border-width: 1.5px;
}
.carrier-pocket:hover {
  transform: translateY(var(--lift));
  box-shadow: 0 8px #a4c9e2, 0 15px 18px #27518826;
}
.carrier-pocket:focus-visible {
  outline: 3px solid var(--focus);
  outline-offset: 4px;
  transform: translateY(var(--lift));
}

.pocket-art {
  position: absolute;
  left: 8px;
  top: -12px;
  width: 88px;
  height: 88px;
  display: block;
  filter: drop-shadow(1px 5px 3px #1b377328);
  transform: rotate(-9deg);
  pointer-events: none;
}
.carrier-pocket:nth-child(2) .pocket-art {
  transform: rotate(7deg);
}
.pocket-art img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}

.pocket-copy {
  min-width: 0;
}
.pocket-title {
  display: block;
  font-family: var(--disp);
  font-weight: 400;
  font-size: 23px;
  line-height: 1.2;
  letter-spacing: -.055em;
  color: var(--navy);
  -webkit-text-stroke: .55px;
}
.pocket-title::after {
  content: "↗";
  font: 800 19px var(--font);
  color: var(--case);
  margin-left: 8px;
}
.pocket-copy small {
  font-size: 14px;
  color: var(--navy-2);
  font-weight: 600;
  display: block;
  margin-top: 3px;
  line-height: 1.4;
}

/* 시·도 흐르는 띠 (캐리어 아래 수하물 벨트 톤) */
.marquee {
  display: flex;
  align-items: center;
  background: var(--navy);
  color: var(--lining);
  margin: 0;
  overflow: hidden;
  border-top: 2px solid var(--case-d);
  border-bottom: 2px solid var(--case-d);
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
  padding: 11px 0;
  font-family: var(--disp);
  font-size: 20px;
  letter-spacing: .01em;
  animation: marquee 28s linear infinite;
}
.marquee:hover .track,
.marquee:focus-within .track,
.marquee.paused .track {
  animation-play-state: paused;
}
.marquee .track span::after {
  content: "✦";
  margin-left: 34px;
  color: var(--go);
}
.marquee-toggle {
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin: 0 24px 0 12px;
  padding: 5px 12px;
  border: 1.5px solid #98c6ff;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.08);
  color: var(--lining);
  font-size: 12px;
  font-weight: 700;
  line-height: 1.2;
  white-space: nowrap;
  cursor: pointer;
  transition: background-color var(--t-fast), color var(--t-fast), border-color var(--t-fast), transform var(--t-fast);
}
.marquee-toggle:hover,
.marquee.paused .marquee-toggle {
  background: var(--go);
  color: var(--navy);
  border-color: var(--go);
}
.marquee-toggle:focus-visible {
  outline: 3px solid var(--focus);
  outline-offset: 2px;
  box-shadow: 0 0 0 2px #fff;
}
@keyframes marquee {
  to { transform: translateX(-50%); }
}

@media (max-width: 1190px) {
  .carrier-lining { padding: 37px 30px; }
  .carrier-dates input { font-size: 15px; }
  .carrier-field { padding-inline: 12px; }
  .field-pin { left: 11px; }
  .carrier-region::after { right: 16px; }
  .carrier-pocket { padding-left: 78px; }
  .pocket-art { width: 67px; height: 67px; top: -8px; }
  .pocket-copy small { font-size: 13px; }
  .pocket-title { font-size: 21px; }
}

@media (max-width: 980px) {
  .carrier-stage { padding: 38px 0; }
  .carrier-case {
    max-width: 610px;
    margin: auto;
    grid-template-columns: 1fr;
  }
  .carrier-view {
    min-height: 0;
    aspect-ratio: 1.265;
    border-radius: 38px;
  }
  .carrier-half,
  .carrier-half::before,
  .carrier-lining,
  .carrier-lining::before {
    border-radius: 38px;
  }
  .carrier-hinge,
  .carrier-handle,
  .carrier-wheel,
  .carrier-tag {
    display: none;
  }
  .carrier-methods {
    grid-template-columns: 1fr;
    max-width: 610px;
    margin: 46px auto 0;
    gap: 28px;
  }
  .carrier-pocket { padding-left: 110px; }
  .pocket-art { width: 92px; height: 92px; top: -12px; }
}

@media (max-width: 540px) {
  .carrier-wrap { width: 94%; }
  .carrier-half { padding: 12px; }
  .carrier-half::before { inset: 5px; }
  .carrier-lining { padding: 30px 20px; }
  .carrier-title { font-size: 30px; }
  .field-top { flex-wrap: wrap; }
  .carrier-dates { grid-template-columns: 1fr; }
  .carrier-field input,
  .carrier-field select { font-size: 16px; }
  .carrier-pocket { padding-left: 85px; }
  .pocket-art { width: 72px; height: 72px; }
  .marquee-toggle { margin-right: 12px; }
}

@media (prefers-reduced-motion: reduce) {
  .carrier-action,
  .carrier-pocket,
  .marquee-toggle {
    transition: none;
  }
  .carrier-action:hover,
  .carrier-pocket:hover,
  .carrier-pocket:focus-visible {
    transform: none;
  }
  .marquee .track {
    animation: none;
  }
}
</style>
