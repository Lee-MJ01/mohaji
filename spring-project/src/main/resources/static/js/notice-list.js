/* 공지사항 목록 (F109) : 제목+본문 검색, 상단 고정 공지 강조, 관리자에게만 글쓰기 버튼 */
(async function () {
  const SIZE = 10;
  const rows = $('#rows');
  const qs = new URLSearchParams(location.search);
  const state = { keyword: qs.get('keyword') || '', page: Number(qs.get('page')) || 1 };
  $('#s-keyword').value = state.keyword;
  if (ME.isAdmin) $('#btn-write').classList.remove('hidden');

  $('#search-form').addEventListener('submit', (e) => {
    e.preventDefault();
    state.keyword = $('#s-keyword').value.trim();
    state.page = 1;
    load();
  });
  rows.addEventListener('click', (e) => {
    const tr = e.target.closest('tr[data-id]');
    if (tr) location.href = '/notices/' + tr.dataset.id;
  });

  function rowHtml(n, label) {
    return `<tr data-id="${n.noticeId}" class="${n.pinned ? 'pinned' : ''}">
      <td class="num">${label}</td>
      <td class="ttl"><a href="/notices/${n.noticeId}">${esc(n.title)}</a></td>
      <td class="writer">${esc(n.userName)}</td>
      <td class="date">${fmtShort(n.createdAt)}</td>
      <td class="hit">${n.hit}</td>
    </tr>`;
  }

  async function load() {
    const url = new URLSearchParams();
    if (state.keyword) url.set('keyword', state.keyword);
    if (state.page > 1) url.set('page', state.page);
    history.replaceState(null, '', '/notices' + (url.toString() ? '?' + url : ''));

    rows.innerHTML = '<tr><td colspan="5"><div class="skeleton sk-line"></div></td></tr>'.repeat(4);
    try {
      const res = await api('/api/notices', { params: { ...state, size: SIZE } });
      $('#total').textContent = res.total.toLocaleString();
      if (!res.items.length) {
        rows.innerHTML = `<tr><td colspan="5">${emptyBox({ em: '📢', title: state.keyword ? '검색 결과가 없어요' : '등록된 공지가 없어요', desc: state.keyword ? '다른 검색어로 찾아보세요.' : '' })}</td></tr>`;
      } else {
        let seq = res.total - (res.page - 1) * res.size;
        let html = '';
        res.items.forEach((n) => {
          html += rowHtml(n, n.pinned ? '<span class="tag coral">공지</span>' : seq);
          if (!n.pinned) seq--;
        });
        rows.innerHTML = html;
      }
      renderPager($('#pager'), res, (p) => { state.page = p; load(); window.scrollTo({ top: 0 }); });
    } catch (e) {
      rows.innerHTML = `<tr><td colspan="5">${emptyBox({ em: '😢', title: '목록을 불러오지 못했어요', desc: e.message })}</td></tr>`;
    }
  }
  load();
})();
