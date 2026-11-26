import http from './http';

export const regionsApi = {
  sidos: () => http.get('/regions/sidos').then((r) => r.data),
  guguns: (sidoCode) => http.get(`/regions/sidos/${sidoCode}/guguns`).then((r) => r.data),
};
