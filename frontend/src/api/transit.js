import http from './http';

const data = (r) => r.data;

export const transitApi = {
  /** { mode, sidoCode, region, sido } 또는 { mode, q } → { stations: [{ id, name, city, recommended }], live } */
  stations: (params) => http.get('/transit/stations', { params }).then(data),
  /** { mode, name, lat, lng } → { found, placeName, lat, lng } (카카오 키워드 검색, 블록 주변 우선) */
  locate: (params) => http.get('/transit/locate', { params }).then(data),
  /** { mode, from, to, date, fromName, toName } → { options: [TransitOption], notice, live } */
  /** 고속·시외버스 : 두 블록 지역 사이 편이 있는 터미널 쌍 { mode, fromSidoCode, fromRegion, fromSido, toSidoCode, toRegion, toSido } → { pairs, notice, live } */
  routes: (params) => http.get('/transit/routes', { params, timeout: 30000 }).then(data), // 처음 한 번은 터미널 조합을 여러 번 묻는다
  timetable: (params) => http.get('/transit/timetable', { params }).then(data),
};
