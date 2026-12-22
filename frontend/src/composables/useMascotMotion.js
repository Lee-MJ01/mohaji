import { computed, getCurrentInstance, onBeforeUnmount, ref } from 'vue';

// 뭉치 "쉬게 하기" 설정 (WCAG 2.2.2 : 계속 움직이는 그림을 멈출 수 있어야 한다)
export const MASCOT_REST_KEY = 'mohaji-mascot-rest';

const rest = ref(false);
const reduced = ref(false);
let media = null;

function readRest() {
  try {
    return window.localStorage.getItem(MASCOT_REST_KEY) === '1';
  } catch {
    return false; // 저장소를 쓸 수 없는 브라우저
  }
}

// MascotDog 는 html[data-mascot-rest="1"] 이면 스스로 멈춘다
function mark() {
  if (rest.value) document.documentElement.dataset.mascotRest = '1';
  else delete document.documentElement.dataset.mascotRest;
}

function watchReducedMotion() {
  if (media || typeof window.matchMedia !== 'function') return;
  media = window.matchMedia('(prefers-reduced-motion: reduce)');
  reduced.value = !!media.matches;
  media.addEventListener?.('change', (e) => { reduced.value = e.matches; });
}

/** 앱 시작 때 저장값 적용 */
export function applyMascotRest() {
  rest.value = readRest();
  mark();
}

export function useMascotMotion() {
  watchReducedMotion();
  function setRest(value) {
    rest.value = !!value;
    mark();
    try {
      window.localStorage.setItem(MASCOT_REST_KEY, rest.value ? '1' : '0');
    } catch { /* 저장에 실패해도 이번 화면에서는 적용된다 */ }
  }
  return {
    rest,
    reduced,
    still: computed(() => rest.value || reduced.value),
    setRest,
    toggleRest: () => setRest(!rest.value),
  };
}

/** 잠깐 신난 상태 (jump 등). 컴포넌트가 사라지면 타이머를 지운다 */
export function useCheer() {
  const cheering = ref(false);
  let timer = null;
  let gone = false; // 사라진 뒤 늦게 온 응답은 무시한다
  function stop() {
    clearTimeout(timer);
    cheering.value = false;
  }
  function cheer(ms = 2000) {
    if (gone) return;
    stop();
    cheering.value = true;
    timer = setTimeout(() => { cheering.value = false; }, ms);
  }
  if (getCurrentInstance()) onBeforeUnmount(() => { gone = true; stop(); });
  return { cheering, cheer, stop };
}
