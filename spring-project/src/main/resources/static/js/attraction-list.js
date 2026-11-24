/* 관광지 찾기 (F101 ~ F103) : 지역/테마/키워드 검색 + 페이징 + 지도 */
(async function () {
  const PAGE_SIZE = 12;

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
  const markers = new Map(); // no -> { marker, type }

  // 테마 스티커 (유형별 색 점)
  const chips = $('#type-chips');
  chips.innerHTML = '<button type="button" class="sticker" data-id="">전체</button>' +
    CONTENT_TYPES.map((t) => `<button type="button" class="sticker" data-id="${t.id}" data-type="${t.id}"><span class="dot"></span>${t.name}</button>`).join('');
  const syncChips = () => $$('.sticker', chips).forEach((c) => c.classList.toggle('on', c.dataset.id === String(state.contentTypeId)));
  chips.addEventListener('click', (e) => {
    const chip = e.target.closest('.sticker');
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

  function renderMarkers(items) {
    markerLayer.clearLayers();
    markers.clear();
    const pts = [];
    items.forEach((a) => {
      if (!a.latitude || !a.longitude) return;
      const m = L.marker([a.latitude, a.longitude], { icon: pinIcon(a.contentTypeId) })
        .bindPopup(`<b>${esc(a.title)}</b><br>${esc(areaText(a))}<br><a href="/attractions/${a.no}">자세히 보기 →</a>`);
      m.on('mouseover', () => highlight(a.no, true));
      m.on('mouseout', () => highlight(a.no, false));
      m.on('click', () => {
        const card = grid.querySelector(`.pc[data-no="${a.no}"]`);
        if (card) {
          $$('.pc.is-active', grid).forEach((c) => c.classList.remove('is-active'));
          card.classList.add('is-active');
          card.scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'center' });
        }
      });
      m.addTo(markerLayer);
      markers.set(a.no, { marker: m, type: a.contentTypeId });
      pts.push([a.latitude, a.longitude]);
    });
    if (pts.length) map.fitBounds(pts, { padding: [40, 40], maxZoom: 14 });
  }

  function highlight(no, on) {
    const card = grid.querySelector(`.pc[data-no="${no}"]`);
    if (card) card.classList.toggle('is-active', on);
    const m = markers.get(Number(no));
    if (m) { m.marker.setIcon(pinIcon(m.type, on)); m.marker.setZIndexOffset(on ? 1000 : 0); }
  }
  grid.addEventListener('mouseover', (e) => { const c = e.target.closest('.pc'); if (c) highlight(c.dataset.no, true); });
  grid.addEventListener('mouseout', (e) => { const c = e.target.closest('.pc'); if (c) highlight(c.dataset.no, false); });

  async function search() {
    syncChips();
    const url = new URLSearchParams();
    Object.entries(state).forEach(([k, v]) => { if (v && !(k === 'page' && v === 1)) url.append(k, v); });
    history.replaceState(null, '', '/attractions' + (url.toString() ? '?' + url : ''));

    grid.innerHTML = skeletonCards(6);
    $('#result-count').textContent = '불러오는 중…';
    try {
      const res = await api('/api/attractions', { params: { ...state, size: PAGE_SIZE } });
      $('#result-count').innerHTML = `<b>${res.total.toLocaleString()}</b> 곳을 찾았어요`;
      grid.innerHTML = res.items.length
        ? res.items.map((a) => pcCard(a, { addable: true })).join('')
        : emptyBox({ title: '조건에 맞는 장소가 없어요', desc: '지역이나 테마를 바꿔 보세요.' });
      observePop(grid);
      renderPager(pager, res, (p) => { state.page = p; search(); window.scrollTo({ top: 0, behavior: reduceMotion ? 'auto' : 'smooth' }); });
      renderMarkers(res.items);
    } catch (e) {
      $('#result-count').textContent = '';
      grid.innerHTML = emptyBox({ em: '😢', title: '목록을 불러오지 못했어요', desc: e.message });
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
