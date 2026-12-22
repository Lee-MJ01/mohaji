<script>
const VALID_POSES = ['wave', 'peek', 'sit', 'lost', 'think', 'walk', 'sleep', 'jump'];
</script>

<script setup>
import { computed } from 'vue';

const HEAD_POSITION = {
  wave: 'translate(-5 0)',
  peek: 'translate(0 15)',
  sit: 'translate(-13 0) rotate(4 80 80)',
  lost: '',
  think: 'translate(-4 0)',
  sleep: 'translate(-5 57) scale(.81 .85)',
  jump: '',
};

const TAIL_POSITION = {
  wave: 'translate(159 2) scale(-1 1)',
  sit: 'translate(-12 4)',
  lost: 'translate(159 4) scale(-1 1)',
  think: 'translate(-1 2)',
  sleep: 'translate(21 41) scale(.87 .88)',
  jump: 'translate(1 -11)',
};

const WALK_LEG_PAIRS = [
  { far: true, y: 111, legs: [{ x: 61, offset: false }, { x: 113, offset: true }] },
  { far: false, y: 113, legs: [{ x: 72, offset: true }, { x: 121, offset: false }] },
];

const props = defineProps({
  pose: {
    type: String,
    default: 'wave',
    validator: (value) => VALID_POSES.includes(value),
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
const isWalk = computed(() => activePose.value === 'walk');
const isSleep = computed(() => activePose.value === 'sleep');
const isJump = computed(() => activePose.value === 'jump');
const seatOffset = computed(() => ({ wave: -3, sit: -13 })[activePose.value] ?? 0);
const svgWidth = computed(() => {
  const n = Number(props.size);
  return Number.isFinite(n) && n > 0 ? n : 96;
});
const svgHeight = computed(() => (isPeek.value ? (svgWidth.value * 112) / 160 : svgWidth.value));
const viewBox = computed(() => (isPeek.value ? '0 0 160 112' : '0 0 160 160'));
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
    <ellipse
      v-if="!isPeek"
      class="dog-shadow"
      cx="80"
      cy="146"
      :rx="isJump ? 36 : isWalk || isSleep || activePose === 'sit' ? 56 : 45"
      ry="5"
    />

    <!-- 원본 보행 도안을 반전해 오른쪽을 기본 방향으로 맞춘다. -->
    <g v-if="isWalk" class="dog-walk" transform="translate(160 0) scale(-1 1)">
      <g class="dog-walk-bob">
        <template v-for="{ far, y, legs } in WALK_LEG_PAIRS" :key="y">
          <g v-if="!far">
            <g class="dog-tail dog-walk-tail">
              <path class="dog-fur dog-ink" d="M111 107Q119 104 120 94Q122 84 130 79Q138 74 146 80Q151 84 148 88Q145 91 142 88Q139 85 136 88Q133 90 135 96Q138 108 127 113Q119 117 111 113Z" />
              <path class="dog-shade" d="M119 110Q131 108 130 97Q128 89 134 84Q139 79 144 84L147 87Q144 89 142 87Q139 84 135 87Q131 90 134 98Q136 109 125 112L115 113Z" />
            </g>
            <path class="dog-fur dog-ink" d="M58 80Q68 76 83 82Q99 79 111 86Q126 89 127 102Q127 113 116 118Q108 125 98 120Q87 126 77 120Q63 124 54 113Q47 108 51 92Z" />
            <path class="dog-shade" d="M54 104Q71 115 85 113Q99 117 114 107Q122 105 125 100Q127 113 115 117Q107 123 98 119Q87 124 77 119Q63 123 55 112Z" />
          </g>
          <g v-for="{ x, offset } in legs" :key="x" :transform="`translate(${x} ${y})`">
            <g class="dog-walk-leg" :class="{ 'dog-walk-leg-offset': offset }">
              <path :class="far ? 'dog-shade' : 'dog-fur'" class="dog-ink" d="M-7-5Q-11 5-9 15Q-14 18-12 23Q-10 27-2 26Q7 26 8 21L7 8L9-6" />
              <path class="dog-detail" d="M-7 20L-6 23M-2 20L-1 23" />
            </g>
          </g>
        </template>
        <g class="dog-scarf" transform="translate(3 4) scale(.76 .94)">
          <path class="dog-ink" fill="#c93449" d="M95 91Q100 95 110 96L107 101L114 105Q104 109 95 101Z" />
          <path class="dog-scarf-band dog-ink" d="M49 85Q72 95 104 85L104 94Q91 100 72 100L64 105L60 98Q53 96 49 93Z" />
        </g>
        <path class="dog-fur dog-ink" d="M37 46Q39 41 46 41Q48 36 54 39L58 33Q61 35 61 40Q66 36 70 39L69 42Q81 41 84 51Q88 54 87 65L82 77Q80 93 64 94Q55 98 46 92Q38 95 32 87Q22 87 20 79Q16 73 22 66L28 63Q27 53 37 46Z" />
        <path class="dog-shade" d="M22 78Q28 82 35 80Q40 87 48 87Q55 94 70 89Q65 98 47 91Q39 94 33 86Q25 87 22 78Z" />
        <g class="dog-ear dog-walk-ear">
          <path class="dog-fur dog-ink" d="M70 48Q78 43 85 51Q93 57 91 67Q95 75 89 81Q86 90 77 88Q69 87 67 80Q65 73 68 63Q70 58 70 48Z" />
          <path class="dog-shade" d="M71 61Q72 77 79 80Q85 85 91 76Q89 87 80 87Q71 87 69 79Q67 74 71 61Z" />
          <path class="dog-detail" d="M79 55Q84 59 85 68" />
        </g>
        <g transform="translate(48 62) scale(.83)">
          <g class="dog-eye">
            <ellipse class="dog-nose" rx="7.1" ry="7.9" />
            <circle cx="-2.1" cy="-2.7" r="2.1" fill="#fff" />
            <circle cx="2.6" cy="2.2" r=".9" fill="#b3c9e1" />
          </g>
        </g>
        <path d="M29 59Q33 57 34 63" class="dog-mouth" />
        <path class="dog-fur" d="M23 68Q27 61 35 65Q44 67 42 75Q40 83 32 82Q22 82 19 76Z" />
        <path class="dog-nose" d="M17 69Q20 64 29 66Q34 68 31 72Q29 76 24 78Q18 76 17 69Z" />
        <path class="dog-mouth" d="M24 76Q29 82 34 78" />
      </g>
    </g>

    <g v-else class="dog-action">
      <g :transform="isJump ? 'translate(8 25) scale(.9)' : undefined">
        <g v-if="!isPeek" :transform="TAIL_POSITION[activePose]">
          <g class="dog-tail">
            <path class="dog-fur dog-ink" d="M106 119Q114 116 115 106Q117 96 125 91Q133 86 141 92Q146 96 143 100Q140 103 137 100Q134 97 131 100Q128 102 130 108Q133 120 122 125Q114 129 106 125Z" />
            <path class="dog-shade" d="M114 122Q126 120 125 109Q123 101 129 96Q134 91 139 96L142 99Q139 101 137 99Q134 96 130 99Q126 102 129 110Q131 121 120 124L110 125Z" />
          </g>
        </g>

        <g v-if="isSleep">
          <path class="dog-fur dog-ink" d="M57 101Q68 98 79 101Q89 94 104 100Q116 98 125 106Q133 112 132 121Q138 130 130 138Q125 142 116 140Q108 145 96 141L55 143Q41 142 38 134Q34 123 42 116Z" />
          <path class="dog-shade" d="M62 128Q80 137 93 129Q108 134 119 127Q126 125 130 119Q131 125 133 128Q134 140 116 139Q109 143 96 140L55 142Q44 140 40 134Z" />
          <path class="dog-fur dog-ink" d="M44 128Q30 128 28 135Q26 143 38 144L58 143Q64 143 65 137M91 127Q103 127 106 133Q112 142 101 144L77 143Q72 142 73 137" />
          <path class="dog-detail" d="M34 137L35 141M42 138L42 141M98 138L98 141" />
        </g>
        <g v-else-if="isJump" class="dog-jump-body">
          <path class="dog-fur dog-ink" d="M59 89Q51 93 50 104Q48 114 55 120Q47 126 51 132Q53 136 61 135Q70 135 72 128Q81 132 89 128Q92 135 101 135Q108 135 109 129Q110 124 103 120Q114 105 102 94L94 88Z" />
          <path class="dog-shade" d="M55 114Q67 121 78 119Q95 123 104 112Q104 118 102 121Q108 126 107 130Q105 135 98 133Q91 132 89 127Q82 131 72 127Q68 135 58 134Q52 133 52 128Q54 132 60 129Q64 128 65 124Q58 121 55 114Z" />
        </g>
        <g v-else-if="!isPeek" :transform="`translate(${seatOffset} 0)`">
          <path class="dog-fur dog-ink" d="M61 86Q51 93 50 104Q46 115 52 124Q47 130 52 137Q55 141 65 139L104 140Q119 141 120 132Q120 127 115 124Q117 115 109 107Q103 90 94 87Z" />
          <path class="dog-shade" d="M106 109Q114 115 113 125Q119 128 118 133Q115 140 104 138L63 138Q52 140 52 133Q58 136 63 131Q67 128 68 119Q83 126 95 118Q102 116 106 109Z" />
          <g v-for="x in [68, 95]" :key="x" :transform="`translate(${x} 134)`">
            <path class="dog-fur dog-ink" d="M-7-20Q-10-12-10-6Q-15-2-11 5Q-8 9 0 8Q11 9 12 2Q13-3 8-7L7-20" />
            <path class="dog-detail" d="M-5 2Q-6 4-5 6M2 2Q1 4 2 6" />
          </g>
        </g>

        <!-- 정면 포즈가 솜털 얼굴과 스카프를 공유한다. -->
        <g :transform="HEAD_POSITION[activePose]">
          <g class="dog-head">
            <g class="dog-scarf">
              <path class="dog-ink dog-scarf-tip" fill="#c93449" d="M95 91Q100 95 110 96L107 101L114 105Q104 109 95 101Z" />
              <path class="dog-scarf-band dog-ink" d="M49 85Q72 95 104 85L104 94Q91 100 72 100L64 105L60 98Q53 96 49 93Z" />
            </g>
            <path class="dog-fur dog-ink" d="M48 36Q48 27 57 25Q57 20 66 20Q69 15 76 17L80 11Q83 13 83 19Q88 14 92 17L91 21Q100 19 104 25Q114 26 115 37L116 59Q121 71 112 80Q108 88 100 88Q93 96 80 93Q70 96 62 90Q50 90 46 81Q36 74 43 60Z" />
            <path class="dog-shade" d="M46 56Q47 68 53 73Q59 85 77 86Q96 88 108 77L115 66Q118 75 109 82Q105 87 99 87Q91 94 80 92Q70 94 62 89Q52 89 47 80Q39 74 43 65Z" />
            <g class="dog-ear dog-ear-left">
              <path class="dog-fur dog-ink" d="M54 32Q45 26 36 33Q27 37 28 48L25 53L29 53Q23 62 29 67Q28 72 34 74Q37 80 44 77Q51 74 49 64Q49 56 53 47Q56 38 54 32Z" />
              <path class="dog-shade" d="M29 61Q32 69 38 67Q42 66 43 59Q45 49 51 43Q45 55 48 65Q49 74 42 76Q35 76 34 72Q28 71 30 66Z" />
              <path class="dog-detail" d="M34 57Q38 50 41 41" />
            </g>
            <g class="dog-ear dog-ear-right">
              <path class="dog-fur dog-ink" d="M107 32Q116 26 124 34Q134 40 132 48L136 55L132 55Q137 63 131 68Q132 74 125 76Q122 81 115 77Q108 74 110 64Q110 55 107 48Q103 38 107 32Z" />
              <path class="dog-shade" d="M109 44Q116 49 117 61Q120 72 130 65L130 69Q130 73 124 75Q120 79 116 76Q111 73 111 65Q112 56 109 44Z" />
              <path class="dog-detail" d="M125 58Q123 49 119 43" />
            </g>
            <path class="dog-detail" d="M65 34Q67 29 72 27M75 35Q78 30 80 22M85 33Q88 28 93 28" />
            <g v-for="x in [62, 98]" :key="x" :transform="`translate(${x} 55)`">
              <g class="dog-eye">
                <ellipse class="dog-nose" rx="7.1" ry="7.9" />
                <circle cx="-2.1" cy="-2.7" r="2.1" fill="#fff" />
                <circle cx="2.6" cy="2.2" r=".9" fill="#b3c9e1" />
              </g>
              <path v-if="isSleep" class="dog-eye-closed dog-mouth" d="M-7 0Q0 8 7 0" />
            </g>
            <path class="dog-shade" d="M80 64Q75 61 70 62Q58 61 53 68Q46 71 48 78Q52 87 65 88Q73 91 80 87Q87 92 95 88Q108 87 112 78Q113 71 107 68Q102 61 91 62Q85 61 80 64Z" />
            <path class="dog-fur" d="M80 65Q74 59 69 61Q59 60 55 67Q48 70 50 77Q56 84 66 83Q75 86 80 80Q86 86 94 83Q105 84 110 77Q112 71 106 67Q101 60 92 61Q86 59 80 65Z" />
            <template v-if="isJump">
              <path class="dog-jump-smile dog-nose" d="M66 76Q80 83 94 76Q92 91 80 92Q68 91 66 76Z" />
              <path d="M72 88Q80 82 88 88Q81 94 72 88Z" fill="#f98191" />
            </template>
            <path v-else class="dog-mouth" d="M80 74V79Q76 84 72 80M80 79Q84 84 88 80" />
            <path class="dog-nose" d="M70 69Q69 63 80 62Q91 62 90 69Q89 74 82 77Q80 78 78 77Q71 74 70 69Z" />
            <path fill="#4f576b" d="M73 67Q77 63 84 65Q85 67 80 67Q76 67 74 69Q72 69 73 67Z" />
          </g>
        </g>

        <g v-if="activePose === 'wave'" class="dog-wave-paw">
          <path class="dog-fur dog-ink" d="M97 106Q104 99 111 88Q109 84 111 80Q114 75 118 78Q122 73 126 77Q132 76 134 81Q138 83 136 89Q134 95 127 97Q118 115 107 121" />
          <path class="dog-detail" d="M115 86Q115 90 119 91M122 82L124 86M129 84L130 87" />
        </g>
        <g v-else-if="isPeek" class="dog-peek-paws">
          <g v-for="x in [43, 99]" :key="x" :transform="`translate(${x} 103)`">
            <path class="dog-fur dog-ink" d="M0 0Q-1-7 6-9Q12-11 17-6Q22-2 18 5Q15 9 10 7Q5 10 1 6Q-1 4 0 0Z" />
            <path class="dog-detail" d="M6 1V5M12 1V5" />
          </g>
        </g>
        <g v-else-if="activePose === 'lost'" class="dog-prop-map">
          <path class="dog-ink" fill="#fff6cf" d="M47 105L66 110L87 104L111 110L107 137L86 131L66 137L49 132Z" />
          <path d="M66 111V135M87 106L86 130" fill="none" stroke="#ccad6c" stroke-width="1.5" />
          <path d="M57 121Q64 114 73 123Q81 128 97 119" fill="none" stroke="#365da1" stroke-width="1.7" stroke-dasharray="2.4 2.7" stroke-linecap="round" />
          <circle cx="99" cy="118" r="3.3" class="dog-scarf-band dog-ink" />
          <path class="dog-fur dog-ink" d="M48 113Q55 113 55 119Q57 124 52 126Q48 130 44 126Q39 123 43 116ZM111 116Q116 118 117 123Q117 129 111 130Q107 130 105 126Q102 126 102 121Q103 115 111 116Z" />
          <path class="dog-detail" d="M47 119L49 122M109 122L107 125" />
        </g>
        <template v-else-if="isJump">
          <g v-for="side in ['left', 'right']" :key="side" :transform="side === 'right' ? 'translate(160 0) scale(-1 1)' : undefined">
            <g class="dog-jump-paw">
              <path class="dog-fur dog-ink" d="M58 104Q46 107 37 99Q28 101 23 95Q18 90 23 86Q22 79 28 78Q32 74 37 79Q42 77 46 82L49 89Q54 93 61 91" />
              <path class="dog-detail" d="M27 86L30 89M35 83L38 86" />
            </g>
          </g>
        </template>
      </g>
    </g>

    <path v-if="activePose === 'wave'" class="dog-wave-lines" d="M132 67Q137 69 139 74M141 63Q146 67 148 73" />
    <g v-else-if="activePose === 'sit'" class="dog-prop-carrier">
      <path class="dog-go dog-ink" d="M118 109V103Q118 101 120 101H130Q132 101 132 103V109H128V105H122V109Z" />
      <path class="dog-nose dog-ink" d="M112 136V142Q115 146 119 142V136ZM131 136V142Q135 146 138 142V136Z" />
      <rect class="dog-case dog-ink" x="104" y="108" width="41" height="32" rx="7" />
      <path d="M113 114V134M135 114V134" fill="none" stroke="#8eaff5" stroke-width="1.7" />
      <rect class="dog-go dog-ink" x="120" y="116" width="9" height="7" rx="2" transform="rotate(10 124 119)" />
    </g>
    <g v-else-if="activePose === 'lost'" class="dog-lost-mark">
      <path d="M139 37Q141 32 146 33Q152 34 151 39Q150 42 146 44L145 47" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" />
      <circle cx="144.4" cy="51.6" r="1.45" fill="currentColor" />
    </g>
    <g v-else-if="activePose === 'think'" class="dog-thought-bubble">
      <circle class="dog-fur dog-ink" cx="117" cy="52" r="2.7" />
      <path class="dog-ink" fill="#fff6cf" d="M117 35Q115 27 122 24Q125 17 134 19Q145 17 149 24Q155 26 153 34Q153 42 143 43Q137 48 131 43Q119 45 117 35Z" />
      <circle v-for="x in [127.5, 135, 142.5]" :key="x" class="dog-dot dog-nose" :cx="x" cy="32" r="1.7" />
    </g>
    <g v-else-if="isSleep" class="dog-sleep-marks">
      <path class="dog-sleep-z" d="M91 73H98L91 80H98" />
      <path class="dog-sleep-z" d="M105 58H113L105 67H113" />
      <path class="dog-sleep-z" d="M120 40H131L120 52H131" />
    </g>
  </svg>
</template>

<style scoped>
.mascot-dog {
  display: inline-block;
  flex-shrink: 0;
  vertical-align: middle;
  pointer-events: none;
}
.pose-peek { overflow: hidden; }

.dog-ink {
  stroke: #182849;
  stroke-width: 2.25;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.dog-detail {
  fill: none;
  stroke: #c5d2e7;
  stroke-width: 1.45;
  stroke-linecap: round;
}
.dog-fur { fill: #fff; }
.dog-shade { fill: #e8eef8; }
.dog-nose { fill: #141927; }
.dog-scarf-band { fill: #e54b56; }
.dog-go { fill: var(--go, #ffdf57); }
.dog-case { fill: var(--case, #174bc4); }
.dog-shadow { fill: #52789e; opacity: .14; }
.dog-mouth {
  fill: none;
  stroke: #39435a;
  stroke-width: 1.7;
  stroke-linecap: round;
}
.dog-wave-lines,
.dog-sleep-marks {
  fill: none;
  stroke: #2872c3;
  stroke-width: 2;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.dog-lost-mark { color: var(--case, #174bc4); }

.dog-ear-left { transform-origin: 49px 36px; }
.dog-ear-right { transform-origin: 110px 37px; }
.dog-walk-ear { transform-origin: 72px 51px; }
.dog-eye { transform-box: fill-box; transform-origin: center; }
/* 자는 포즈는 움직임을 멈춰도 눈을 감고 있다 */
.pose-sleep .dog-eye { display: none; }
.dog-tail { transform-origin: 110px 116px; }
.dog-walk-tail { transform-origin: 115px 104px; }
.dog-scarf-tip { transform-origin: 98px 94px; }
.pose-peek .dog-scarf {
  transform-origin: 80px 85px;
  transform: translateY(-5px) scale(.88, .69);
}
.dog-wave-paw { transform-origin: 102px 113px; }
.pose-lost .dog-head { transform: rotate(-6deg); transform-origin: 80px 86px; }
.pose-think .dog-head { transform: rotate(-16deg); transform-origin: 76px 87px; }
.pose-sleep .dog-action { transform-origin: 82px 143px; }
.pose-jump .dog-action { transform-origin: 80px 146px; }
.pose-jump .dog-shadow { transform-origin: 80px 146px; }
.dog-jump-paw { transform-origin: 57px 101px; }

.is-animated .dog-eye { animation: blink 4.6s ease-in-out infinite; }
.is-animated .dog-ear { animation: ear 3.6s ease-in-out infinite; }
.is-animated .dog-ear-right { animation-direction: reverse; animation-delay: -.36s; }
.is-animated .dog-tail { animation: wag 1.1s ease-in-out infinite; }
.is-animated .dog-scarf-tip { animation: wag 1.6s ease-in-out infinite reverse; }
.is-animated .dog-wave-paw { animation: wave 2.75s ease-in-out infinite; }
.is-animated .dog-lost-mark { animation: bob 2.6s ease-in-out infinite; }
.is-animated .dog-dot { animation: dot 2s ease-in-out infinite; }
.is-animated .dog-dot:nth-of-type(3) { animation-delay: .23s; }
.is-animated .dog-dot:nth-of-type(4) { animation-delay: .46s; }
.is-animated.pose-peek .dog-head { animation: bob 3.9s ease-in-out infinite; }
.is-animated.pose-lost .dog-head { animation: look 3.8s ease-in-out infinite; }
.is-animated.pose-think .dog-head { animation: think 3.5s ease-in-out infinite; }
.is-animated .dog-walk-bob { animation: bob .72s ease-in-out infinite; }
.is-animated .dog-walk-leg { animation: stride .72s ease-in-out infinite; }
.is-animated .dog-walk-leg-offset { animation-delay: -.36s; }
.is-animated.pose-sleep .dog-action { animation: breathe 3.5s ease-in-out infinite; }
.is-animated .dog-sleep-z { animation: drift 3s ease-in-out infinite; }
.is-animated .dog-sleep-z:nth-child(2) { animation-delay: -2.5s; }
.is-animated .dog-sleep-z:nth-child(3) { animation-delay: -2s; }
.is-animated.pose-jump .dog-action { animation: jump 2.2s ease-in-out infinite; }
.is-animated.pose-jump .dog-shadow { animation: jump-shadow 2.2s ease-in-out infinite; }
.is-animated .dog-jump-paw { animation: jump-paw 2.2s ease-in-out infinite; }
.is-animated.pose-jump .dog-ear { animation: jump-ear 2.2s ease-in-out infinite; }
.is-animated.pose-jump .dog-ear-right { --ear-direction: -1; }

@keyframes blink {
  0%, 43%, 49%, 93%, 99%, 100% { transform: scaleY(1); }
  46%, 96% { transform: scaleY(.12); }
}
@keyframes ear {
  0%, 100% { transform: rotate(-3deg); }
  50% { transform: rotate(4deg); }
}
@keyframes wag {
  0%, 100% { transform: rotate(-8deg); }
  50% { transform: rotate(9deg); }
}
@keyframes wave {
  0%, 50%, 100% { transform: rotate(-4deg); }
  12%, 36% { transform: rotate(13deg); }
  24%, 44% { transform: rotate(-9deg); }
}
@keyframes bob {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-2px); }
}
@keyframes look {
  0%, 100% { transform: rotate(-6deg); }
  48%, 68% { transform: rotate(7deg); }
}
@keyframes think {
  0%, 100% { transform: rotate(-12deg); }
  48%, 70% { transform: rotate(-22deg); }
}
@keyframes dot {
  0%, 100% { opacity: .45; }
  45%, 67% { opacity: 1; }
}
@keyframes stride {
  0%, 100% { transform: rotate(24deg); }
  27% { transform: translateY(-2px) rotate(0); }
  50% { transform: rotate(-24deg); }
}
@keyframes breathe {
  0%, 100% { transform: scaleY(1); }
  50% { transform: scaleY(1.045); }
}
@keyframes drift {
  0%, 100% { transform: translateY(3px); opacity: .55; }
  52% { transform: translateY(-3px); opacity: 1; }
}

/* 웅크리기, 도약, 착지에 앞발과 귀를 맞춘다. */
@keyframes jump {
  0%, 66%, 100% { transform: none; }
  13% { transform: scale(1.12, .88); }
  24% { transform: translateY(-20px) scale(.94, 1.06); }
  36% { transform: translateY(-30px); }
  53% { transform: none; }
  57% { transform: scale(1.07, .93); }
}
@keyframes jump-paw {
  0%, 62%, 100% { transform: none; }
  13% { transform: rotate(-14deg); }
  29%, 40% { transform: rotate(48deg); }
  53% { transform: rotate(4deg); }
}
@keyframes jump-ear {
  0%, 67%, 100% { transform: none; }
  13% { transform: rotate(calc(-10deg * var(--ear-direction, 1))); }
  28% { transform: rotate(calc(44deg * var(--ear-direction, 1))); }
  38% { transform: rotate(calc(28deg * var(--ear-direction, 1))); }
  47% { transform: rotate(calc(38deg * var(--ear-direction, 1))); }
  57% { transform: rotate(calc(-8deg * var(--ear-direction, 1))); }
}
@keyframes jump-shadow {
  0%, 53%, 100% { transform: none; opacity: .14; }
  36% { transform: scaleX(.62); opacity: .08; }
}

html[data-mascot-rest="1"] .mascot-dog * {
  animation: none !important;
}

@media (prefers-reduced-motion: reduce) {
  .mascot-dog * { animation: none !important; }
}
</style>
