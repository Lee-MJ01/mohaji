/**
 * 외부 지도 웹 길찾기 링크 생성 (F5: 카카오맵 · 네이버지도 · 구글지도).
 * 좌표가 있으면 좌표를 우선 사용해 목적지 오차를 줄이고, 없으면 이름·주소 검색으로 연결한다.
 */

const GOOGLE_MODES = {
  CAR: 'driving',
  TRANSIT: 'transit',
  WALK: 'walking',
};

function finiteNum(v) {
  const n = Number(v);
  return Number.isFinite(n) && n !== 0 ? n : null;
}

/** 관광지 · 일정 장소 · 경로 끝점 객체를 공통 형태로 정규화 */
export function normalizePlace(place, fallbackName = '') {
  if (!place) return null;
  const lat = finiteNum(place.latitude ?? place.lat ?? place.place?.lat);
  const lng = finiteNum(place.longitude ?? place.lng ?? place.place?.lng);
  const name = String(place.title || place.name || place.place?.name || fallbackName || '').trim();
  const addr = [place.addr1, place.addr2, place.addr, place.place?.addr].filter(Boolean).join(' ').trim();
  const query = [place.sidoName, name].filter(Boolean).join(' ').trim() || addr || name;
  if (!name && lat == null) return null;
  return { name: name || '목적지', lat, lng, addr, query };
}

function hasCoords(p) {
  return !!p && p.lat != null && p.lng != null;
}

/** 카카오맵 웹 길찾기 링크 */
export function kakaoDirectionsUrl(to, from = null) {
  const dst = normalizePlace(to);
  if (!dst) return '';
  const src = normalizePlace(from);
  if (hasCoords(src) && hasCoords(dst)) {
    return `https://map.kakao.com/link/from/${encodeURIComponent(src.name)},${src.lat},${src.lng}/to/${encodeURIComponent(dst.name)},${dst.lat},${dst.lng}`;
  }
  if (hasCoords(dst)) {
    return `https://map.kakao.com/link/to/${encodeURIComponent(dst.name)},${dst.lat},${dst.lng}`;
  }
  return `https://map.kakao.com/?q=${encodeURIComponent(dst.addr || dst.query)}`;
}

/** 네이버지도 웹 길찾기 링크 (좌표 기반 경로 리다이렉트, 좌표 없으면 검색) */
export function naverDirectionsUrl(to, from = null) {
  const dst = normalizePlace(to);
  if (!dst) return '';
  const src = normalizePlace(from);
  if (hasCoords(dst)) {
    const params = new URLSearchParams();
    if (hasCoords(src)) {
      params.set('slng', String(src.lng));
      params.set('slat', String(src.lat));
      params.set('stext', src.name);
    }
    params.set('elng', String(dst.lng));
    params.set('elat', String(dst.lat));
    params.set('etext', dst.name);
    params.set('menu', 'route');
    return `https://map.naver.com/index.nhn?${params.toString()}`;
  }
  return `https://map.naver.com/p/search/${encodeURIComponent(dst.query)}`;
}

/** 구글지도 웹 길찾기 링크 */
export function googleDirectionsUrl(to, from = null, mode = '') {
  const dst = normalizePlace(to);
  if (!dst) return '';
  const src = normalizePlace(from);
  const params = new URLSearchParams({ api: '1' });
  if (src) {
    params.set('origin', hasCoords(src) ? `${src.lat},${src.lng}` : src.query);
  }
  params.set('destination', hasCoords(dst) ? `${dst.lat},${dst.lng}` : dst.query);
  const gMode = GOOGLE_MODES[String(mode || '').toUpperCase()];
  if (gMode) params.set('travelmode', gMode);
  return `https://www.google.com/maps/dir/?${params.toString()}`;
}

/** 카카오맵 · 네이버지도 · 구글지도 길찾기 링크 묶음 */
export function buildDirectionLinks(to, from = null, mode = '') {
  const dst = normalizePlace(to);
  if (!dst) return [];
  return [
    { id: 'kakao', label: '카카오맵', short: '카카오', href: kakaoDirectionsUrl(dst, from) },
    { id: 'naver', label: '네이버지도', short: '네이버', href: naverDirectionsUrl(dst, from) },
    { id: 'google', label: '구글지도', short: '구글', href: googleDirectionsUrl(dst, from, mode) },
  ].filter((item) => item.href);
}
