import http from './http';

export const qnaApi = {
  list: (params) => http.get('/qna', { params }).then((r) => r.data),
  get: (id, config) => http.get(`/qna/${id}`, config).then((r) => r.data),
  create: (form) => http.post('/qna', form).then((r) => r.data),
  update: (id, form) => http.put(`/qna/${id}`, form).then((r) => r.data),
  remove: (id) => http.delete(`/qna/${id}`).then((r) => r.data),
};
