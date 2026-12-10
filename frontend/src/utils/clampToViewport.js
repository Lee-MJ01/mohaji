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
