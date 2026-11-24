/* 자유게시판 목록 (F110) : 검색(제목/내용/작성자) + 페이징, 상태는 URL 쿼리에 보관 */
(async function () {
  const SIZE = 10;
  const rows = $('#rows');
  const qs = new URLSearchParams(location.search);
  const state = {
    field: ['TITLE', 'CONTENT', 'WRITER'].includes(qs.get('field')) ? qs.get('field') : 'TITLE',
    keyword: qs.get('keyword') || '',
    page: Number(qs.get('page')) || 1,
  };
  $('#s-field').value = state.field;
  $('#s-keyword').value = state.keyword;

  $('#search-form').addEventListener('submit', (e) => {
    e.preventDefault();
    state.field = $('#s-field').value;
    state.keyword = $('#s-keyword').value.trim();
    state.page = 1;
    load();
  });
  rows.addEventListener('click', (e) => {
    const tr = e.target.closest('tr[data-id]');
    if (tr) location.href = '/boards/' + tr.dataset.id;
  });

  async function load() {
    const url = new URLSearchParams();
    if (state.keyword) { url.set('field', state.field); url.set('keyword', state.keyword); }
    if (state.page > 1) url.set('page', state.page);
    history.replaceState(null, '', '/boards' + (url.toString() ? '?' + url : ''));

    rows.innerHTML = '<tr><td colspan="5"><div class="skeleton sk-line"></div></td></tr>'.repeat(5);
    try {
      const res = await api('/api/boards', { params: { ...state, size: SIZE } });
      $('#total').textContent = res.total.toLocaleString();
      rows.innerHTML = res.items.length ? res.items.map((b, i) => `
        <tr data-id="${b.boardId}">
          <td class="num">${res.total - (res.page - 1) * res.size - i}</td>
          <td class="ttl"><a href="/boards/${b.boardId}">${esc(b.title)}</a>${b.commentCount ? `<span class="cmt">[${b.commentCount}]</span>` : ''}</td>
          <td class="writer">${esc(b.userName)}</td>
          <td class="date">${fmtShort(b.createdAt)}</td>
          <td class="hit">${b.hit}</td>
        </tr>`).join('')
        : `<tr><td colspan="5">${emptyBox({ em: '💬', title: state.keyword ? '검색 결과가 없어요' : '아직 글이 없어요', desc: state.keyword ? '다른 검색어로 찾아보세요.' : '첫 번째 이야기를 들려 주세요.', action: '<a class="btn btn-coral" href="/boards/new">✎ 글쓰기</a>' })}</td></tr>`;
      renderPager($('#pager'), res, (p) => { state.page = p; load(); window.scrollTo({ top: 0 }); });
    } catch (e) {
      rows.innerHTML = `<tr><td colspan="5">${emptyBox({ em: '😢', title: '목록을 불러오지 못했어요', desc: e.message })}</td></tr>`;
    }
  }
  load();
})();
