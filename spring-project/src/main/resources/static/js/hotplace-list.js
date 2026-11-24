/* 핫플레이스 목록 (F105) : 스크랩북, 유형·지역 필터, 최신/인기 정렬, 좋아요 토글 */
(async function () {
  const box = $('#scrap');
  const chips = $('#type-chips');
  const qs = new URLSearchParams(location.search);
  const state = {
    contentTypeId: qs.get('contentTypeId') || '',
    sidoCode: qs.get('sidoCode') || '',
    sort: qs.get('sort') === 'popular' ? 'popular' : 'latest',
    page: Number(qs.get('page')) || 1,
  };

  chips.innerHTML = '<button type="button" class="sticker" data-id="">전체</button>' +
    CONTENT_TYPES.map((t) => `<button type="button" class="sticker" data-id="${t.id}" data-type="${t.id}"><span class="dot"></span>${t.name}</button>`).join('');
  chips.addEventListener('click', (e) => {
    const b = e.target.closest('.sticker');
    if (!b) return;
    state.contentTypeId = b.dataset.id;
    state.page = 1;
    load();
  });
  $('#f-sido').addEventListener('change', (e) => { state.sidoCode = e.target.value; state.page = 1; load(); });
  $('#f-sort').addEventListener('change', (e) => { state.sort = e.target.value; state.page = 1; load(); });

  function card(h) {
    const place = [h.sidoName, fmtShort(h.visitDate)].filter(Boolean).join(' · ');
    return `<div class="sc" data-pop>
      <a href="/hotplaces/${h.hotplaceId}">
        <img src="${esc(h.imagePath)}" alt="${esc(h.title)}" loading="lazy" onerror="this.style.minHeight='140px';this.alt='사진을 불러오지 못했어요'">
      </a>
      <div class="cap">
        <div><b>${esc(h.title)}</b><br><small>📍 ${esc(place)}</small></div>
        <button class="heart ${h.liked ? 'on' : ''}" type="button" data-like="${h.hotplaceId}" aria-pressed="${h.liked}" aria-label="좋아요">♥ <span>${h.likeCount}</span></button>
      </div>
    </div>`;
  }

  async function load() {
    const url = new URLSearchParams();
    if (state.contentTypeId) url.set('contentTypeId', state.contentTypeId);
    if (state.sidoCode) url.set('sidoCode', state.sidoCode);
    if (state.sort !== 'latest') url.set('sort', state.sort);
    if (state.page > 1) url.set('page', state.page);
    history.replaceState(null, '', '/hotplaces' + (url.toString() ? '?' + url : ''));
    chips.querySelectorAll('.sticker').forEach((c) => c.classList.toggle('on', c.dataset.id === String(state.contentTypeId)));
    $('#f-sort').value = state.sort;

    box.innerHTML = '<div class="sk-card skeleton" style="margin-bottom:26px;height:240px"></div>'.repeat(4);
    try {
      const res = await api('/api/hotplaces', { params: { ...state, size: 12 } });
      box.innerHTML = res.items.length ? res.items.map(card).join('')
        : emptyBox({ em: '📷', title: '아직 붙여 둔 사진이 없어요', desc: '내가 다녀온 곳을 첫 번째로 붙여 보세요.', action: '<a class="btn btn-coral" href="/hotplaces/new">📷 내 핫플 붙이기</a>' });
      observePop(box);
      renderPager($('#pager'), res, (p) => { state.page = p; load(); window.scrollTo({ top: 0 }); });
    } catch (e) {
      box.innerHTML = emptyBox({ em: '😢', title: '목록을 불러오지 못했어요', desc: e.message });
    }
  }

  // 좋아요 토글 (로그인 필요 : 401 이면 로그인 페이지로)
  box.addEventListener('click', async (e) => {
    const btn = e.target.closest('[data-like]');
    if (!btn) return;
    e.preventDefault();
    const id = btn.dataset.like;
    const wasOn = btn.classList.contains('on');
    try {
      const res = await api(`/api/hotplaces/${id}/like`, { method: wasOn ? 'DELETE' : 'POST' });
      btn.classList.toggle('on', res.liked);
      btn.setAttribute('aria-pressed', res.liked);
      btn.querySelector('span').textContent = res.likeCount;
      btn.classList.add('pop');
      setTimeout(() => btn.classList.remove('pop'), 220);
    } catch (err) { handleApiError(err); }
  });

  try {
    await fillSidoSelect($('#f-sido'), { placeholder: '전체 지역', selected: state.sidoCode });
  } catch (e) { toast(e.message, 'err'); }
  load();
})();
