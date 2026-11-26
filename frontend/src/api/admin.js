import http from './http';

const data = (r) => r.data;

export const adminApi = {
  stats: () => http.get('/admin/stats').then(data),
  crawlNews: () => http.post('/admin/news/crawl', null, { timeout: 120000 }).then(data),
  createAttraction: (body) => http.post('/admin/attractions', body).then(data),
  updateAttraction: (no, body) => http.put(`/admin/attractions/${no}`, body).then(data),
  removeAttraction: (no) => http.delete(`/admin/attractions/${no}`).then(data),
  uploadImage: (file) => {
    const fd = new FormData();
    fd.append('image', file);
    return http.post('/admin/attractions/image', fd, { timeout: 60000 }).then(data);
  },
};
