import { onBeforeUnmount, onMounted } from 'vue';
import L from 'leaflet';

/**
 * Leaflet 지도 수명주기. 지도·마커는 일반 변수로만 들고 있다(ref 로 감싸면 프록시 때문에 오동작).
 * elRef : 지도를 그릴 요소의 템플릿 ref
 * 사용 : const m = useLeafletMap(el, { center, zoom }); m.whenReady(() => m.addMarker(...))
 */
export function useLeafletMap(elRef, { center = [36.35, 127.8], zoom = 7 } = {}) {
  let map = null;
  let layer = null;
  /** 작은 원형 점 전용 레이어와 캔버스 렌더러 (처음 점을 찍을 때 만든다) */
  let pointLayer = null;
  let pointRenderer = null;
  const readyCallbacks = [];
  /** 지도가 숨겨져(크기 0) 있을 때 미뤄 둔 맞추기 — 보이고 invalidate 할 때 다시 맞춘다 */
  let pendingFit = null;

  onMounted(() => {
    map = L.map(elRef.value, { scrollWheelZoom: true, zoomControl: true }).setView(center, zoom);
    // OpenStreetMap 타일. CARTO Voyager 는 2026 현재 API 키가 없으면 "API KEY REQUIRED" 워터마크 타일만 줘서 쓰지 않는다.
    // 대신 .leaflet-tile-pane 필터(app.css)로 색을 눌러 담백하게 보이게 한다
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors', maxZoom: 19,
    }).addTo(map);
    layer = L.layerGroup().addTo(map);
    readyCallbacks.splice(0).forEach((cb) => cb());
  });

  onBeforeUnmount(() => {
    if (map) map.remove();
    map = null;
    layer = null;
  });

  /**
   * 모바일 계획 화면 : 아래 목록 시트(.planner-side, 지도 위에 겹침)에 가린 만큼 아래 여백을 더한다 — 핀이 시트 밑에 숨지 않게.
   * PC(시트가 옆 칸)면 겹침이 0 이라 그대로
   */
  function avoidSheet(options) {
    const el = map?.getContainer();
    const sheet = el?.closest('.planner')?.querySelector('.planner-side');
    if (!sheet || !options?.padding) return options;
    const m = el.getBoundingClientRect();
    const r = sheet.getBoundingClientRect();
    const covered = r.left <= m.left + 1 && r.right >= m.right - 1 ? Math.max(0, m.bottom - Math.max(r.top, m.top)) : 0;
    if (!covered || covered > m.height * 0.8) return options;
    const [x, y] = options.padding;
    const { padding: _p, ...rest } = options;
    return { ...rest, paddingTopLeft: [x, y], paddingBottomRight: [x, y + covered] };
  }

  return {
    /** 지도가 만들어진 뒤에 실행 (이미 만들어졌으면 바로) */
    whenReady(cb) { if (map) cb(); else readyCallbacks.push(cb); },
    getMap: () => map,
    /** 마커 레이어를 비운다 (마커는 하나의 레이어 그룹에 모아 교체) */
    clear() { if (layer) layer.clearLayers(); },
    /**
     * 마커 추가. popup·tooltip 은 HTML 문자열이 아니라 DOM 노드(textContent 로 만든 것)를 넘긴다.
     * handlers : { click, mouseover, mouseout }
     */
    addMarker(latlng, icon, { popup, tooltip, handlers = {} } = {}) {
      if (!layer) return null;
      const m = L.marker(latlng, { icon });
      if (popup) m.bindPopup(popup);
      if (tooltip) m.bindTooltip(tooltip);
      Object.entries(handlers).forEach(([ev, fn]) => m.on(ev, fn));
      m.addTo(layer);
      return m;
    },
    /** 동선. 기본은 점선 — 실제 도로 경로선은 { dashArray: null } 로 실선 */
    addRoute(points, color, opts = {}) {
      if (layer && points.length > 1) L.polyline(points, { color, weight: 4, opacity: 0.9, lineCap: 'round', lineJoin: 'round', dashArray: '2 8', ...opts }).addTo(layer);
    },
    /**
     * 점들이 다 보이게 맞춘다. 먼저 크기를 다시 잰다 — 숨겨져 있다 막 보인 지도는 크기 0 으로 남아 있어
     * 그대로 맞추면 최대 확대(maxZoom)에 멈추고 장소가 화면 밖에 있게 된다. 아직 숨겨져 있으면 미뤄 둔다
     */
    fitTo(points, options = { padding: [40, 40], maxZoom: 14 }) {
      if (!map || !points.length) return;
      map.invalidateSize();
      const size = map.getSize();
      if (!size.x || !size.y) { pendingFit = [points, options]; return; }
      pendingFit = null;
      map.fitBounds(points, avoidSheet(options));
    },
    setView(latlng, z) { if (map) map.setView(latlng, z); },
    /** 숨겨져 있다가 보이는 지도 등 크기가 바뀐 뒤에 호출 */
    invalidate() {
      if (!map) return;
      setTimeout(() => {
        if (!map) return;
        map.invalidateSize();
        const size = map.getSize();
        if (pendingFit && size.x && size.y) { const [pts, opts] = pendingFit; pendingFit = null; map.fitBounds(pts, avoidSheet(opts)); }
      }, 250);
    },
    onMoveEnd(cb) { if (map) map.on('moveend', cb); },
    /**
     * 작은 원형 "지도 점" 수백 개를 한 번에 찍는다 (캔버스로 그려 가볍다). 큰 핀 레이어(clear)와 따로 관리한다.
     * points : [{ lat, lng, ... }] · colorOf(p) : 채움 색 · skip(p) : true 면 그리지 않음 · tooltipOf(p) : 이름 · onClick(p, circle)
     */
    setPoints(points, { colorOf, skip, tooltipOf, onClick, radius = 6 } = {}) {
      if (!map) return;
      if (!pointLayer) {
        pointRenderer = L.canvas({ padding: 0.5 });
        pointLayer = L.layerGroup().addTo(map);
      }
      pointLayer.clearLayers();
      points.forEach((p) => {
        if (skip?.(p) || p.lat == null || p.lng == null) return;
        const c = L.circleMarker([p.lat, p.lng], {
          renderer: pointRenderer, radius, weight: 1.5, color: '#2b2118',
          fillColor: colorOf ? colorOf(p) : '#ff6f59', fillOpacity: 0.9,
        });
        if (tooltipOf) c.bindTooltip(tooltipOf(p), { direction: 'top', offset: [0, -4] });
        if (onClick) c.on('click', () => onClick(p, c));
        c.addTo(pointLayer);
      });
    },
    clearPoints() { if (pointLayer) pointLayer.clearLayers(); },
  };
}

/** 팝업·툴팁용 DOM 노드 — 사용자/DB 텍스트는 textContent 로만 넣는다 */
export function textNode(lines, link) {
  const box = document.createElement('div');
  lines.forEach((text, i) => {
    const el = document.createElement(i === 0 ? 'b' : 'span');
    el.textContent = text;
    box.appendChild(el);
    box.appendChild(document.createElement('br'));
  });
  if (link) {
    const a = document.createElement('a');
    a.textContent = link.text;
    a.href = link.href;
    a.addEventListener('click', (e) => { e.preventDefault(); link.onClick?.(); });
    box.appendChild(a);
  }
  return box;
}
