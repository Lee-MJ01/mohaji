import { onBeforeUnmount, onMounted } from 'vue';

/**
 * [data-pop] 요소가 화면에 들어오면 .in 을 붙여 등장 애니메이션을 준다.
 * 나중에 그려지는 요소도 MutationObserver 로 자동 관찰. prefers-reduced-motion 이면 지연 없이 바로.
 */
export function usePopIn(rootRef) {
  let io = null;
  let mo = null;

  onMounted(() => {
    const root = rootRef.value;
    if (!root || typeof IntersectionObserver === 'undefined') return;
    const reduce = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    io = new IntersectionObserver((entries) => entries.forEach((en, i) => {
      if (!en.isIntersecting) return;
      setTimeout(() => en.target.classList.add('in'), reduce ? 0 : Math.min(i, 8) * 60);
      io.unobserve(en.target);
    }), { threshold: 0.12 });

    const scan = () => root.querySelectorAll('[data-pop]:not(.in)').forEach((el) => io.observe(el));
    scan();
    mo = new MutationObserver(scan);
    mo.observe(root, { childList: true, subtree: true });
  });

  onBeforeUnmount(() => {
    if (io) io.disconnect();
    if (mo) mo.disconnect();
  });
}
