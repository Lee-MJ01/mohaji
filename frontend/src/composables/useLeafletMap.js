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
  const readyCallbacks = [];

  onMounted(() => {
    map = L.map(elRef.value, { scrollWheelZoom: true, zoomControl: true }).setView(center, zoom);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>', maxZoom: 19,
    }).addTo(map);
    layer = L.layerGroup().addTo(map);
    readyCallbacks.splice(0).forEach((cb) => cb());
  });

  onBeforeUnmount(() => {
    if (map) map.remove();
    map = null;
    layer = null;
  });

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
      if (layer && points.length > 1) L.polyline(points, { color, weight: 4, dashArray: '2 8', ...opts }).addTo(layer);
    },
    fitTo(points, options = { padding: [40, 40], maxZoom: 14 }) {
      if (map && points.length) map.fitBounds(points, options);
    },
    setView(latlng, z) { if (map) map.setView(latlng, z); },
    /** 숨겨져 있다가 보이는 지도 등 크기가 바뀐 뒤에 호출 */
    invalidate() { if (map) setTimeout(() => map && map.invalidateSize(), 250); },
    onMoveEnd(cb) { if (map) map.on('moveend', cb); },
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
