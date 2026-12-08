import http from './http';

export const regionsApi = {
  popular: (params) => http.get('/regions/popular', { params }).then((r) => r.data),
  sidos: () => http.get('/regions/sidos').then((r) => r.data),
  guguns: (sidoCode) => http.get(`/regions/sidos/${sidoCode}/guguns`).then((r) => r.data),
};
