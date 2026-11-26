import { onBeforeUnmount, onMounted } from 'vue';
import Sortable from 'sortablejs';

/**
 * SortableJS 수명주기. 드래그가 끝나면 Sortable 이 옮겨 놓은 DOM 을 원위치로 되돌리고
 * onMoved({ fromEl, toEl, oldIndex, newIndex }) 로 알려 준다 — 데이터 재정렬은 호출한 쪽이 하고,
 * DOM 은 Vue 가 다시 그린다 (Sortable 과 Vue 가 같은 DOM 을 두고 다투지 않게).
 */
export function useSortable(elRef, { group = 'plan', onMoved, ...options } = {}) {
  let sortable = null;

  onMounted(() => {
    sortable = Sortable.create(elRef.value, {
      group,
      animation: 180,
      filter: 'input,button', preventOnFilter: false, // 입력칸·버튼에서는 드래그 시작 안 함
      delay: 150, delayOnTouchOnly: true,             // 모바일은 길게 눌러 시작
      ghostClass: 'sortable-ghost', chosenClass: 'sortable-chosen',
      ...options,
      onEnd(evt) {
        const { from, to, item, oldIndex, newIndex } = evt;
        // 원위치 복구 : 옮겨진 노드를 빼서 원래 자리에 다시 끼운다
        to.removeChild(item);
        from.insertBefore(item, from.children[oldIndex] || null);
        if (from === to && oldIndex === newIndex) return;
        onMoved?.({ fromEl: from, toEl: to, oldIndex, newIndex });
      },
    });
  });

  onBeforeUnmount(() => {
    if (sortable) sortable.destroy();
    sortable = null;
  });
}
