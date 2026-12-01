import http from './http';

const point = (p) => ({ lat: p.latitude, lng: p.longitude });

export const routesApi = {
  /** legs : buildLegs() 결과 → { legs: [RouteLeg], live } (키가 없으면 live=false, 모두 추정값) */
  legs: (legs, config) => http.post('/routes/legs', {
    legs: legs.map((l) => ({ from: point(l.from), to: point(l.to), mode: l.mode })),
  }, config).then((r) => r.data),
  /** 블록 안 순서 최적화 → { order, beforeMin, afterMin, exact } */
  optimize: (block, plan) => http.post('/routes/optimize', {
    mode: block.mode || plan.defaultMode, autoWalk: plan.autoWalk !== false,
    stops: block.items.map((it) => ({
      lat: it.latitude ?? null, lng: it.longitude ?? null, pinned: !!it.pinned, visitTime: it.visitTime || null,
    })),
  }).then((r) => r.data),
};
