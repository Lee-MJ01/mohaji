<script setup>
import { computed } from 'vue';

const VALID_POSES = ['wave', 'peek', 'sit', 'lost', 'think'];

const HEAD_LAYOUT = {
  wave: { x: 78, y: 64, tilt: 0, mouth: 'happy', tongue: true },
  peek: { x: 84, y: 74, tilt: 0, mouth: 'happy', tongue: false },
  sit: { x: 100, y: 68, tilt: 0, mouth: 'happy', tongue: true },
  lost: { x: 80, y: 62, tilt: -6, mouth: 'puzzled', tongue: false },
  think: { x: 70, y: 76, tilt: 5, mouth: 'think', tongue: false },
};

const props = defineProps({
  pose: {
    type: String,
    default: 'wave',
    validator: (value) => ['wave', 'peek', 'sit', 'lost', 'think'].includes(value),
  },
  size: {
    type: [Number, String],
    default: 96,
  },
  animated: {
    type: Boolean,
    default: true,
  },
  label: {
    type: String,
    default: '',
  },
});

const activePose = computed(() => (VALID_POSES.includes(props.pose) ? props.pose : 'wave'));
const isPeek = computed(() => activePose.value === 'peek');
const svgWidth = computed(() => {
  const n = Number(props.size);
  return Number.isFinite(n) && n > 0 ? n : 96;
});
const svgHeight = computed(() => (isPeek.value ? (svgWidth.value * 112) / 160 : svgWidth.value));
const viewBox = computed(() => (isPeek.value ? '0 0 160 112' : '0 0 160 160'));
const headCfg = computed(() => HEAD_LAYOUT[activePose.value]);
const cleanLabel = computed(() => (typeof props.label === 'string' ? props.label.trim() : ''));
const isLabeled = computed(() => cleanLabel.value.length > 0);
</script>

<template>
  <svg
    class="mascot-dog"
    :class="[`pose-${activePose}`, { 'is-animated': animated }]"
    :data-pose="activePose"
    xmlns="http://www.w3.org/2000/svg"
    :viewBox="viewBox"
    :width="svgWidth"
    :height="svgHeight"
    :role="isLabeled ? 'img' : undefined"
    :aria-label="isLabeled ? cleanLabel : undefined"
    :aria-hidden="isLabeled ? undefined : 'true'"
    focusable="false"
  >
    <!-- 바닥 그림자 (peek 제외) -->
    <ellipse
      v-if="!isPeek"
      class="dog-shadow"
      :cx="activePose === 'sit' ? 82 : activePose === 'think' ? 74 : 80"
      cy="147"
      :rx="activePose === 'sit' ? 62 : 44"
      ry="7.5"
      fill="#164998"
      opacity=".15"
    />

    <!-- === pose: sit — 왼쪽 미니 파란 캐리어 === -->
    <g v-if="activePose === 'sit'" class="dog-prop-carrier">
      <!-- 손잡이 -->
      <path d="M23 76V61q0-5 5-5h8q5 0 5 5v15" fill="none" stroke="#153265" stroke-width="4.5" stroke-linecap="round" />
      <!-- 바퀴 -->
      <rect x="15" y="139" width="8" height="8" rx="3" fill="#153265" />
      <rect x="41" y="139" width="8" height="8" rx="3" fill="#153265" />
      <!-- 본체 -->
      <rect x="10" y="75" width="44" height="66" rx="12" fill="#174bc4" stroke="#102e59" stroke-width="3.2" />
      <rect x="15" y="80" width="34" height="56" rx="8" fill="none" stroke="#98c6ff" stroke-width="1.8" stroke-dasharray="4 3" />
      <!-- 세로 리브·노란 잠금쇠 스티커 -->
      <path d="M25 86v44M39 86v44" stroke="#0f3a9e" stroke-width="2.4" stroke-linecap="round" opacity=".55" />
      <path fill="#ffdf57" stroke="#102e59" stroke-width="1.6" stroke-linejoin="round" d="m32 98 2.2 5.4 5.8 1.6-5.4 2.8-1.8 5.8-2.4-5.4-5.6-2 5.2-2.6z" />
    </g>

    <!-- === 강아지 몸통 (숨쉬기 그룹) === -->
    <g :class="isPeek ? 'dog-peek-body' : 'dog-breathe'">
      <!-- 꼬리 (peek 제외) -->
      <g
        v-if="!isPeek"
        :transform="activePose === 'sit' ? 'translate(76 126)' : activePose === 'think' ? 'translate(49 124)' : 'translate(54 124)'"
      >
        <g class="dog-tail">
          <path
            d="M0 0q-16-4-17-18 9 1 16 10"
            fill="#fff8e4"
            stroke="#182849"
            stroke-width="3.2"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </g>
      </g>

      <!-- pose: wave 몸통 + 흔드는 오른발 (목 상단이 스카프 아래 y=70까지 맞물림) -->
      <g v-if="activePose === 'wave'" class="dog-body-wave">
        <path
          d="M52 134q-4-34 12-64h28q16 30 14 64q-1 9-10 9H62q-9 0-10-9z"
          fill="#fff8e4"
          stroke="#182849"
          stroke-width="3.2"
          stroke-linejoin="round"
        />
        <!-- 앉은 뒷발·왼앞발 -->
        <ellipse cx="59" cy="138" rx="11" ry="7.5" fill="#fff9df" stroke="#182849" stroke-width="3" />
        <ellipse cx="86" cy="138" rx="11" ry="7.5" fill="#fff9df" stroke="#182849" stroke-width="3" />
        <!-- 흔드는 오른 앞발 -->
        <g transform="translate(100 94)">
          <g class="dog-wave-paw">
            <path
              d="M0 0q16-6 26-22q6-7 12-1q5 6-2 15q-12 16-32 20"
              fill="#fff9df"
              stroke="#182849"
              stroke-width="3.2"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
            <path d="M29-17l2 4M34-12l-2 4" stroke="#182849" stroke-width="2" stroke-linecap="round" />
          </g>
        </g>
        <!-- 인사 반짝 선 -->
        <g class="dog-sparkle" stroke-linecap="round" fill="none">
          <path d="M139 62l7-5M143 72l8 0M139 81l6 4" stroke="#174bc4" stroke-width="2.6" />
          <circle cx="132" cy="54" r="3" fill="#ffdf57" stroke="#182849" stroke-width="1.6" />
        </g>
      </g>

      <!-- pose: peek 상체 -->
      <g v-else-if="activePose === 'peek'" class="dog-body-peek">
        <path
          d="M56 114q2-22 14-34h28q12 12 14 34z"
          fill="#fff8e4"
          stroke="#182849"
          stroke-width="3.2"
          stroke-linejoin="round"
        />
      </g>

      <!-- pose: sit 앉은 몸통 (목 상단이 스카프 아래 y=74까지 맞물림) -->
      <g v-else-if="activePose === 'sit'" class="dog-body-sit">
        <path
          d="M72 134q-3-34 14-60h26q16 26 14 60q-1 9-10 9H82q-9 0-10-9z"
          fill="#fff8e4"
          stroke="#182849"
          stroke-width="3.2"
          stroke-linejoin="round"
        />
        <!-- 접힌 뒷다리 윤곽 -->
        <path d="M77 122q12-2 15 14" fill="none" stroke="#182849" stroke-width="2.6" stroke-linecap="round" />
        <!-- 앞발 2개 -->
        <ellipse cx="89" cy="140" rx="10.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
        <ellipse cx="113" cy="140" rx="10.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
      </g>

      <!-- pose: lost 몸통 (목 상단이 스카프 아래 y=68까지 맞물림) -->
      <g v-else-if="activePose === 'lost'" class="dog-body-lost">
        <path
          d="M52 135q-4-34 12-67h28q16 33 14 67q-1 9-10 9H62q-9 0-10-9z"
          fill="#fff8e4"
          stroke="#182849"
          stroke-width="3.2"
          stroke-linejoin="round"
        />
        <ellipse cx="64" cy="141" rx="10.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
        <ellipse cx="94" cy="141" rx="10.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
      </g>

      <!-- pose: think 몸통 (목 상단이 스카프 아래 y=82까지 맞물림) -->
      <g v-else-if="activePose === 'think'" class="dog-body-think">
        <path
          d="M44 135q-4-30 12-53h28q16 23 14 53q-1 9-10 9H54q-9 0-10-9z"
          fill="#fff8e4"
          stroke="#182849"
          stroke-width="3.2"
          stroke-linejoin="round"
        />
        <ellipse cx="56" cy="140" rx="10.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
        <ellipse cx="82" cy="140" rx="10.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
      </g>

      <!-- === 공용 히어로 강아지 머리·귀·선글라스·스카프 (HeroJejuScene 동일 생김새) === -->
      <g :transform="`translate(${headCfg.x} ${headCfg.y})`">
        <g :class="headCfg.tilt !== 0 ? 'dog-head-tilt' : 'dog-head'">
          <!-- 목 스카프 (머리와 자연스럽게 연결) -->
          <g transform="scale(0.68) translate(-158 6)">
            <g transform="translate(142 -6)">
              <g class="dog-scarf">
                <path
                  transform="translate(-142 6)"
                  d="M142-6q-41-8-61 7l18 1-9 10q25-14 58-9z"
                  fill="#f03e22"
                  stroke="#182849"
                  stroke-width="4.2"
                  stroke-linejoin="round"
                />
              </g>
            </g>
            <path
              d="M137-8q20 12 48 3l-7 13-27 3z"
              fill="#f03e22"
              stroke="#182849"
              stroke-width="4.2"
              stroke-linejoin="round"
            />
            <!-- 머리 실루엣 -->
            <path
              d="M137-7c-30-8-31-30-21-39 3-28 39-36 61-24 14 7 13 27 26 29 22 1 9 29-10 35-9 5-31 8-56-1z"
              fill="#fffaeb"
              stroke="#182849"
              stroke-width="4.6"
              stroke-linejoin="round"
            />
            <!-- 갈색 귀 (살짝 흔들림) -->
            <g transform="translate(134 -66)">
              <g class="dog-ear">
                <path
                  transform="translate(-134 66)"
                  d="M134-66q-20-16-40 3t-34 3q3 26 39 20 16-3 35-26z"
                  fill="#914820"
                  stroke="#182849"
                  stroke-width="4.4"
                  stroke-linejoin="round"
                />
              </g>
            </g>
            <!-- 선글라스 (히어로 그대로) -->
            <path d="M107-55q42-14 85-6" stroke="#182849" stroke-width="6" fill="none" stroke-linecap="round" />
            <path d="M141-58h28q2 23-13 22t-15-22m34-2h16q5 18-4 19-10 1-12-19" fill="#182849" />
            <path d="m149-44 9-10m22 5 5-7" stroke="#5c99c6" stroke-width="3.2" stroke-linecap="round" />
            <!-- 코 -->
            <ellipse cx="208" cy="-38" rx="9" ry="7" fill="#172b44" />
            <!-- 표정별 입 -->
            <template v-if="headCfg.mouth === 'happy'">
              <path d="M172-25q10 11 27 5" fill="none" stroke="#492e31" stroke-width="3.4" stroke-linecap="round" />
              <path
                v-if="headCfg.tongue"
                d="M178-20q1 14 8 10l5-9"
                fill="#f5776f"
                stroke="#492e31"
                stroke-width="2"
                stroke-linejoin="round"
              />
            </template>
            <path
              v-else-if="headCfg.mouth === 'puzzled'"
              d="M175-21q9-5 18 1"
              fill="none"
              stroke="#492e31"
              stroke-width="3.6"
              stroke-linecap="round"
            />
            <path
              v-else
              d="M174-23q10 6 22 0"
              fill="none"
              stroke="#492e31"
              stroke-width="3.4"
              stroke-linecap="round"
            />
          </g>
        </g>
      </g>

      <!-- === pose: lost — 펼쳐 든 여행 지도 + 앞발 + 물음표 === -->
      <g v-if="activePose === 'lost'" class="dog-prop-map">
        <g transform="translate(64 88) rotate(-4)">
          <path d="m0 8 18-7 21 8 18-8v37l-18 7-21-8-18 8z" fill="#ffcd4d" stroke="#182849" stroke-width="2.8" stroke-linejoin="round" />
          <path d="m18 1 21 8v36l-21-8z" fill="#fff5cc" />
          <path d="M2 18 18 11l3 11-19 6zm37 15 16-9v14l-16 7" fill="#67c36e" />
          <path d="M9 36q8-14 19-6 14 8 18-15" fill="none" stroke="#174bc4" stroke-dasharray="3.5 2.5" stroke-width="2.6" stroke-linecap="round" />
          <circle cx="46" cy="14" r="3.6" fill="#ff632f" />
        </g>
        <!-- 지도를 잡은 양 앞발 -->
        <ellipse cx="64" cy="112" rx="8.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
        <ellipse cx="122" cy="108" rx="8.5" ry="7" fill="#fff9df" stroke="#182849" stroke-width="3" />
      </g>

      <!-- === pose: think — 턱에 댄 앞발 === -->
      <g v-if="activePose === 'think'" class="dog-think-paw">
        <path
          d="M82 118q12-4 14-18q4-7 10-3q5 4 1 13q-6 14-21 16"
          fill="#fff9df"
          stroke="#182849"
          stroke-width="3"
          stroke-linecap="round"
          stroke-linejoin="round"
        />
      </g>
    </g>

    <!-- === pose: peek — 가장자리 위에 걸친 앞발 2개 (바닥선 고정) === -->
    <g v-if="activePose === 'peek'" class="dog-peek-paws">
      <path
        d="M36 109q0-14 13-14t13 14z"
        fill="#fff9df"
        stroke="#182849"
        stroke-width="3.2"
        stroke-linejoin="round"
      />
      <path d="M45 103v6M53 103v6" stroke="#182849" stroke-width="2" stroke-linecap="round" />
      <path
        d="M104 109q0-14 13-14t13 14z"
        fill="#fff9df"
        stroke="#182849"
        stroke-width="3.2"
        stroke-linejoin="round"
      />
      <path d="M113 103v6M121 103v6" stroke="#182849" stroke-width="2" stroke-linecap="round" />
    </g>

    <!-- === pose: lost — 떠 있는 물음표 === -->
    <g v-if="activePose === 'lost'" transform="translate(132 28)">
      <g class="dog-lost-mark">
        <path
          d="M-6-10q0-9 9-9t9 8q0 6-6 9q-3 2-3 5"
          fill="none"
          stroke="#ff632f"
          stroke-width="4.2"
          stroke-linecap="round"
        />
        <circle cx="3" cy="11" r="2.8" fill="#ff632f" />
      </g>
    </g>

    <!-- === pose: think — 말풍선 점 3개 (머리 회전 범위·코 위쪽으로 여유 있게 배치) === -->
    <g v-if="activePose === 'think'" class="dog-thought-bubble">
      <circle cx="102" cy="41" r="3.2" fill="#ffffff" stroke="#182849" stroke-width="2.2" />
      <circle cx="111" cy="34" r="4.4" fill="#ffffff" stroke="#182849" stroke-width="2.4" />
      <rect
        x="112"
        y="6"
        width="44"
        height="26"
        rx="13"
        fill="#ffffff"
        stroke="#182849"
        stroke-width="2.8"
      />
      <circle class="dog-dot dog-dot-1" cx="124" cy="19" r="3.2" fill="#174bc4" />
      <circle class="dog-dot dog-dot-2" cx="134" cy="19" r="3.2" fill="#174bc4" />
      <circle class="dog-dot dog-dot-3" cx="144" cy="19" r="3.2" fill="#ff632f" />
    </g>
  </svg>
</template>

<style scoped>
.mascot-dog {
  display: inline-block;
  flex-shrink: 0;
  overflow: visible;
  vertical-align: middle;
}
.mascot-dog.pose-peek {
  overflow: hidden;
}

/* 포즈별 기본 기울기 (animated=false·reduced-motion 상태에서도 표정 유지) */
.pose-lost .dog-head-tilt {
  transform: rotate(-6deg);
}
.pose-think .dog-head-tilt {
  transform: rotate(5deg);
}

/* === 살짝 움직임 (귀 흔들·꼬리 흔들·숨쉬기 + 포즈별 포인트) === */
.is-animated .dog-breathe {
  animation: mascot-breathe 2.8s ease-in-out infinite;
}
.is-animated .dog-peek-body {
  animation: mascot-peek-bob 2.6s ease-in-out infinite;
}
.is-animated .dog-ear {
  animation: mascot-ear-wiggle 2.2s ease-in-out infinite alternate;
}
.is-animated .dog-tail {
  animation: mascot-tail-wag 0.85s ease-in-out infinite alternate;
}
.is-animated .dog-scarf {
  animation: mascot-scarf-sway 2.6s ease-in-out infinite alternate;
}
.is-animated .dog-wave-paw {
  animation: mascot-wave 1.05s ease-in-out infinite alternate;
}
.is-animated.pose-lost .dog-head-tilt {
  animation: mascot-tilt-lost 3.2s ease-in-out infinite alternate;
}
.is-animated.pose-think .dog-head-tilt {
  animation: mascot-tilt-think 3.2s ease-in-out infinite alternate;
}
.is-animated .dog-lost-mark {
  animation: mascot-float-mark 2.2s ease-in-out infinite;
}
.is-animated .dog-dot-1 {
  animation: mascot-dot-pulse 1.35s ease-in-out 0s infinite;
}
.is-animated .dog-dot-2 {
  animation: mascot-dot-pulse 1.35s ease-in-out 0.22s infinite;
}
.is-animated .dog-dot-3 {
  animation: mascot-dot-pulse 1.35s ease-in-out 0.44s infinite;
}

@keyframes mascot-breathe {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-1.8px); }
}
@keyframes mascot-peek-bob {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-2.4px); }
}
@keyframes mascot-ear-wiggle {
  from { transform: rotate(-4deg); }
  to { transform: rotate(7deg); }
}
@keyframes mascot-tail-wag {
  from { transform: rotate(-12deg); }
  to { transform: rotate(14deg); }
}
@keyframes mascot-scarf-sway {
  from { transform: rotate(-3deg); }
  to { transform: rotate(5deg); }
}
@keyframes mascot-wave {
  from { transform: rotate(-10deg); }
  to { transform: rotate(14deg); }
}
@keyframes mascot-tilt-lost {
  from { transform: rotate(-8deg); }
  to { transform: rotate(-2deg); }
}
@keyframes mascot-tilt-think {
  from { transform: rotate(3deg); }
  to { transform: rotate(9deg); }
}
@keyframes mascot-float-mark {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-4px); }
}
@keyframes mascot-dot-pulse {
  0%, 70%, 100% {
    opacity: 0.38;
    transform: translateY(0);
  }
  35% {
    opacity: 1;
    transform: translateY(-2.5px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .mascot-dog,
  .mascot-dog * {
    animation: none !important;
    transition: none !important;
  }
}
</style>
