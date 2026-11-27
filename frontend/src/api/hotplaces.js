import http from './http';

const data = (r) => r.data;

export const hotplacesApi = {
  list: (params) => http.get('/hotplaces', { params }).then(data),
  get: (id, config) => http.get(`/hotplaces/${id}`, config).then(data),
  // 사진 업로드는 multipart — Content-Type 은 axios 가 boundary 와 함께 정한다
  create: (formData) => http.post('/hotplaces', formData, { timeout: 60000 }).then(data),
  update: (id, formData) => http.put(`/hotplaces/${id}`, formData, { timeout: 60000 }).then(data),
  remove: (id) => http.delete(`/hotplaces/${id}`).then(data),
  like: (id) => http.post(`/hotplaces/${id}/like`).then(data),
  unlike: (id) => http.delete(`/hotplaces/${id}/like`).then(data),
  nearby: (id, size) => http.get(`/hotplaces/${id}/nearby`, { params: { size } }).then(data),
};
