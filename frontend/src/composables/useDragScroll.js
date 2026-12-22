import { onBeforeUnmount, onMounted, ref, watch } from 'vue';

const EDGE_EPS = 2;

function prefersReducedMotion() {
  return Boolean(typeof window !== 'undefined'
    && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches);
}

function now() {
  return typeof performance !== 'undefined' ? performance.now() : Date.now();
}

function clampScroll(el, value) {
  const max = Math.max(0, el.scrollWidth - el.clientWidth);
  return Math.max(0, Math.min(max, value));
}

/**
 * 가로 스크롤 레일의 넘침 감지, 마우스 포인터 드래그(관성 포함), 이전/다음 이동, 키보드 초점 노출을 관리한다.
 * 터치는 네이티브 스크롤에 맡기고, 넘치지 않으면 드래그·버튼 상태를 비활성화한다.
 */
export function useDragScroll(
  elRef,
  { threshold = 6, focusPadding = 14, focusPaddingVar = '--rail-pad', stepRatio = 0.8 } = {},
) {
  const canScroll = ref(false);
  const canPrev = ref(false);
  const canNext = ref(false);
  const isDragging = ref(false);
  const isCoasting = ref(false);

  let currentEl = null;
  let ro = null;
  let session = null;
  let rafId = null;
  let suppressClick = false;
  let suppressTimer = null;
  let pointerDown = false;
  let mouseDown = false;

  function clearPointerFocus() {
    pointerDown = false;
    mouseDown = false;
  }

  function onPointerFocusRelease() {
    pointerDown = false;
  }

  function onMouseDown() {
    mouseDown = true;
  }

  function onMouseUp() {
    mouseDown = false;
  }

  function resolveFocusPadding(el) {
    if (typeof window !== 'undefined' && typeof window.getComputedStyle === 'function') {
      const style = window.getComputedStyle(el);
      if (focusPaddingVar) {
        const raw = style.getPropertyValue(focusPaddingVar).trim();
        const parsed = Number.parseFloat(raw);
        if (Number.isFinite(parsed) && parsed >= 0) return parsed;
      }
      const padLeft = Number.parseFloat(style.paddingLeft);
      if (Number.isFinite(padLeft) && padLeft > 0) return padLeft;
    }
    return focusPadding;
  }

  function update() {
    const el = elRef.value;
    if (!el) {
      canScroll.value = false;
      canPrev.value = false;
      canNext.value = false;
      return;
    }
    const max = el.scrollWidth - el.clientWidth;
    const scrollable = max > EDGE_EPS;
    canScroll.value = scrollable;
    canPrev.value = scrollable && el.scrollLeft > EDGE_EPS;
    canNext.value = scrollable && el.scrollLeft < max - EDGE_EPS;
  }

  function stopInertia() {
    if (rafId != null) {
      cancelAnimationFrame(rafId);
      rafId = null;
    }
    isCoasting.value = false;
  }

  function clearSuppressClick() {
    suppressClick = false;
    if (suppressTimer != null) {
      clearTimeout(suppressTimer);
      suppressTimer = null;
    }
  }

  function scrollToLeft(target, { instant = false } = {}) {
    const el = elRef.value;
    if (!el) return;
    const clamped = clampScroll(el, target);
    const reduced = instant || prefersReducedMotion();
    if (!reduced && typeof el.scrollTo === 'function') {
      try {
        el.scrollTo({ left: clamped, behavior: 'smooth' });
      } catch {
        el.scrollLeft = clamped;
      }
    } else {
      el.scrollLeft = clamped;
    }
    update();
  }

  function startInertia(initialVelocity) {
    const el = elRef.value;
    if (!el || prefersReducedMotion()) return;
    stopInertia();
    let velocity = Math.max(-1.4, Math.min(1.4, initialVelocity));
    if (Math.abs(velocity) < 0.12) return;

    isCoasting.value = true;
    let lastTime = now();

    const step = () => {
      const targetEl = elRef.value;
      if (!targetEl || !isCoasting.value) {
        stopInertia();
        return;
      }
      const t = now();
      const dt = Math.min(32, Math.max(1, t - lastTime));
      lastTime = t;

      const prev = targetEl.scrollLeft;
      const next = clampScroll(targetEl, prev + velocity * dt);
      targetEl.scrollLeft = next;
      update();

      velocity *= Math.pow(0.88, dt / 16);
      const hitEdge = Math.abs(next - prev) < 0.1;
      if (hitEdge || Math.abs(velocity) < 0.04) {
        stopInertia();
        return;
      }
      rafId = requestAnimationFrame(step);
    };

    rafId = requestAnimationFrame(step);
  }

  function cleanupSession() {
    if (!session) return;
    const { el, pointerId, moved } = session;
    session = null;
    window.removeEventListener('pointermove', onPointerMove);
    window.removeEventListener('pointerup', onPointerEnd);
    window.removeEventListener('pointercancel', onPointerEnd);
    if (moved) {
      try { el.releasePointerCapture?.(pointerId); } catch { /* 이미 해제됨 */ }
      if (typeof document !== 'undefined') document.body.style.userSelect = '';
    }
    isDragging.value = false;
  }

  /** 창이 초점을 잃으면 pointerup 을 못 받을 수 있어 드래그도 함께 끝낸다 */
  function onWindowBlur() {
    clearPointerFocus();
    cleanupSession();
  }

  function onPointerDown(e) {
    // 포인터로 발생한 focusin은 자동 스크롤을 건너뛰도록 눌림 상태를 표시한다.
    pointerDown = true;

    // 터치·펜은 네이티브 스크롤에 맡긴다.
    if (e.pointerType && e.pointerType !== 'mouse') return;
    if (e.button != null && e.button !== 0) return;
    const el = elRef.value;
    if (!el) return;
    update();
    if (!canScroll.value) return;

    stopInertia();
    clearSuppressClick();

    session = {
      el,
      pointerId: e.pointerId,
      startX: e.clientX,
      startScrollLeft: el.scrollLeft,
      lastX: e.clientX,
      lastTime: now(),
      velocity: 0,
      moved: false,
    };
    window.addEventListener('pointermove', onPointerMove);
    window.addEventListener('pointerup', onPointerEnd);
    window.addEventListener('pointercancel', onPointerEnd);
  }

  function onPointerMove(e) {
    if (!session) return;
    if (session.pointerId != null && e.pointerId != null && e.pointerId !== session.pointerId) return;
    // 창 밖에서 버튼을 놓고 돌아온 경우
    if (e.buttons === 0) {
      clearPointerFocus();
      cleanupSession();
      return;
    }

    const dx = e.clientX - session.startX;
    if (!session.moved) {
      if (Math.abs(dx) <= threshold) return;
      session.moved = true;
      isDragging.value = true;
      session.lastX = e.clientX;
      session.lastTime = now();
      session.velocity = 0;
      try { session.el.setPointerCapture?.(session.pointerId); } catch { /* 미지원 환경은 window로 추적 */ }
      if (typeof document !== 'undefined') document.body.style.userSelect = 'none';
    }

    const t = now();
    const dt = t - session.lastTime;
    if (dt > 0) {
      const instantV = -(e.clientX - session.lastX) / dt;
      session.velocity = session.velocity * 0.4 + instantV * 0.6;
      session.lastX = e.clientX;
      session.lastTime = t;
    }

    session.el.scrollLeft = clampScroll(session.el, session.startScrollLeft - dx);
    update();
  }

  function onPointerEnd(e) {
    if (!session) return;
    if (session.pointerId != null && e.pointerId != null && e.pointerId !== session.pointerId) return;

    const { moved, velocity, lastTime } = session;
    const isCancel = e.type === 'pointercancel';
    const stale = now() - lastTime > 80;
    cleanupSession();

    if (moved) {
      suppressClick = true;
      suppressTimer = setTimeout(() => {
        suppressClick = false;
        suppressTimer = null;
      }, 50);
      if (!isCancel && !stale) {
        startInertia(velocity);
      }
    }
  }

  function onClickCapture(e) {
    if (!suppressClick) return;
    e.preventDefault();
    e.stopPropagation();
    clearSuppressClick();
  }

  function onDragStart(e) {
    if (canScroll.value) {
      e.preventDefault();
    }
  }

  function onFocusIn(e) {
    // 포인터 입력으로 발생한 포커스에는 자동 스크롤을 건너뛰어 드래그·클릭과 충돌하지 않게 한다.
    if (pointerDown || mouseDown || session) return;
    const el = elRef.value;
    if (!el || !canScroll.value) return;
    const target = e.target?.closest?.('.ticket, a, button') || e.target;
    if (!target || target === el || !el.contains(target)) return;

    const elRect = el.getBoundingClientRect();
    const itemRect = target.getBoundingClientRect();
    if (!elRect.width || !itemRect.width) return;

    const pad = resolveFocusPadding(el);
    let nextLeft = null;
    if (itemRect.left < elRect.left + pad) {
      nextLeft = el.scrollLeft - (elRect.left + pad - itemRect.left);
    } else if (itemRect.right > elRect.right - pad) {
      nextLeft = el.scrollLeft + (itemRect.right - (elRect.right - pad));
    }
    if (nextLeft !== null) {
      stopInertia();
      scrollToLeft(nextLeft);
    }
  }

  function scrollByStep(direction) {
    const el = elRef.value;
    if (!el) return;
    update();
    // 버튼은 초점을 잃지 않게 aria-disabled 로만 막으므로, 끝에서는 여기서 멈춘다
    if (!(direction < 0 ? canPrev.value : canNext.value)) return;
    stopInertia();
    const step = Math.max(240, Math.round(el.clientWidth * stepRatio));
    scrollToLeft(el.scrollLeft + direction * step);
  }

  function resetScroll() {
    cleanupSession();
    clearPointerFocus();
    stopInertia();
    clearSuppressClick();
    const el = elRef.value;
    if (el) el.scrollLeft = 0;
    update();
  }

  function detach(el) {
    if (!el) return;
    el.removeEventListener('pointerdown', onPointerDown);
    el.removeEventListener('mousedown', onMouseDown);
    el.removeEventListener('click', onClickCapture, { capture: true });
    el.removeEventListener('dragstart', onDragStart);
    el.removeEventListener('scroll', update);
    el.removeEventListener('wheel', stopInertia);
    el.removeEventListener('touchstart', stopInertia);
    el.removeEventListener('focusin', onFocusIn);
    ro?.disconnect();
    ro = null;
  }

  function attach(el) {
    if (!el) return;
    el.addEventListener('pointerdown', onPointerDown);
    el.addEventListener('mousedown', onMouseDown);
    el.addEventListener('click', onClickCapture, { capture: true });
    el.addEventListener('dragstart', onDragStart);
    el.addEventListener('scroll', update, { passive: true });
    el.addEventListener('wheel', stopInertia, { passive: true });
    el.addEventListener('touchstart', stopInertia, { passive: true });
    el.addEventListener('focusin', onFocusIn);
    if (typeof ResizeObserver !== 'undefined') {
      ro = new ResizeObserver(update);
      ro.observe(el);
    }
    update();
  }

  function syncElement(el) {
    if (currentEl === el) {
      update();
      return;
    }
    cleanupSession();
    clearPointerFocus();
    stopInertia();
    clearSuppressClick();
    detach(currentEl);
    currentEl = el;
    attach(el);
  }

  watch(elRef, syncElement, { flush: 'post' });

  onMounted(() => {
    window.addEventListener('resize', update);
    window.addEventListener('pointerup', onPointerFocusRelease);
    window.addEventListener('pointercancel', onPointerFocusRelease);
    window.addEventListener('mouseup', onMouseUp);
    window.addEventListener('keydown', clearPointerFocus, { capture: true });
    window.addEventListener('blur', onWindowBlur);
    syncElement(elRef.value);
  });

  onBeforeUnmount(() => {
    window.removeEventListener('resize', update);
    window.removeEventListener('pointerup', onPointerFocusRelease);
    window.removeEventListener('pointercancel', onPointerFocusRelease);
    window.removeEventListener('mouseup', onMouseUp);
    window.removeEventListener('keydown', clearPointerFocus, { capture: true });
    window.removeEventListener('blur', onWindowBlur);
    cleanupSession();
    clearPointerFocus();
    stopInertia();
    clearSuppressClick();
    detach(currentEl);
    currentEl = null;
  });

  return {
    canScroll,
    canPrev,
    canNext,
    isDragging,
    isCoasting,
    update,
    scrollByStep,
    resetScroll,
  };
}
