/**
 * 화면 밖으로 나가지 않게 위치를 맞춘다. 떠 있는 패널·말풍선·메뉴가 공통으로 쓴다.
 * rect  : { x, y, w, h }  (왼쪽 위 좌표와 크기, px)
 * opts  : { vw, vh, margin = 12, top = margin, bottom = margin }  — top 은 위쪽 여백(헤더 높이 등)
 * 반환   : { x, y } — 들어갈 자리가 모자라면 위·왼쪽을 우선한다
 */
export function clampToViewport(rect, opts = {}) {
  const vw = opts.vw ?? (typeof window === 'undefined' ? 1280 : window.innerWidth);
  const vh = opts.vh ?? (typeof window === 'undefined' ? 800 : window.innerHeight);
  const margin = opts.margin ?? 12;
  const top = opts.top ?? margin;
  const bottom = opts.bottom ?? margin;
  const maxX = Math.max(margin, vw - rect.w - margin);
  const maxY = Math.max(top, vh - rect.h - bottom);
  return {
    x: Math.round(Math.min(Math.max(margin, rect.x), maxX)),
    y: Math.round(Math.min(Math.max(top, rect.y), maxY)),
  };
}

/** 화면에 완전히 들어가는지 */
export function fitsInViewport(rect, opts = {}) {
  const vw = opts.vw ?? (typeof window === 'undefined' ? 1280 : window.innerWidth);
  const vh = opts.vh ?? (typeof window === 'undefined' ? 800 : window.innerHeight);
  const margin = opts.margin ?? 12;
  const top = opts.top ?? margin;
  const bottom = opts.bottom ?? margin;
  return rect.x >= margin && rect.y >= top && rect.x + rect.w <= vw - margin && rect.y + rect.h <= vh - bottom;
}

/**
 * 대상 옆에 말풍선·팝오버를 놓을 자리. 오른쪽 → 왼쪽 → 아래 → 위 순서로 들어갈 곳을 고르고, 다 안 되면 오른쪽을 화면 안으로 당긴다.
 * target : { left, right, top, bottom } (getBoundingClientRect 모양) · size : { w, h } · opts : clampToViewport 와 같음 + gap
 * 반환   : { x, y, side }
 */
export function placeNear(target, size, opts = {}) {
  const vw = opts.vw ?? (typeof window === 'undefined' ? 1280 : window.innerWidth);
  const vh = opts.vh ?? (typeof window === 'undefined' ? 800 : window.innerHeight);
  const margin = opts.margin ?? 12;
  const top = opts.top ?? margin;
  const bottom = opts.bottom ?? margin;
  const gap = opts.gap ?? 12;
  const { w, h } = size;
  // 대상이 화면 밖으로 걸쳐 있으면 보이는 부분만 기준으로
  const t = { left: Math.max(target.left, 0), right: Math.min(target.right, vw), top: Math.max(target.top, top), bottom: Math.min(target.bottom, vh) };
  const cands = [
    { side: 'right', x: t.right + gap, y: t.top + 24 },
    { side: 'left', x: t.left - w - gap, y: t.top + 24 },
    { side: 'bottom', x: t.left, y: t.bottom + gap },
    { side: 'top', x: t.left, y: t.top - h - gap },
  ];
  const horiz = (c) => c.x >= margin && c.x + w <= vw - margin; // 옆 자리 : 가로로만 들어가면 됨(세로는 당김)
  const vert = (c) => c.y >= top && c.y + h <= vh - bottom; // 위·아래 자리 : 세로로만 들어가면 됨(가로는 당김)
  const spot = cands.slice(0, 2).find(horiz) || cands.slice(2).find(vert) || cands[0];
  const c = clampToViewport({ x: spot.x, y: spot.y, w, h }, { vw, vh, margin, top, bottom });
  return { ...c, side: spot.side };
}

/**
 * 버튼 아래로 펼쳐지는 메뉴·패널(position:absolute)이 화면 밖으로 나갔으면 translate 로 안쪽으로 밀어 넣는다.
 * 이미 밀었던 값은 지우고 다시 잰다. 반환: 적용한 { dx, dy }
 */
export function keepInViewport(el, opts = {}) {
  if (!el || typeof window === 'undefined') return { dx: 0, dy: 0 };
  el.style.translate = '';
  const r = el.getBoundingClientRect();
  if (!r.width && !r.height) return { dx: 0, dy: 0 };
  const margin = opts.margin ?? 8;
  const top = opts.top ?? margin;
  const bottom = opts.bottom ?? margin;
  const c = clampToViewport({ x: r.left, y: r.top, w: r.width, h: r.height }, { margin, top, bottom });
  const dx = c.x - Math.round(r.left);
  const dy = c.y - Math.round(r.top);
  if (dx || dy) el.style.translate = `${dx}px ${dy}px`;
  return { dx, dy };
}
