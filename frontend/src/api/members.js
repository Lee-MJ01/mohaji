import http from './http';

export const membersApi = {
  exists: (userId) => http.get('/members/exists', { params: { userId } }).then((r) => r.data),
  join: (body) => http.post('/members', body).then((r) => r.data),
  me: () => http.get('/members/me').then((r) => r.data),
  stats: () => http.get('/members/me/stats').then((r) => r.data),
  update: (body) => http.put('/members/me', body).then((r) => r.data),
  withdraw: () => http.delete('/members/me').then((r) => r.data),
  findId: (body) => http.post('/members/find-id', body).then((r) => r.data),
  findPw: (body) => http.post('/members/find-pw', body).then((r) => r.data),
};
