/* 전기차 충전소 (F114) : 시도 선택 / 내 위치, 사용 가능만, 목록 클릭 → 지도 이동·팝업 */
(async function () {
  // 시도 코드 → 중심 좌표 (선택한 지역으로 지도를 옮기고 그 주변 충전소를 찾는다)
  const CENTER = {
    1: [37.5665, 126.978], 2: [37.4563, 126.7052], 3: [36.3504, 127.3845], 4: [35.8714, 128.6014], 5: [35.1595, 126.8526],
    6: [35.1796, 129.0756], 7: [35.5384, 129.3114], 8: [36.48, 127.289], 31: [37.275, 127.0094], 32: [37.7519, 128.8761],
    33: [36.6424, 127.489], 34: [36.8151, 127.1139], 35: [36.5684, 128.7294], 36: [35.228, 128.6811], 37: [35.8242, 127.148],
    38: [34.9507, 127.4872], 39: [33.4996, 126.5312],
  };
  const sidoSel = $('#f-sido');
  const list = $('#ev-list');
  const map = createMap('evMap');
  const layer = L.layerGroup().addTo(map);
  const markers = new Map();
  let stations = [];
  let center = CENTER[1];
  let radius = 20;

  const qs = new URLSearchParams(location.search);
  try {
    const sidos = await fillSidoSelect(sidoSel, { placeholder: '지역을 골라 주세요' });
    const initial = qs.get('sidoCode') && CENTER[qs.get('sidoCode')] ? qs.get('sidoCode') : '1';
    sidoSel.value = initial;
    center = CENTER[initial];
  } catch (e) { toast(e.message, 'err'); }

  const stateLabel = (s) => (s.state === 'ok' ? `대기 ${s.available} / ${s.total}` : s.state === 'use' ? `충전중 ${s.charging} / ${s.total}` : '점검중');
  const stateClass = (s) => (s.state === 'ok' ? 'forest' : s.state === 'use' ? '' : 'plain');

  function render() {
    const only = $('#f-avail').checked;
    const view = stations.filter((s) => !only || s.available > 0);
    $('#ev-count').innerHTML = `<b>${view.length}</b>곳`;
    layer.clearLayers();
    markers.clear();
    list.innerHTML = view.length ? view.map((s) => `
      <div class="panel" style="padding:16px;cursor:pointer" data-id="${esc(s.statId)}" data-pop>
        <div style="display:flex;justify-content:space-between;gap:8px"><b style="color:var(--ink)">${esc(s.statNm)}</b><span class="tag ${stateClass(s)}">${stateLabel(s)}</span></div>
        <p class="muted" style="font-size:13px">${esc(s.addr)} · ${s.fast ? '급속' : '완속'} · ${esc(s.useTime || '시간 정보 없음')} · ${s.distanceKm}km</p>
      </div>`).join('')
      : emptyBox({ em: '⚡', title: '조건에 맞는 충전소가 없어요', desc: '다른 지역을 고르거나 반경을 넓혀 보세요.' });
    observePop(list);
    const pts = [];
    view.forEach((s) => {
      const m = L.marker([s.lat, s.lng], { icon: evIcon(s.state) })
        .bindPopup(`<b>${esc(s.statNm)}</b><br>${stateLabel(s)} · ${s.fast ? '급속' : '완속'}<br>${esc(s.busiNm || '')}`).addTo(layer);
      markers.set(s.statId, m);
      pts.push([s.lat, s.lng]);
    });
    if (pts.length) map.fitBounds(pts, { padding: [40, 40], maxZoom: 14 });
    else map.setView(center, 11);
  }

  async function load() {
    list.innerHTML = skeletonCards(3).replaceAll('sk-card skeleton', 'sk-card skeleton" style="height:84px');
    $('#ev-count').textContent = '불러오는 중…';
    try {
      const res = await api('/api/ev-chargers', { params: { lat: center[0], lng: center[1], radiusKm: radius } });
      stations = res.stations;
      $('#mock-tag').classList.toggle('hidden', !res.mock);
      render();
    } catch (e) {
      list.innerHTML = emptyBox({ em: '😢', title: '충전소를 불러오지 못했어요', desc: e.message });
      $('#ev-count').textContent = '';
    }
  }

  list.addEventListener('click', (e) => {
    const card = e.target.closest('[data-id]');
    const m = card && markers.get(card.dataset.id);
    if (!m) return;
    map.flyTo(m.getLatLng(), 16, { duration: reduceMotion ? 0 : 0.6 });
    m.openPopup();
  });
  $('#ev-form').addEventListener('submit', (e) => {
    e.preventDefault();
    if (!sidoSel.value) { toast('지역을 골라 주세요.', 'err'); return; }
    center = CENTER[sidoSel.value];
    radius = 20;
    load();
  });
  $('#f-avail').addEventListener('change', render);
  $('#btn-locate').addEventListener('click', () => {
    if (!navigator.geolocation) { toast('이 브라우저는 위치 정보를 지원하지 않아요.', 'err'); return; }
    navigator.geolocation.getCurrentPosition(
      (pos) => { center = [pos.coords.latitude, pos.coords.longitude]; radius = 5; load(); },
      () => toast('내 위치를 가져오지 못했어요. 지역을 직접 골라 주세요.', 'err'),
      { timeout: 8000 });
  });

  setTimeout(() => map.invalidateSize(), 200);
  load();
})();
