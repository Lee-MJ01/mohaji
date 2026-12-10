import http from './http';

export const attractionsApi = {
  list: (params) => http.get('/attractions', { params }).then((r) => r.data),
  /** 지도 범위 안의 장소 점 → { items:[{no,title,lat,lng,contentTypeId,image}], truncated, tooWide } */
  mapPoints: (params, config = {}) => http.get('/attractions/map-points', { params, ...config }).then((r) => r.data),
  /** 장소 후기(그 장소를 태그한 게시글) → { count, ratedCount, avgRating, distribution:{1..5}, items, page, size, totalPages } */
  reviews: (no, params) => http.get(`/attractions/${no}/reviews`, { params }).then((r) => r.data),
  /** 여러 장소의 후기 요약 → { [no]: { count, avg } } (후기 있는 곳만) */
  reviewSummary: (nos) => http.get('/attractions/review-summary', { params: { nos: nos.join(',') } }).then((r) => r.data),
  get: (no) => http.get(`/attractions/${no}`).then((r) => r.data),
  random: (size) => http.get('/attractions/random', { params: { size } }).then((r) => r.data),
  photos: (no) => http.get(`/attractions/${no}/photos`).then((r) => r.data),
  nearby: (no, params) => http.get(`/attractions/${no}/nearby`, { params }).then((r) => r.data),
  hours: (no) => http.get(`/attractions/${no}/hours`).then((r) => r.data),
  hoursBatch: (nos) => http.get('/attractions/hours', { params: { nos: nos.join(',') } }).then((r) => r.data),
};
