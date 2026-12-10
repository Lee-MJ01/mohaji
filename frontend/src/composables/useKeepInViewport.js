import { nextTick, onBeforeUnmount, watch } from 'vue';
import { keepInViewport } from '@/utils/clampToViewport';

/**
 * 열릴 때(open 이 true 가 될 때)와 창 크기가 바뀔 때, 메뉴·패널이 화면 밖으로 나갔으면 안쪽으로 밀어 넣는다.
 * elRef : 메뉴 요소의 템플릿 ref · openRef : 열림 여부 ref · opts : { margin, top, bottom }
 */
export function useKeepInViewport(elRef, openRef, opts = {}) {
  const fit = () => { if (elRef.value) keepInViewport(elRef.value, opts); };
  watch(openRef, async (open) => {
    if (!open) return;
    await nextTick();
    fit();
  });
  window.addEventListener('resize', fit);
  onBeforeUnmount(() => window.removeEventListener('resize', fit));
  return { fit };
}
