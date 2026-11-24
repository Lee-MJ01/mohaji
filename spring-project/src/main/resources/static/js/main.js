/* 메인 : 빠른 검색, 오늘 도착한 엽서, 지역별 탑승권 (Step 10 에서 전면 개편) */
(async function () {
  const sido = $('#q-sido');
  const gugun = $('#q-gugun');
  const segment = $('#q-segment');
  let contentTypeId = '';

  segment.addEventListener('click', (e) => {
    const b = e.target.closest('button');
    if (!b) return;
    segment.querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b));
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

  async function loadPicks() {
    const box = $('#picks');
    box.innerHTML = skeletonCards(6);
    try {
      const list = await api('/api/attractions/random', { params: { size: 6 } });
      box.innerHTML = list.length ? list.map((a) => pcCard(a, { addable: true })).join('')
        : emptyBox({ title: '추천할 장소가 없어요', desc: '데이터를 확인해 주세요.' });
      observePop(box);
    } catch (e) {
      box.innerHTML = emptyBox({ em: '😢', title: '추천을 불러오지 못했어요', desc: e.message });
    }
  }
  $('#btn-reroll').addEventListener('click', loadPicks);
  loadPicks();

  try {
    const sidos = await fillSidoSelect(sido, { placeholder: '어느 지역으로?' });
    $('#region-tiles').innerHTML = sidos.map((s) => `
      <a class="pass" href="/attractions?sidoCode=${s.sidoCode}" data-pop>
        <div class="l"><small>BOARDING PASS</small><b>${esc(s.sidoName)}</b>
          <small>관광지 ${(s.attractionCount ?? 0).toLocaleString()}곳</small></div>
        <div class="r">TICKET</div>
      </a>`).join('');
    observePop($('#region-tiles'));
  } catch (e) {
    $('#region-tiles').innerHTML = emptyBox({ title: '지역을 불러오지 못했어요', desc: e.message });
  }

  api('/api/attractions', { params: { size: 1 } })
    .then((r) => { $('#stat-total').textContent = r.total.toLocaleString(); })
    .catch(() => {});
})();
