import http from './http';

const data = (r) => r.data;

/** 주변 주차장·예상 주차비 (로그인 필수) */
export const parkingApi = {
  /** { lat, lng, stay } → { live, items: [ParkingLot] } */
  near: ({ lat, lng, stay }) => http.get('/parking/near', { params: { lat, lng, stay } }).then(data),
};
