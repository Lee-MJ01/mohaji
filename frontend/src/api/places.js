import http from './http';

const data = (r) => r.data;
let statusRequest;

/** 직접 고른 위치 (검색·지도 찍기는 로그인만) — docs/CUSTOM_PLACES_PLAN.md */
export const placesApi = {
  // 편집기를 다시 열어도 연결 여부를 재사용한다. 실패하면 다음 진입 때 다시 확인한다
  status: () => (statusRequest ??= http.get('/places/status').then(data).catch((e) => {
    statusRequest = undefined;
    throw e;
  })),
  /** { q, lat?, lng?, rect? } → { places: [PlaceResult], live, notice } (카카오 키워드 검색) */
  search: (params) => http.get('/places/search', { params }).then(data),
  /** { lat, lng } → PlaceResult (지도 찍기 : 이름·주소·지역 코드) */
  reverse: (lat, lng) => http.get('/places/reverse', { params: { lat, lng } }).then(data),
};
