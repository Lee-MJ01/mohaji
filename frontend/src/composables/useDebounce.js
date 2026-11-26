import { onBeforeUnmount } from 'vue';

/** 마지막 호출 후 ms 가 지나면 fn 실행. 언마운트 시 타이머를 정리한다 */
export function useDebounce(fn, ms = 300) {
  let timer = null;
  const cancel = () => { clearTimeout(timer); timer = null; };
  const run = (...args) => {
    cancel();
    timer = setTimeout(() => fn(...args), ms);
  };
  onBeforeUnmount(cancel);
  return Object.assign(run, { cancel });
}
