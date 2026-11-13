/* 메인 : 테마 토글 + 빠른 검색, 오늘의 발견, 지역/테마 타일 */
(async function () {
  const sido = $('#q-sido');
  const gugun = $('#q-gugun');
  const segment = $('#q-segment');
  let contentTypeId = '';

  // 테마 토글
  segment.addEventListener('click', (e) => {
    const b = e.target.closest('button');
    if (!b) return;
    $$('button', segment).forEach((x) => x.classList.toggle('active', x === b));
    contentTypeId = b.dataset.type;
  });

  sido.addEventListener('change', () =>
    fillGugunSelect(gugun, sido.value, { placeholder: '구·군 (선택)' }).catch((e) => toast(e.message, 'err')));

  $('#quick-search').addEventListener('submit', (e) => {
    e.preventDefault();
    const qs = new URLSearchParams();
    if (sido.value) qs.append('sidoCode', sido.value);
    if (gugun.value) qs.append('gugunCode', gugun.value);
    if (contentTypeId) qs.append('contentTypeId', contentTypeId);
    const kw = $('#q-keyword').value.trim();
    if (kw) qs.append('keyword', kw);
    location.href = '/attractions' + (qs.toString() ? '?' + qs : '');
  });

  // 테마 타일
  $('#type-tiles').innerHTML = CONTENT_TYPES.map((t) => `
    <a class="tile" data-type="${t.id}" href="/attractions?contentTypeId=${t.id}">
      <div><span class="tile-dot" style="display:block"></span><b>${t.name}</b></div>
    </a>`).join('');

  // 오늘의 발견
  async function loadPicks() {
    const box = $('#picks');
    box.innerHTML = skeletonCards(6);
    try {
      const list = await api('/api/attractions/random', { params: { size: 6 } });
      box.innerHTML = list.length ? list.map(attractionCard).join('')
        : '<div class="empty"><b>추천할 장소가 없어요</b>데이터를 확인해 주세요.</div>';
    } catch (e) {
      box.innerHTML = `<div class="empty"><b>추천을 불러오지 못했어요</b>${esc(e.message)}</div>`;
    }
  }
  $('#btn-reroll').addEventListener('click', loadPicks);
  loadPicks();

  // 지역 타일 + 검색 셀렉트
  try {
    const sidos = await fillSidoSelect(sido, { placeholder: '어느 지역으로?' });
    $('#region-tiles').innerHTML = sidos.map((s) => `
      <a class="tile" href="/attractions?sidoCode=${s.sidoCode}">
        <div><b>${esc(s.sidoName)}</b><small>관광지 ${(s.attractionCount ?? 0).toLocaleString()}곳</small></div>
      </a>`).join('');
  } catch (e) {
    $('#region-tiles').innerHTML = `<div class="empty">${esc(e.message)}</div>`;
  }

  // 전체 장소 수
  api('/api/attractions', { params: { size: 1 } })
    .then((r) => { $('#stat-total').textContent = r.total.toLocaleString(); })
    .catch(() => {});
})();
