import http from './http';

const data = (r) => r.data;

/** 직접 고른 위치 (로그인만) — docs/CUSTOM_PLACES_PLAN.md */
export const placesApi = {
  /** { q, lat?, lng? } → { places: [PlaceResult], live, notice } (카카오 키워드 검색) */
  search: (params) => http.get('/places/search', { params }).then(data),
  /** { lat, lng } → PlaceResult (지도 찍기 : 이름·주소·지역 코드) */
  reverse: (lat, lng) => http.get('/places/reverse', { params: { lat, lng } }).then(data),
};
