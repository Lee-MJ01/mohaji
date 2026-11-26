import http from './http';

// 메인·상세 화면이 읽기만 하는 목록들 (게시판·공지·뉴스·핫플·충전소·날씨·일출일몰)
const get = (url, params) => http.get(url, { params }).then((r) => r.data);

export const feedsApi = {
  notices: (params) => get('/notices', params),
  boards: (params) => get('/boards', params),
  news: (params) => get('/news', params),
  hotplaces: (params) => get('/hotplaces', params),
  chargers: (params) => get('/ev-chargers', params),
  weather: (params) => get('/weather', params),
  sun: (params) => get('/sun', params),
};
