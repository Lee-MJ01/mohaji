import { onBeforeUnmount, watch } from 'vue';
import { viewsApi } from '@/api/views';

/** 화면이 보이는 상태로 이만큼 머물면 "읽었다(참여 조회)"로 본다 */
export const ENGAGED_MS = 10_000;
const TICK_MS = 1_000;

/**
 * 참여 조회수 (유튜브의 engaged view 와 같은 생각) : 상세 화면이 "보이는 동안"의 시간만 모아
 * 10초가 되면 서버에 한 번 알린다. 탭이 숨겨지면 시간을 세지 않고, 다른 글로 바뀌면 처음부터 센다.
 * 실패해도 사용자에게 알리지 않는다 (조회수는 부가 기능).
 *
 * @param {string} target  boards | notices | qna | hotplaces | plans
 * @param {import('vue').Ref<number>} id     지금 보고 있는 대상 id
 * @param {import('vue').Ref<boolean>} ready 상세 내용을 받아 화면에 보여 준 뒤에 true (서버가 조회를 센 뒤)
 */
export function useEngagedView(target, id, ready) {
  let timer = null;
  let visibleMs = 0;

  function stop() {
    if (timer) clearInterval(timer);
    timer = null;
  }

  function start(currentId) {
    stop();
    visibleMs = 0;
    timer = setInterval(() => {
      if (document.visibilityState !== 'visible') return;
      visibleMs += TICK_MS;
      if (visibleMs >= ENGAGED_MS) {
        stop();
        viewsApi.engaged(target, currentId).catch(() => {});
      }
    }, TICK_MS);
  }

  watch([id, ready], ([currentId, isReady]) => {
    if (isReady && currentId) start(currentId);
    else stop();
  }, { immediate: true });

  onBeforeUnmount(stop);
}
