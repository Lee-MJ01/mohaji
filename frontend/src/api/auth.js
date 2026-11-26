import http from './http';

export const authApi = {
  me: () => http.get('/auth/me').then((r) => r.data),
  login: (userId, userPw) => http.post('/auth/login', { userId, userPw }).then((r) => r.data),
  logout: () => http.post('/auth/logout').then((r) => r.data),
};
