import L from 'leaflet';

// Leaflet divIcon — 아이콘 HTML 은 고정 문자열과 숫자만 쓴다 (사용자 텍스트 금지)
const num = (v) => Number(v) || 0;

export function pinIcon(type, active = false) {
  return L.divIcon({
    className: '', iconSize: [28, 28], iconAnchor: [14, 28], popupAnchor: [0, -26],
    html: `<div class="pin ${active ? 'is-active' : ''}" data-type="${num(type)}"></div>`,
  });
}

/** 번호 핀 (여행 계획) */
export function numIcon(n, color, custom = false) {
  const safe = /^#[0-9a-fA-F]{3,8}$/.test(color) ? color : '#ff6f59';
  return L.divIcon({
    className: '', iconSize: [30, 30], iconAnchor: [15, 15],
    html: `<div class="pin-num${custom ? ' custom' : ''}" style="--c:${safe}">${num(n)}</div>`,
  });
}

/** 충전소 핀 : state = 'ok' | 'use' | 'off' */
export function evIcon(state) {
  const cls = state === 'use' ? 'use' : state === 'off' ? 'off' : '';
  return L.divIcon({
    className: '', iconSize: [24, 24], iconAnchor: [12, 12],
    html: `<div class="pin-ev ${cls}">⚡</div>`,
  });
}

/** 역·터미널·공항 핀 : mode = TRAIN | EXPRESS | INTERCITY | AIR (고정 이모지만) */
const STATION_EM = { TRAIN: '🚉', EXPRESS: '🚌', INTERCITY: '🚍', AIR: '✈️' };
export function stationIcon(mode, color) {
  const safe = /^#[0-9a-fA-F]{3,8}$/.test(color) ? color : '#2b2118';
  return L.divIcon({
    className: '', iconSize: [30, 30], iconAnchor: [15, 15],
    html: `<div class="pin-station" style="--c:${safe}">${STATION_EM[mode] || '📍'}</div>`,
  });
}

/** 출발지·귀가지 핀 (고정 이모지만) */
export function homeIcon(color) {
  const safe = /^#[0-9a-fA-F]{3,8}$/.test(color) ? color : '#2b2118';
  return L.divIcon({
    className: '', iconSize: [32, 32], iconAnchor: [16, 16],
    html: `<div class="pin-home" style="--c:${safe}">🏠</div>`,
  });
}

/** 주변 주차장 핀 (고정 이모지만) */
export function parkingIcon(active = false) {
  return L.divIcon({
    className: '', iconSize: [28, 28], iconAnchor: [14, 14],
    html: `<div class="pin-parking${active ? ' is-active' : ''}">🅿</div>`,
  });
}
