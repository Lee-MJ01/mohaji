import http from './http';

const data = (r) => r.data;

export const transitApi = {
  /** { mode, sidoCode, region, sido } 또는 { mode, q } → { stations: [{ id, name, city, recommended }], live } */
  stations: (params) => http.get('/transit/stations', { params }).then(data),
  /** { mode, name, lat, lng } → { found, placeName, lat, lng } (카카오 키워드 검색, 블록 주변 우선) */
  locate: (params) => http.get('/transit/locate', { params }).then(data),
  /** { mode, from, to, date, fromName, toName } → { options: [TransitOption], notice, live } */
  timetable: (params) => http.get('/transit/timetable', { params }).then(data),
};
