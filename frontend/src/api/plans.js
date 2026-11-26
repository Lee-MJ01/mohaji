import http from './http';

export const plansApi = {
  mine: () => http.get('/plans/me').then((r) => r.data),
  publicList: (params) => http.get('/plans/public', { params }).then((r) => r.data),
  get: (id) => http.get(`/plans/${id}`).then((r) => r.data),
  addItem: (id, attractionNo) => http.post(`/plans/${id}/items`, { attractionNo }).then((r) => r.data),
};
