import http from './http';

export const attractionsApi = {
  list: (params) => http.get('/attractions', { params }).then((r) => r.data),
  get: (no) => http.get(`/attractions/${no}`).then((r) => r.data),
  random: (size) => http.get('/attractions/random', { params: { size } }).then((r) => r.data),
  photos: (no) => http.get(`/attractions/${no}/photos`).then((r) => r.data),
  nearby: (no, params) => http.get(`/attractions/${no}/nearby`, { params }).then((r) => r.data),
};
