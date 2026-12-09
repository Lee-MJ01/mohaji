import http from './http';

const data = (r) => r.data;

export const boardsApi = {
  list: (params) => http.get('/boards', { params }).then(data),
  get: (id, config) => http.get(`/boards/${id}`, config).then(data),
  create: (body) => http.post('/boards', body).then(data),
  update: (id, body) => http.put(`/boards/${id}`, body).then(data),
  remove: (id) => http.delete(`/boards/${id}`).then(data),
  comments: (id) => http.get(`/boards/${id}/comments`).then(data),
  addComment: (id, content) => http.post(`/boards/${id}/comments`, { content }).then(data),
  updateComment: (commentId, content) => http.put(`/comments/${commentId}`, { content }).then(data),
  removeComment: (commentId) => http.delete(`/comments/${commentId}`).then(data),
};

export const noticesApi = {
  list: (params) => http.get('/notices', { params }).then(data),
  get: (id, config) => http.get(`/notices/${id}`, config).then(data),
};

export const newsApi = {
  list: (params) => http.get('/news', { params }).then(data),
};
