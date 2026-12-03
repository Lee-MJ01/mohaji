import http from './http';

const point = (p) => ({ lat: p.latitude, lng: p.longitude });

export const routesApi = {
  /** legs : buildLegs() 결과 → { legs: [RouteLeg], live } (키가 없으면 live=false, 모두 추정값) */
  legs: (legs, config) => http.post('/routes/legs', {
    legs: legs.map((l) => ({ from: point(l.from), to: point(l.to), mode: l.mode })),
  }, config).then((r) => r.data),
  /** 한 구간의 경로 후보들 { from, to, mode } (from·to 는 장소/역 객체) → { options: [RouteOption], live } */
  options: (from, to, mode) => http.post('/routes/options', { from: point(from), to: point(to), mode }).then((r) => r.data),
  /** 블록 안 순서 최적화 → { order, beforeMin, afterMin, exact }. anchors = { start, end } ({ lat, lng } | null, Day 전체 최적화) */
  optimize: (block, plan, anchors = {}) => http.post('/routes/optimize', {
    mode: block.mode || plan.defaultMode, autoWalk: plan.autoWalk !== false,
    start: anchors.start || null, end: anchors.end || null,
    stops: block.items.map((it) => ({
      lat: it.latitude ?? null, lng: it.longitude ?? null, pinned: !!it.pinned, visitTime: it.visitTime || null,
    })),
  }).then((r) => r.data),
};
