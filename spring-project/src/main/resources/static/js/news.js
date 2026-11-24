/* 여행 뉴스 (F106) : 지역 필터·제목 검색·페이징, 원문은 새 창, 관리자에게만 "지금 수집" */
(async function () {
  const box = $('#memos');
  const chips = $('#region-chips');
  const sido = $('#f-sido');
  const MAJOR = [[1, '서울'], [6, '부산'], [39, '제주'], [32, '강원'], [31, '경기'], [2, '인천']];
  const qs = new URLSearchParams(location.search);
  const state = { sidoCode: qs.get('sidoCode') || '', keyword: qs.get('keyword') || '', page: Number(qs.get('page')) || 1 };
  $('#s-keyword').value = state.keyword;
  if (ME.isAdmin) $('#btn-crawl').classList.remove('hidden');

  chips.innerHTML = '<button type="button" class="sticker" data-id="">전체</button>' +
    MAJOR.map(([id, name]) => `<button type="button" class="sticker" data-id="${id}">${name}</button>`).join('');
  chips.addEventListener('click', (e) => {
    const b = e.target.closest('.sticker');
    if (!b) return;
    state.sidoCode = b.dataset.id; state.page = 1; load();
  });
  sido.addEventListener('change', () => { state.sidoCode = sido.value; state.page = 1; load(); });
  $('#search-form').addEventListener('submit', (e) => {
    e.preventDefault();
    state.keyword = $('#s-keyword').value.trim(); state.page = 1; load();
  });

  function memo(n) {
    const when = n.publishedAt ? fmtRelative(n.publishedAt) : '';
    const meta = [n.source, when, n.sidoName].filter(Boolean).join(' · ');
    return `<div class="memo" data-pop>
      <h3><span style="min-width:0;overflow-wrap:anywhere">${esc(n.title)}</span>
        <a href="${esc(n.link)}" target="_blank" rel="noopener noreferrer" style="flex:none;margin-left:8px">원문 ↗</a></h3>
      <p class="muted" style="font-size:13px">${esc(meta)}</p>
      ${n.summary ? `<p style="font-size:14px;margin-top:6px">${esc(n.summary.length > 90 ? n.summary.slice(0, 90) + '…' : n.summary)}</p>` : ''}
    </div>`;
  }

  async function load() {
    const url = new URLSearchParams();
    if (state.sidoCode) url.set('sidoCode', state.sidoCode);
    if (state.keyword) url.set('keyword', state.keyword);
    if (state.page > 1) url.set('page', state.page);
    history.replaceState(null, '', '/news' + (url.toString() ? '?' + url : ''));
    chips.querySelectorAll('.sticker').forEach((c) => c.classList.toggle('on', c.dataset.id === String(state.sidoCode)));
    sido.value = state.sidoCode;

    box.innerHTML = '<div class="memo skeleton" style="height:130px"></div>'.repeat(3);
    try {
      const res = await api('/api/news', { params: { ...state, size: 12 } });
      $('#total').textContent = res.total.toLocaleString();
      box.innerHTML = res.items.length ? res.items.map(memo).join('')
        : `<div style="grid-column:1/-1">${emptyBox({ em: '📰', title: '아직 모은 기사가 없어요', desc: state.keyword || state.sidoCode ? '조건을 바꿔 다시 찾아보세요.' : '잠시 후 자동으로 모아 와요. 관리자는 위의 수집 버튼을 눌러 주세요.' })}</div>`;
      observePop(box);
      renderPager($('#pager'), res, (p) => { state.page = p; load(); window.scrollTo({ top: 0 }); });
    } catch (e) {
      box.innerHTML = `<div style="grid-column:1/-1">${emptyBox({ em: '😢', title: '뉴스를 불러오지 못했어요', desc: e.message })}</div>`;
    }
  }

  $('#btn-crawl').addEventListener('click', async (e) => {
    const btn = e.currentTarget;
    btn.disabled = true;
    btn.textContent = '수집 중… (1분쯤 걸려요)';
    try {
      const r = await api('/api/admin/news/crawl', { method: 'POST' });
      toast(`새 기사 ${r.inserted}건을 담았어요`, 'ok');
      state.page = 1;
      load();
    } catch (err) { handleApiError(err); } finally { btn.disabled = false; btn.textContent = '↻ 지금 수집 (관리자)'; }
  });

  try { await fillSidoSelect(sido, { placeholder: '전체 지역', selected: state.sidoCode }); } catch (e) { toast(e.message, 'err'); }
  load();
})();
