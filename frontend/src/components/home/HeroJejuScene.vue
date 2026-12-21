<script setup>
defineProps({
  driving: { type: Boolean, default: false },
  paused: { type: Boolean, default: false },
});
</script>

<template>
  <svg
    class="carrier-island jeju-scene"
    :class="{ 'is-driving': driving, 'is-paused': paused }"
    xmlns="http://www.w3.org/2000/svg"
    viewBox="0 0 580 460"
    preserveAspectRatio="xMidYMid slice"
    role="img"
    aria-label="한라산과 등대가 보이는 제주 해안도로, 귤을 실은 주황 자동차에서 강아지가 바람을 맞는다"
  >
    <defs>
      <linearGradient id="jeju-sky" x2="0" y2="1">
        <stop stop-color="#38bbfa" />
        <stop offset="1" stop-color="#b7f5f6" />
      </linearGradient>
      <linearGradient id="jeju-sea" x2="0" y2="1">
        <stop stop-color="#087acb" />
        <stop offset=".52" stop-color="#00c4d1" />
        <stop offset="1" stop-color="#8ff3d0" />
      </linearGradient>
      <linearGradient id="jeju-car" x2=".25" y2="1">
        <stop stop-color="#ff9742" />
        <stop offset=".52" stop-color="#ff6527" />
        <stop offset="1" stop-color="#e7441e" />
      </linearGradient>
      <radialGradient id="jeju-beacon" cx="50%" cy="50%" r="50%">
        <stop offset="0%" stop-color="#fff8b0" stop-opacity=".95" />
        <stop offset="55%" stop-color="#ffdd5f" stop-opacity=".42" />
        <stop offset="100%" stop-color="#ffdd5f" stop-opacity="0" />
      </radialGradient>
      <g id="jeju-foam" fill="#f7ffff">
        <path d="M0 0q30-6 68-1L36 2zM74 1l15-2-5 3zM19 6l30-1-8 3z" />
      </g>
      <g id="jeju-citrus">
        <circle r="19" fill="#f26a0e" />
        <circle cx="-2" cy="-3" r="17" fill="#ffae12" />
        <ellipse cx="-8" cy="-10" rx="5" ry="3" transform="rotate(-20 -8 -10)" fill="#ffe891" />
        <path fill="#076247" d="M0-16q13-17 29-9Q16-12 0-16" />
        <path stroke="#763e25" stroke-width="3" d="m0-14-4-10" />
      </g>
      <g id="jeju-bush">
        <path d="M-48 26q-4-24 16-29-4-32 28-22Q13-54 31-24q23-10 23 14 30 1 14 37z" fill="#08634d" />
        <path d="M-47 13q6-20 20-11-8-29 18-18 9-24 28-7 23-6 20 14L8-1-4 9l-16-2-2 8z" fill="#19a658" />
        <path d="M-30-5q10-2 14 8-10 3-14-8M2-18q8 0 8 9-11-1-8-9" fill="#afe23d" />
      </g>
      <g id="jeju-flower">
        <path d="M0-4C-13-15-19 2-7 3-21 10-4 20 0 8 6 22 20 8 8 4 23-1 10-14 4-6 7-20-10-19 0-4" fill="#fff8d7" />
        <circle r="4" fill="#ffb300" />
      </g>
      <!-- 반복 타일용 그룹 (이음새 없는 2벌 순환) -->
      <g id="jeju-clouds-tile" fill="#fffef4">
        <path d="M-12 143q-14-14-6-32-10-18 6-34 28-14 41 3 20-12 26 13 22-4 26 16l10 8-55 3 29 11z" />
        <path d="M341 134q6-19 34-18 18-29 49-6 20-5 33 12 26-9 46 9l41 4-180 4-46-2z" />
        <path d="M460 88q38-8 48-23 17-23 47-8 9-24 42-24 20 0 23 22 14 6 9 23l-17 14z" />
      </g>
      <g id="jeju-foam-tile">
        <use href="#jeju-foam" x="321" y="239" />
        <use href="#jeju-foam" x="26" y="229" />
        <use href="#jeju-foam" x="225" y="255" />
        <use href="#jeju-foam" x="145" y="278" />
        <use href="#jeju-foam" x="356" y="276" />
        <use href="#jeju-foam" transform="translate(223 211) scale(.58)" />
        <use href="#jeju-foam" transform="translate(299 225) scale(.42)" />
        <use href="#jeju-foam" transform="translate(88 257) scale(.64)" />
      </g>
      <path id="jeju-dash-unit" d="M-10 449l175-28.6" stroke="#fffbe1" stroke-width="7" fill="none" />
      <g id="jeju-roadside-tile">
        <path d="M34 318v27M114 309v28M245 295v26M375 278v26M505 261v25M550 254v26" stroke="#fcf4d5" stroke-width="9" />
        <use href="#jeju-bush" transform="translate(547 239) scale(1.15)" />
        <use href="#jeju-citrus" transform="translate(526 236) scale(.86)" />
        <use href="#jeju-citrus" transform="translate(556 252) scale(.82)" />
        <use href="#jeju-flower" transform="translate(504 252) scale(.86)" />
        <use href="#jeju-bush" x="31" y="311" />
        <use href="#jeju-bush" transform="translate(8 279) scale(.75)" />
        <use href="#jeju-citrus" transform="translate(24 304) scale(.86)" />
        <use href="#jeju-citrus" transform="translate(52 318) scale(.78)" />
        <use href="#jeju-flower" transform="translate(68 328) scale(.84)" />
      </g>
      <!-- 차 바퀴 아래쪽(y >= 440)에만 놓이는 낮은 전경 풀·꽃 -->
      <g id="jeju-fg-tile">
        <path d="M-10 468q12-26 36-20 18-16 42-4 20-12 40 8 16-8 26 16z" fill="#08634d" />
        <path d="M-4 468q14-18 32-12 18-12 38-2 16-8 34 14z" fill="#19a658" />
        <path d="M388 468q14-22 36-18 22-18 50-4 22-16 46 2 20-10 38 20z" fill="#08634d" />
        <path d="M398 468q16-14 34-10 20-14 44-2 18-12 40 2 14-6 28 10z" fill="#19a658" />
        <path d="M22 456q10-4 16 4-10 2-16-4M452 454q10-4 16 4-10 2-16-4" fill="#afe23d" />
        <use href="#jeju-flower" transform="translate(54 452) scale(.68)" />
        <use href="#jeju-flower" transform="translate(102 454) scale(.62)" />
        <use href="#jeju-flower" transform="translate(424 452) scale(.68)" />
        <use href="#jeju-flower" transform="translate(494 450) scale(.68)" />
        <use href="#jeju-flower" transform="translate(542 453) scale(.64)" />
      </g>
    </defs>

    <!-- 하늘·태양 (원경 고정) -->
    <path fill="url(#jeju-sky)" d="M0 0h580v245H0z" />
    <circle cx="450" cy="97" r="58" fill="#fff7a5" />
    <g transform="translate(450 97)">
      <circle class="jeju-sun-ring" cx="0" cy="0" r="66" stroke="#fffcd0" fill="none" opacity=".6" stroke-width="2" stroke-dasharray="2 9" />
    </g>

    <!-- 구름 (열림 전 은은한 흐름 → 추격·주행 시 느린 패럴랙스 순환) -->
    <g class="jeju-clouds-idle">
      <g class="jeju-clouds-loop">
        <use href="#jeju-clouds-tile" x="0" y="0" />
        <use class="jeju-tile-clone" href="#jeju-clouds-tile" x="660" y="0" />
      </g>
    </g>

    <!-- 원경: 한라산 (카메라 추격 시 아주 느린 패럴랙스) -->
    <g class="jeju-far-parallax">
      <path d="M-24 195q59-8 90-21l37-9 53-29 32-6 30-18 33 1 11 8 32 5 49 28 31 5 57 31 190-12v12z" fill="#428cc0" />
      <path d="m128 155 39-18 21-7 30-18 33 1 20 13-29-4-30 21 7-15-42 18 18-12z" fill="#a1dcd9" />
      <path d="M-12 207v-28l68-26 38 8 22-4 65 27q61 1 109-22 35-15 78 6 37 13 55 7 64-47 157-31l64 6v68z" fill="#129a8e" />
      <path d="M-25 198q37-37 85-31l59 10 13 8 51 4 52 12z" fill="#87ce5a" />
    </g>

    <!-- 바다 바탕 -->
    <path d="M-20 195h620v181H-20z" fill="url(#jeju-sea)" />
    <path d="M-20 195h620" stroke="#e3ffff" stroke-width="3" />

    <!-- 중경: 해안 마을·등대·오른쪽 곶 (카메라 추격 시 중간 패럴랙스) -->
    <g class="jeju-mid-parallax">
      <path d="M-24 178q77-6 107 10l42 3 31 16 54 12-24 4H-24z" fill="#175567" />
      <path d="m-24 180 96 5 81 23-36-1-34-10-25 3-82-4z" fill="#47b44c" />

      <g fill="#fffce2">
        <path d="M87 178h21v14H87zM118 185h17v12h-17zM52 172h23v15H52z" />
        <path d="m82 180 16-10 15 10zm32 7 13-9 13 9zm-67-12 17-12 16 12z" fill="#ff633e" />
      </g>

      <!-- 등대 + 은은한 등대 빛 깜빡임 -->
      <g transform="translate(459 108)">
        <g class="jeju-lighthouse-beam" aria-hidden="true">
          <path d="M-2 17 L-64 3 L-64 31 Z" fill="url(#jeju-beacon)" opacity=".45" />
          <path d="M-2 17 L58 4 L58 30 Z" fill="url(#jeju-beacon)" opacity=".35" />
          <circle cx="-2" cy="17" r="22" fill="url(#jeju-beacon)" />
        </g>
        <path fill="#fffadd" d="M-15 86-9 24H9l15 62z" />
        <path fill="#e3c38c" d="M5 24h6l12 62H9z" />
        <path fill="#e7352c" d="M-10 27h22l3 17h-27zM-15 63h34l4 21h-39zM-15 11 0 0l16 11z" />
        <path fill="#193d58" d="M-9 11h19v14H-9zM-18 22h36v5h-36zM-5 49h5v8h-5z" />
        <path fill="#ffdd5f" d="M-6 13h8v8h-8z" />
        <path d="M0 2V-8" stroke="#143d5c" stroke-width="3" />
      </g>

      <!-- 오른쪽 곶 (패럴랙스 이동 여유분 확보) -->
      <path fill="#134960" d="m354 235 22-18 28-4 19-21 37-8 48-9 25-15 47-4 64-4v96l-144 10-54-20z" />
      <path fill="#85cc39" d="m375 220 41-24 36-14 51-8 77-29 64-8v46l-161 21-42-2z" />
      <path fill="#237178" d="m383 229 12-7 34-6-19 12 37-6 14-14 34-2-10 12 34-13-15 25 76-17 64-8v28l-170-1-31 5z" />
    </g>

    <!-- 바다 물결 (중간 속도 패럴랙스 순환, 추격 가속 포함 3벌 커버) -->
    <g class="jeju-foam-surge">
      <g class="jeju-foam-loop">
        <use href="#jeju-foam-tile" x="0" y="0" />
        <use class="jeju-tile-clone" href="#jeju-foam-tile" x="600" y="0" />
        <use class="jeju-tile-clone" href="#jeju-foam-tile" x="1200" y="0" />
      </g>
    </g>

    <!-- 돛단배 (바다 위 천천히 이동) -->
    <g class="jeju-boat-loop">
      <g transform="translate(65 2)">
        <g class="jeju-boat">
          <path d="m319 206-24 35h24zm4 9v26h16z" fill="#fffcdf" />
          <path d="M292 244h52l-8 6h-36z" fill="#ff5729" />
          <path d="M321 205v38" stroke="#244066" stroke-width="2" />
        </g>
      </g>
      <g class="jeju-tile-clone" transform="translate(745 2)">
        <g class="jeju-boat">
          <path d="m319 206-24 35h24zm4 9v26h16z" fill="#fffcdf" />
          <path d="M292 244h52l-8 6h-36z" fill="#ff5729" />
          <path d="M321 205v38" stroke="#244066" stroke-width="2" />
        </g>
      </g>
    </g>

    <!-- 새 3마리 (날갯짓 + 이동) -->
    <g transform="translate(349 58)" fill="none" stroke="#153f72" stroke-width="3.6" stroke-linecap="round">
      <g class="jeju-bird jeju-bird-1">
        <g transform="translate(19 9)">
          <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
          <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
        </g>
      </g>
    </g>
    <g transform="translate(388 77) scale(.57)" fill="none" stroke="#153f72" stroke-width="3.6" stroke-linecap="round">
      <g class="jeju-bird jeju-bird-2">
        <g transform="translate(19 9)">
          <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
          <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
        </g>
      </g>
    </g>
    <g transform="translate(325 90) scale(.61)" fill="none" stroke="#153f72" stroke-width="3.6" stroke-linecap="round">
      <g class="jeju-bird jeju-bird-3">
        <g transform="translate(19 9)">
          <path class="jeju-wing-l" d="M-19 -7q11-4 19 7" />
          <path class="jeju-wing-r" d="M0 0q3-12 16-14" />
        </g>
      </g>
    </g>

    <!-- JEJU 레터링 (멀리 고정) -->
    <g transform="translate(96 55) rotate(-10)">
      <text x="0" y="67" font-family="Arial Black,Arial,sans-serif" font-weight="1000" font-size="86" letter-spacing="-5" stroke="#1762af" stroke-linejoin="round" stroke-width="11" fill="#1762af">JEJU</text>
      <text y="61" font-family="Arial Black,Arial,sans-serif" font-weight="1000" font-size="86" letter-spacing="-5" stroke="#fffef1" stroke-width="4" fill="#fffef1">JEJU</text>
    </g>

    <!-- 해안도로 바탕·경계선·가드레일 가로대 -->
    <path d="M-10 329q157-30 297-26l293-53v210H0" fill="#ffdf93" />
    <path d="m0 355 580-77v182H0" fill="#53769a" />
    <path d="m0 367 580-80" stroke="#fffbe1" stroke-width="7" />

    <!-- 도로 중앙 점선 (원형 + translate(408, -66.64) 정수 배수 배치, 이동량과 일치) -->
    <g class="jeju-dash-surge">
      <g class="jeju-dash-loop">
        <use href="#jeju-dash-unit" />
        <use href="#jeju-dash-unit" transform="translate(408 -66.64)" />
        <use class="jeju-tile-clone" href="#jeju-dash-unit" transform="translate(816 -133.28)" />
        <use class="jeju-tile-clone" href="#jeju-dash-unit" transform="translate(1224 -199.92)" />
        <use class="jeju-tile-clone" href="#jeju-dash-unit" transform="translate(1632 -266.56)" />
      </g>
    </g>

    <!-- 가드레일 상단 레일 -->
    <path d="M-10 325q97-15 228-23l376-52" fill="none" stroke="#fffbe2" stroke-width="10" />

    <!-- 가드레일 기둥·도로변 풀숲 (기울기 일치 순환, 주기 640px, 추격 가속 포함 3벌 커버) -->
    <g class="jeju-roadside-surge">
      <g class="jeju-roadside-loop">
        <use href="#jeju-roadside-tile" x="0" y="0" />
        <use class="jeju-tile-clone" href="#jeju-roadside-tile" transform="translate(640 -83)" />
        <use class="jeju-tile-clone" href="#jeju-roadside-tile" transform="translate(1280 -166)" />
      </g>
    </g>

    <!-- 급출발·추격 속도선 (가는 흰 줄, 잠시 나타났다 사라짐) -->
    <g class="jeju-speed-lines" transform="rotate(-7 290 340)" stroke="#ffffff" stroke-linecap="round" aria-hidden="true">
      <line class="jeju-speed-line jeju-speed-1" x1="360" y1="268" x2="490" y2="268" stroke-width="3" />
      <line class="jeju-speed-line jeju-speed-2" x1="250" y1="304" x2="395" y2="304" stroke-width="2.5" />
      <line class="jeju-speed-line jeju-speed-3" x1="390" y1="342" x2="540" y2="342" stroke-width="3.5" />
      <line class="jeju-speed-line jeju-speed-4" x1="180" y1="378" x2="310" y2="378" stroke-width="2.5" />
      <line class="jeju-speed-line jeju-speed-5" x1="310" y1="414" x2="450" y2="414" stroke-width="3" />
    </g>

    <!-- 주황 자동차 + 강아지 + 바퀴 + 배기 구름 (도로 각도 -7° 축 따라 이동) -->
    <g transform="translate(129 299) rotate(-7)">
      <g class="jeju-car-travel">
        <ellipse class="jeju-car-shadow" cx="156" cy="128" rx="193" ry="23" fill="#102b57" opacity=".45" />

        <!-- 차 뒤 배기 구름 (시동 '부릉'부터 퐁퐁) -->
        <g class="jeju-exhaust" transform="translate(-26 101)" aria-hidden="true">
          <g class="jeju-puff jeju-puff-1">
            <circle cx="0" cy="0" r="7.5" fill="#f7fdff" />
            <circle cx="5" cy="-3" r="5" fill="#ffffff" />
          </g>
          <g class="jeju-puff jeju-puff-2">
            <circle cx="0" cy="2" r="9" fill="#eef9ff" />
            <circle cx="-5" cy="-2" r="5.5" fill="#ffffff" />
          </g>
          <g class="jeju-puff jeju-puff-3">
            <circle cx="0" cy="-1" r="6.5" fill="#f7fdff" />
            <circle cx="4" cy="2" r="4.5" fill="#e6f5ff" />
          </g>
        </g>

        <!-- 뒷바퀴 (출발 가속 + 주행 회전) -->
        <g transform="translate(56 111)">
          <circle r="34" fill="#132848" />
          <circle cx="4" r="28" fill="#233c5c" />
          <circle cx="6" r="19" fill="#fbf3ce" />
          <g transform="translate(6 0)">
            <g class="jeju-wheel-boost">
              <g class="jeju-wheel-spin">
                <circle cx="0" cy="-14.5" r="2.2" fill="#6f8b99" />
                <circle cx="14.5" cy="0" r="2.2" fill="#6f8b99" />
                <circle cx="0" cy="14.5" r="2.2" fill="#6f8b99" />
                <circle cx="-14.5" cy="0" r="2.2" fill="#6f8b99" />
                <path d="M-22 0a22 22 0 0 1 6-15M22 0a22 22 0 0 1-6 15" fill="none" stroke="#36557a" stroke-width="2.4" stroke-linecap="round" />
              </g>
            </g>
          </g>
          <circle cx="6" r="11" fill="#9ab5bd" />
          <circle cx="7" cy="-1" r="6" fill="#f9faf3" />
        </g>

        <!-- 앞바퀴 (출발 가속 + 주행 회전) -->
        <g transform="translate(281 111)">
          <circle r="34" fill="#132848" />
          <circle cx="4" r="28" fill="#233c5c" />
          <circle cx="6" r="19" fill="#fbf3ce" />
          <g transform="translate(6 0)">
            <g class="jeju-wheel-boost">
              <g class="jeju-wheel-spin">
                <circle cx="0" cy="-14.5" r="2.2" fill="#6f8b99" />
                <circle cx="14.5" cy="0" r="2.2" fill="#6f8b99" />
                <circle cx="0" cy="14.5" r="2.2" fill="#6f8b99" />
                <circle cx="-14.5" cy="0" r="2.2" fill="#6f8b99" />
                <path d="M-22 0a22 22 0 0 1 6-15M22 0a22 22 0 0 1-6 15" fill="none" stroke="#36557a" stroke-width="2.4" stroke-linecap="round" />
              </g>
            </g>
          </g>
          <circle cx="6" r="11" fill="#9ab5bd" />
          <circle cx="7" cy="-1" r="6" fill="#f9faf3" />
        </g>

        <!-- 차체: 정지 숨쉬기 → 시동 '부릉' → 주행 덜컹 -->
        <g class="jeju-car-idle">
          <g class="jeju-car-rev">
            <g class="jeju-car-body">
              <path d="M-8 75 5 18 15 3h116l4 32 118 2 57 9q27 3 31 28l2 33-21 4q-6-46-43-44-37 0-41 46l-142 3Q92 68 54 68q-34 0-40 40l-30-3z" fill="url(#jeju-car)" />
              <path d="m7 19 16-53q2-8 13-8h84q12 0 14 12l7 49z" fill="#fff1bc" />
              <path d="M25 8 36-29h33V8zm55-37h39l8 37H80z" fill="#164870" />
              <path d="m48-29-16 36h7l18-36zm50 0L82 7h10l17-36z" fill="#66a7bc" />
              <path d="M18-40h121" stroke="#193356" stroke-width="8" stroke-linecap="round" />
              <g class="jeju-luggage">
                <rect x="37" y="-69" rx="7" width="81" height="25" fill="#ffda47" />
                <path d="M55-69v26m40-26v26" stroke="#ab541b" stroke-width="7" />
                <rect x="48" y="-87" rx="6" width="58" height="18" fill="#2aa595" />
                <path d="M62-87v19m30-19v19" stroke="#134560" stroke-width="5" />
              </g>
              <path d="M138 28h108l-18-52 10-2 27 63H136" fill="#173855" />
              <path d="m217-16 11-8 18 51-41-3z" fill="#97ebf7" />

              <!-- 강아지 -->
              <path d="M131 35q-10-31 17-44l30 3 16 29 20 5v13" fill="#fff8e4" />
              <path d="M137-7c-30-8-31-30-21-39 3-28 39-36 61-24 14 7 13 27 26 29 22 1 9 29-10 35-9 5-31 8-56-1" fill="#fffaeb" />
              <!-- 강아지 귀 (바람에 펄럭) -->
              <g transform="translate(134 -66)">
                <g class="jeju-dog-ear">
                  <path transform="translate(-134 66)" d="M134-66q-20-16-40 3t-34 3q3 26 39 20 16-3 35-26" fill="#914820" />
                </g>
              </g>
              <path d="M107-55q42-14 85-6" stroke="#182849" stroke-width="6" fill="none" />
              <path d="M141-58h28q2 23-13 22t-15-22m34-2h16q5 18-4 19-10 1-12-19" fill="#182849" />
              <path d="m149-44 9-10m22 5 5-7" stroke="#5c99c6" stroke-width="3" />
              <ellipse cx="208" cy="-38" rx="9" ry="7" fill="#172b44" />
              <path d="M172-25q10 11 27 5" fill="none" stroke="#492e31" stroke-width="3" stroke-linecap="round" />
              <path d="M178-20q1 14 8 10l5-9" fill="#f5776f" />
              <!-- 강아지 스카프 (목 감싸기 + 꼬리 바람에 펄럭) -->
              <path d="M137-8q20 12 48 3l-7 13-27 3z" fill="#f03e22" />
              <g transform="translate(142 -6)">
                <g class="jeju-dog-scarf">
                  <path transform="translate(-142 6)" d="M142-6q-41-8-61 7l18 1-9 10q25-14 58-9" fill="#f03e22" />
                </g>
              </g>

              <path d="M128 37q59 1 128 0l60 11-9 17H142z" fill="#ff8233" />
              <path d="M134 38v52q0 12 11 12h75q9 0 9-10V41" fill="none" stroke="#bf491d" stroke-width="2" />
              <path d="M-3 48h252m-135 9h102" stroke="#ffce71" stroke-width="5" />
              <rect x="149" y="54" width="20" height="5" rx="2" fill="#163450" />
              <path d="M152 26q0 17 20 20 19 4 17-6-3-9-20-13m24-2 21 8q8 11-12 10l-18-6" fill="#fff9df" />
              <rect x="313" y="62" width="26" height="27" rx="10" fill="#fffbd7" stroke="#cd431a" stroke-width="4" />
              <path d="M-12 82h18V62h-16" fill="#b22f21" />
              <path d="M-12 62H4" stroke="#fff4cd" stroke-width="9" />
              <path d="M-18 103h29m308 2h28" stroke="#d8e9f1" stroke-width="12" stroke-linecap="round" />
            </g>
          </g>
        </g>
      </g>
    </g>

    <!-- 전경 낮은 풀·꽃 (차 바퀴 아래쪽만 지나며 가장 빠른 패럴랙스 순환, 주기 680px) -->
    <g class="jeju-fg-surge">
      <g class="jeju-fg-loop">
        <use href="#jeju-fg-tile" x="0" y="0" />
        <use class="jeju-tile-clone" href="#jeju-fg-tile" x="680" y="0" />
        <use class="jeju-tile-clone" href="#jeju-fg-tile" x="1360" y="0" />
      </g>
    </g>
  </svg>
</template>

<style scoped>
.jeju-scene {
  width: 100%;
  height: 100%;
  position: absolute;
  inset: 0;
  display: block;
  overflow: hidden;
}

/* 기본(열림 전) 상태: 배기·속도선·등대빛 숨김, 차는 미세 숨쉬기·구름만 은은하게 */
.jeju-puff,
.jeju-speed-line,
.jeju-lighthouse-beam {
  opacity: 0;
}
.jeju-clouds-idle {
  animation: jeju-clouds-gentle 14s ease-in-out infinite alternate;
}
.jeju-car-idle {
  animation: jeju-car-breathe 2.6s ease-in-out infinite;
}

/* === 신호 후 4단계 연출 (시동 → 급출발 → 카메라 추격 패럴랙스 → 계속 주행) === */
.is-driving .jeju-clouds-idle,
.is-driving .jeju-car-idle {
  animation-play-state: paused;
}

/* 배경 은은한 요소 */
.is-driving .jeju-sun-ring {
  animation: jeju-sun-spin 42s linear infinite;
}
.is-driving .jeju-lighthouse-beam {
  animation: jeju-beacon-pulse 3.6s ease-in-out 0.6s infinite;
}
.is-driving .jeju-boat {
  transform-origin: 318px 244px;
  animation: jeju-boat-bob 4.2s ease-in-out 1.3s infinite alternate;
}
.is-driving .jeju-bird-1 {
  animation: jeju-bird-glide 6.4s ease-in-out 0.4s infinite alternate;
}
.is-driving .jeju-bird-2 {
  animation: jeju-bird-glide 7.4s ease-in-out 0.9s infinite alternate-reverse;
}
.is-driving .jeju-bird-3 {
  animation: jeju-bird-glide 6.8s ease-in-out 0.6s infinite alternate;
}
.is-driving .jeju-wing-l {
  animation: jeju-wing-flap-l 0.85s ease-in-out infinite alternate;
}
.is-driving .jeju-wing-r {
  animation: jeju-wing-flap-r 0.85s ease-in-out infinite alternate;
}
.is-driving .jeju-bird-2 .jeju-wing-l,
.is-driving .jeju-bird-2 .jeju-wing-r {
  animation-duration: 0.72s;
  animation-delay: 0.2s;
}
.is-driving .jeju-bird-3 .jeju-wing-l,
.is-driving .jeju-bird-3 .jeju-wing-r {
  animation-duration: 0.78s;
  animation-delay: 0.4s;
}

/* 1~3단계: 차 시동 '부릉'(0~0.46s) → 급출발 화면 밖(0.46~1.33s) → 왼쪽에서 따라잡힘(1.68~3.5s) */
.is-driving .jeju-car-travel {
  transform-origin: 156px 96px;
  animation: jeju-car-chase 3.5s linear 0s 1;
}
.is-driving .jeju-car-rev {
  transform-origin: 156px 96px;
  animation: jeju-ignition-rev 0.46s cubic-bezier(0.25, 0.9, 0.35, 1) 1;
}
.is-driving .jeju-car-body {
  transform-origin: 156px 96px;
  animation: jeju-car-chug 0.24s ease-in-out 0.44s infinite;
}
.is-driving .jeju-luggage {
  animation: jeju-luggage-jiggle 0.24s ease-in-out 0.49s infinite;
}
.is-driving .jeju-car-shadow {
  transform-origin: 156px 128px;
  animation: jeju-shadow-pulse 0.24s ease-in-out 0.44s infinite;
}
/* 바퀴: 급출발 구간 가속 회전 + 주행 연속 회전 */
.is-driving .jeju-wheel-boost {
  animation: jeju-wheel-burst 0.95s cubic-bezier(0.5, 0.08, 0.75, 0.4) 0.44s 1;
}
.is-driving .jeju-wheel-spin {
  animation: jeju-wheel-turn 0.38s linear 0.44s infinite;
}
/* 강아지 귀·스카프 바람 펄럭임 */
.is-driving .jeju-dog-ear {
  animation: jeju-ear-flutter 0.32s ease-in-out 0.46s infinite alternate;
}
.is-driving .jeju-dog-scarf {
  animation: jeju-scarf-flutter 0.26s ease-in-out 0.46s infinite alternate;
}
/* 배기 구름 (시동 '부릉'부터 퐁퐁) */
.is-driving .jeju-puff-1 {
  animation: jeju-exhaust-pop 0.84s ease-out 0.04s infinite;
}
.is-driving .jeju-puff-2 {
  animation: jeju-exhaust-pop 0.84s ease-out 0.32s infinite;
}
.is-driving .jeju-puff-3 {
  animation: jeju-exhaust-pop 0.84s ease-out 0.6s infinite;
}

/* 2단계 급출발 속도선 (차가 오른쪽 화면 밖으로 빠져나가는 ~1.30s까지 모두 종료) */
.is-driving .jeju-speed-1 {
  animation: jeju-speed-flash 0.34s ease-out 0.56s 2;
}
.is-driving .jeju-speed-2 {
  animation: jeju-speed-flash 0.32s ease-out 0.64s 2;
}
.is-driving .jeju-speed-3 {
  animation: jeju-speed-flash 0.35s ease-out 0.58s 2;
}
.is-driving .jeju-speed-4 {
  animation: jeju-speed-flash 0.3s ease-out 0.7s 2;
}
.is-driving .jeju-speed-5 {
  animation: jeju-speed-flash 0.32s ease-out 0.66s 2;
}

/* 3~4단계 패럴랙스 배경 (1.30s 차가 화면 밖으로 나간 직후 카메라 추격 시작 → 무한 주행 루프) */
.is-driving .jeju-far-parallax {
  animation: jeju-far-pan 1.7s cubic-bezier(0.22, 0.75, 0.35, 1) 1.3s forwards;
}
.is-driving .jeju-mid-parallax {
  animation: jeju-mid-pan 1.7s cubic-bezier(0.22, 0.75, 0.35, 1) 1.3s forwards;
}
.is-driving .jeju-clouds-loop {
  animation: jeju-clouds-scroll 22s linear 1.3s infinite;
}
.is-driving .jeju-foam-surge {
  animation: jeju-foam-scroll 2.1s cubic-bezier(0.2, 0.75, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-foam-loop {
  animation: jeju-foam-scroll 4.6s linear 1.3s infinite;
}
.is-driving .jeju-boat-loop {
  animation: jeju-boat-scroll 15s linear 1.3s infinite;
}
/* 가까운 도로·가드레일·풀숲: 추격 가속 1주기 + 연속 주행 루프 */
.is-driving .jeju-dash-surge {
  animation: jeju-dash-scroll 1.35s cubic-bezier(0.2, 0.75, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-dash-loop {
  animation: jeju-dash-scroll 0.72s linear 1.3s infinite;
}
.is-driving .jeju-roadside-surge {
  animation: jeju-roadside-scroll 1.35s cubic-bezier(0.2, 0.75, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-roadside-loop {
  animation: jeju-roadside-scroll 1.12s linear 1.3s infinite;
}
/* 전경 덤불·귤·꽃: 가장 빠른 패럴랙스 */
.is-driving .jeju-fg-surge {
  animation: jeju-fg-scroll 1.35s cubic-bezier(0.2, 0.75, 0.35, 1) 1.3s 1;
}
.is-driving .jeju-fg-loop {
  animation: jeju-fg-scroll 0.92s linear 1.3s infinite;
}

/* 화면 밖·숨긴 탭일 때 모든 루프 정지 */
.is-paused,
.is-paused * {
  animation-play-state: paused !important;
}

/* === 키프레임 (모두 transform / opacity 위주) === */
@keyframes jeju-clouds-gentle {
  from { transform: translateX(-5px); }
  to { transform: translateX(7px); }
}
@keyframes jeju-car-breathe {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-0.75px); }
}
@keyframes jeju-sun-spin {
  to { transform: rotate(360deg); }
}
@keyframes jeju-beacon-pulse {
  0%, 100% { opacity: 0.14; }
  48%, 55% { opacity: 0.86; }
}
@keyframes jeju-boat-bob {
  from { transform: translateY(0) rotate(-1.2deg); }
  to { transform: translateY(-2px) rotate(1.4deg); }
}
@keyframes jeju-bird-glide {
  from { transform: translate(-9px, 2.5px); }
  to { transform: translate(11px, -3.5px); }
}
@keyframes jeju-wing-flap-l {
  from { transform: rotate(-12deg); }
  to { transform: rotate(15deg); }
}
@keyframes jeju-wing-flap-r {
  from { transform: rotate(12deg); }
  to { transform: rotate(-15deg); }
}

/* 시동 '부릉': 앞뒤·위아래 덜컹 */
@keyframes jeju-ignition-rev {
  0% { transform: translate(0, 0) rotate(0deg); }
  18% { transform: translate(-3.5px, -3.4px) rotate(-1.4deg); }
  38% { transform: translate(3px, 2.1px) rotate(1.1deg); }
  58% { transform: translate(-2.6px, -2.5px) rotate(-0.9deg); }
  78% { transform: translate(1.8px, 1.2px) rotate(0.5deg); }
  100% { transform: translate(0, 0) rotate(0deg); }
}

/* 차 급출발(오른쪽 화면 밖) → 카메라 추격 중 왼쪽에서 복귀 */
@keyframes jeju-car-chase {
  0% {
    transform: translateX(0) rotate(0deg);
    opacity: 1;
  }
  13% {
    transform: translateX(0) rotate(0deg);
    opacity: 1;
    animation-timing-function: ease-out;
  }
  16.5% {
    transform: translateX(-16px) rotate(-2.2deg);
    opacity: 1;
    animation-timing-function: cubic-bezier(0.55, 0.04, 0.85, 0.25);
  }
  38% {
    transform: translateX(580px) rotate(1deg);
    opacity: 1;
  }
  39.5% {
    transform: translateX(600px) rotate(0deg);
    opacity: 0;
  }
  41% {
    transform: translateX(-560px) rotate(0deg);
    opacity: 0;
  }
  48% {
    transform: translateX(-560px) rotate(0deg);
    opacity: 1;
    animation-timing-function: cubic-bezier(0.16, 0.88, 0.3, 1);
  }
  88% {
    transform: translateX(14px) rotate(-0.4deg);
    opacity: 1;
    animation-timing-function: ease-in-out;
  }
  95% {
    transform: translateX(-4px) rotate(0.2deg);
    opacity: 1;
    animation-timing-function: ease-in-out;
  }
  100% {
    transform: translateX(0) rotate(0deg);
    opacity: 1;
  }
}

@keyframes jeju-car-chug {
  0%, 100% { transform: translateY(0.4px) rotate(0.15deg); }
  48% { transform: translateY(-1.7px) rotate(-0.3deg); }
}
@keyframes jeju-luggage-jiggle {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-1px); }
}
@keyframes jeju-shadow-pulse {
  0%, 100% { transform: scaleX(1); }
  48% { transform: scaleX(0.985); }
}
@keyframes jeju-wheel-burst {
  from { transform: rotate(0deg); }
  to { transform: rotate(720deg); }
}
@keyframes jeju-wheel-turn {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}
@keyframes jeju-ear-flutter {
  from { transform: rotate(-6deg); }
  to { transform: rotate(10deg); }
}
@keyframes jeju-scarf-flutter {
  from { transform: rotate(-8deg) scaleX(0.96); }
  to { transform: rotate(9deg) scaleX(1.05); }
}
@keyframes jeju-exhaust-pop {
  0% {
    opacity: 0;
    transform: translate(0, 0) scale(0.35);
  }
  20% {
    opacity: 0.85;
    transform: translate(-12px, -4px) scale(0.88);
  }
  100% {
    opacity: 0;
    transform: translate(-54px, -22px) scale(1.48);
  }
}
@keyframes jeju-speed-flash {
  0% {
    opacity: 0;
    transform: translateX(130px);
  }
  28% {
    opacity: 0.72;
  }
  100% {
    opacity: 0;
    transform: translateX(-240px);
  }
}

/* 패럴랙스 이동 키프레임 */
@keyframes jeju-far-pan {
  from { transform: translateX(0); }
  to { transform: translateX(-12px); }
}
@keyframes jeju-mid-pan {
  from { transform: translateX(0); }
  to { transform: translateX(-24px); }
}
@keyframes jeju-clouds-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-660px); }
}
@keyframes jeju-foam-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-600px); }
}
@keyframes jeju-boat-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-680px); }
}
@keyframes jeju-dash-scroll {
  from { transform: translate(0, 0); }
  to { transform: translate(-408px, 66.64px); }
}
@keyframes jeju-roadside-scroll {
  from { transform: translate(0, 0); }
  to { transform: translate(-640px, 83px); }
}
@keyframes jeju-fg-scroll {
  from { transform: translateX(0); }
  to { transform: translateX(-680px); }
}

/* 모션 줄이기: 차 정지, 배경 고정, 처음 그림 그대로 */
@media (prefers-reduced-motion: reduce) {
  .jeju-scene,
  .jeju-scene * {
    animation: none !important;
    transition: none !important;
  }
  .jeju-puff,
  .jeju-speed-line,
  .jeju-lighthouse-beam,
  .jeju-tile-clone {
    opacity: 0 !important;
    display: none;
  }
}
</style>
