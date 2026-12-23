const INPUTS = ['wheel', 'touchstart', 'keydown', 'pointerdown'];

/**
 * 뒤로 가기로 돌아온 목록은 내용을 다시 받는 동안 짧아서 보던 위치까지 내려갈 수 없다.
 * 화면이 충분히 길어지면 그 위치를 돌려준다. 기다리는 동안 사용자가 움직이면 그만둔다(false).
 */
export function whenTallEnough(saved, maxMs = 5000) {
  const enough = () => document.documentElement.scrollHeight >= saved.top + window.innerHeight;
  return new Promise((resolve) => {
    let timer;
    let poll;
    const finish = (value) => {
      clearTimeout(timer);
      clearInterval(poll);
      INPUTS.forEach((n) => window.removeEventListener(n, cancel, true));
      resolve(value);
    };
    const cancel = () => finish(false);
    if (enough()) { resolve(saved); return; }
    INPUTS.forEach((n) => window.addEventListener(n, cancel, { capture: true, passive: true }));
    poll = setInterval(() => { if (enough()) finish(saved); }, 50);
    timer = setTimeout(() => finish(saved), maxMs);
  });
}
