import { onBeforeUnmount, onMounted } from 'vue';
import Sortable from 'sortablejs';

/**
 * SortableJS 수명주기. 드래그가 끝나면 Sortable 이 옮겨 놓은 DOM 을 원위치로 되돌리고
 * onMoved({ fromEl, toEl, oldIndex, newIndex }) 로 알려 준다 — 데이터 재정렬은 호출한 쪽이 하고,
 * DOM 은 Vue 가 다시 그린다 (Sortable 과 Vue 가 같은 DOM 을 두고 다투지 않게).
 * 목록 사이에 끌 수 없는 요소(구간 칩 등)가 섞여 있어도 되도록 :
 * 인덱스는 draggable 요소만 센 값을 쓰고, 원위치는 드래그 시작 때의 다음 형제 앞으로 되돌린다.
 */
export function useSortable(elRef, { group = 'plan', onMoved, onDragging, ...options } = {}) {
  let sortable = null;
  let origin = null; // { parent, next }

  onMounted(() => {
    if (!elRef.value) return; // 목록이 없는 칸 (귀가 가짜 블록 등)
    sortable = Sortable.create(elRef.value, {
      group,
      animation: 180,
      filter: 'input,button', preventOnFilter: false, // 입력칸·버튼에서는 드래그 시작 안 함
      delay: 150, delayOnTouchOnly: true,             // 모바일은 길게 눌러 시작
      ghostClass: 'sortable-ghost', chosenClass: 'sortable-chosen',
      ...options,
      onStart(evt) {
        origin = { parent: evt.from, next: evt.item.nextSibling };
        onDragging?.(true);
      },
      onEnd(evt) {
        const { from, to, item } = evt;
        const oldIndex = evt.oldDraggableIndex ?? evt.oldIndex;
        const newIndex = evt.newDraggableIndex ?? evt.newIndex;
        // 원위치 복구 : 옮겨진 노드를 빼서 원래 자리에 다시 끼운다
        item.remove();
        const parent = origin?.parent || from;
        const next = origin?.next && origin.next.parentNode === parent ? origin.next : null;
        parent.insertBefore(item, next);
        origin = null;
        onDragging?.(false);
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
