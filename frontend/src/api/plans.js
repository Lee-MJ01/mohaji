import http from './http';

const data = (r) => r.data;

export const plansApi = {
  mine: () => http.get('/plans/me').then(data),
  publicList: (params) => http.get('/plans/public', { params }).then(data),
  get: (id, config) => http.get(`/plans/${id}`, config).then(data),
  create: (body) => http.post('/plans', body).then(data),
  update: (id, body) => http.put(`/plans/${id}`, body).then(data),
  remove: (id) => http.delete(`/plans/${id}`).then(data),
  addItem: (id, attractionNo) => http.post(`/plans/${id}/items`, { attractionNo }).then(data),
};
