/* 관광지 찾기 (F101 ~ F103) : 지역/테마/키워드 검색 + 페이징 + 지도 */
(async function () {
  const PAGE_SIZE = 12;
  const PAGE_WINDOW = 10;

  const sido = $('#f-sido');
  const gugun = $('#f-gugun');
  const keyword = $('#f-keyword');
  const grid = $('#result-grid');
  const pager = $('#pager');

  // URL 쿼리 = 검색 상태 (새로고침, 뒤로가기, 링크 공유 가능)
  const qs = new URLSearchParams(location.search);
  const state = {
    sidoCode: qs.get('sidoCode') || '',
    gugunCode: qs.get('gugunCode') || '',
    contentTypeId: qs.get('contentTypeId') || '',
    keyword: qs.get('keyword') || '',
    page: Number(qs.get('page')) || 1,
  };

  // 지도
  const map = createMap('map');
  const markerLayer = L.layerGroup().addTo(map);
  const markers = new Map(); // no -> marker

  // 테마 칩
  const chips = $('#type-chips');
  chips.innerHTML = `<button type="button" class="chip" data-id="">전체</button>` +
    CONTENT_TYPES.map((t) => `<button type="button" class="chip" data-id="${t.id}" data-type="${t.id}"><span class="dot"></span>${t.name}</button>`).join('');
  const syncChips = () => $$('.chip', chips).forEach((c) => c.classList.toggle('active', c.dataset.id === String(state.contentTypeId)));
  chips.addEventListener('click', (e) => {
    const chip = e.target.closest('.chip');
    if (!chip) return;
    state.contentTypeId = chip.dataset.id;
    state.page = 1;
    search();
  });

  // 필터 폼
  sido.addEventListener('change', async () => {
    await fillGugunSelect(gugun, sido.value).catch((e) => toast(e.message, 'err'));
  });
  $('#filter-form').addEventListener('submit', (e) => {
    e.preventDefault();
    state.sidoCode = sido.value;
    state.gugunCode = gugun.value;
    state.keyword = keyword.value.trim();
    state.page = 1;
    search();
  });
  $('#btn-reset').addEventListener('click', async () => {
    Object.assign(state, { sidoCode: '', gugunCode: '', contentTypeId: '', keyword: '', page: 1 });
    sido.value = ''; keyword.value = '';
    await fillGugunSelect(gugun, '');
    search();
  });

  // 페이징
  pager.addEventListener('click', (e) => {
    const b = e.target.closest('button[data-page]');
    if (!b || b.disabled) return;
    state.page = Number(b.dataset.page);
    search();
    window.scrollTo({ top: 0, behavior: 'smooth' });
  });

  function renderPager(page, totalPages) {
    if (totalPages <= 1) { pager.innerHTML = ''; return; }
    const start = Math.max(1, Math.min(page - Math.floor(PAGE_WINDOW / 2), totalPages - PAGE_WINDOW + 1));
    const end = Math.min(totalPages, start + PAGE_WINDOW - 1);
    let html = `<button data-page="1" ${page === 1 ? 'disabled' : ''} aria-label="처음">«</button>
                <button data-page="${page - 1}" ${page === 1 ? 'disabled' : ''} aria-label="이전">‹</button>`;
    for (let p = start; p <= end; p++) html += `<button data-page="${p}" class="${p === page ? 'active' : ''}">${p}</button>`;
    html += `<button data-page="${page + 1}" ${page === totalPages ? 'disabled' : ''} aria-label="다음">›</button>
             <button data-page="${totalPages}" ${page === totalPages ? 'disabled' : ''} aria-label="마지막">»</button>`;
    pager.innerHTML = html;
  }

  function renderMarkers(items) {
    markerLayer.clearLayers();
    markers.clear();
    const pts = [];
    items.forEach((a) => {
      if (!a.latitude || !a.longitude) return;
      const m = L.marker([a.latitude, a.longitude], { icon: pinIcon(a.contentTypeId) })
        .bindPopup(`<b>${esc(a.title)}</b>${esc(areaText(a))}<br><a href="/attractions/${a.no}">자세히 보기 →</a>`);
      m.on('mouseover', () => highlight(a.no, true));
      m.on('mouseout', () => highlight(a.no, false));
      m.addTo(markerLayer);
      markers.set(a.no, { marker: m, type: a.contentTypeId });
      pts.push([a.latitude, a.longitude]);
    });
    if (pts.length) map.fitBounds(pts, { padding: [40, 40], maxZoom: 14 });
  }

  function highlight(no, on) {
    const card = grid.querySelector(`.a-card[data-no="${no}"]`);
    if (card) card.classList.toggle('is-active', on);
    const m = markers.get(Number(no));
    if (m) { m.marker.setIcon(pinIcon(m.type, on)); m.marker.setZIndexOffset(on ? 1000 : 0); }
  }
  grid.addEventListener('mouseover', (e) => { const c = e.target.closest('.a-card'); if (c) highlight(c.dataset.no, true); });
  grid.addEventListener('mouseout', (e) => { const c = e.target.closest('.a-card'); if (c) highlight(c.dataset.no, false); });

  async function search() {
    syncChips();
    const params = { ...state, size: PAGE_SIZE };
    const url = new URLSearchParams();
    Object.entries(state).forEach(([k, v]) => { if (v && !(k === 'page' && v === 1)) url.append(k, v); });
    history.replaceState(null, '', '/attractions' + (url.toString() ? '?' + url : ''));

    grid.innerHTML = skeletonCards(6);
    $('#result-count').textContent = '불러오는 중…';
    try {
      const res = await api('/api/attractions', { params });
      $('#result-count').innerHTML = `<b>${res.total.toLocaleString()}</b>곳을 찾았어요`;
      grid.innerHTML = res.items.length ? res.items.map(attractionCard).join('')
        : '<div class="empty"><b>조건에 맞는 장소가 없어요</b>지역이나 테마를 바꿔 보세요.</div>';
      renderPager(res.page, res.totalPages);
      renderMarkers(res.items);
    } catch (e) {
      $('#result-count').textContent = '';
      grid.innerHTML = `<div class="empty"><b>목록을 불러오지 못했어요</b>${esc(e.message)}</div>`;
      pager.innerHTML = '';
      markerLayer.clearLayers();
    }
  }

  // 초기 상태 복원
  keyword.value = state.keyword;
  try {
    await fillSidoSelect(sido, { selected: state.sidoCode });
    if (state.sidoCode) await fillGugunSelect(gugun, state.sidoCode, { selected: state.gugunCode });
  } catch (e) {
    toast(e.message, 'err');
  }
  search();
})();
