/* 게시글 상세 + 댓글 (F110) : 수정·삭제 버튼은 작성자/관리자에게만 보인다 (서버에서도 다시 검사) */
(async function () {
  const root = $('#article');
  const id = Number(root.dataset.id);

  const initial = (name) => esc((name || '?').charAt(0));

  async function loadArticle() {
    try {
      const b = await api('/api/boards/' + id);
      document.title = `${b.title} · EnjoyTrip`;
      $('#a-title').textContent = b.title;
      $('#a-writer').textContent = '✍ ' + b.userName;
      $('#a-date').textContent = '🕑 ' + fmtDate(b.createdAt) + ' ' + String(b.createdAt).slice(11, 16);
      $('#a-hit').textContent = '👀 ' + b.hit;
      $('#a-body').textContent = b.content;

      const mine = ME.loggedIn && ME.userId === b.userId;
      let html = '';
      if (mine) html += `<a class="btn btn-sm" href="/boards/${id}/edit">수정</a>`;
      if (mine || ME.isAdmin) html += '<button class="btn btn-sm btn-danger" type="button" id="btn-del">삭제</button>';
      $('#a-actions').innerHTML = html;
      const del = $('#btn-del');
      if (del) del.addEventListener('click', async () => {
        const ok = await confirmModal({ title: '글을 삭제할까요?', message: '삭제하면 댓글도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true });
        if (!ok) return;
        try {
          await api('/api/boards/' + id, { method: 'DELETE' });
          toast('삭제했어요', 'ok');
          setTimeout(() => { location.href = '/boards'; }, 500);
        } catch (e) { handleApiError(e); }
      });
      return true;
    } catch (e) {
      root.innerHTML = emptyBox({
        em: '🧭', title: e.status === 404 ? '글을 찾을 수 없어요' : '글을 불러오지 못했어요', desc: e.message,
        action: '<a class="btn btn-coral" href="/boards">목록으로</a>',
      });
      return false;
    }
  }

  async function loadComments() {
    try {
      const list = await api(`/api/boards/${id}/comments`);
      $('#c-title').textContent = `댓글 ${list.length}`;
      $('#c-list').innerHTML = list.length ? list.map((c) => `
        <div class="comment">
          <span class="avatar">${initial(c.userName)}</span>
          <div><b>${esc(c.userName)}</b> <small class="muted">${fmtShort(c.createdAt)} ${String(c.createdAt).slice(11, 16)}</small><p>${esc(c.content)}</p></div>
          ${ME.loggedIn && (ME.userId === c.userId || ME.isAdmin)
            ? `<button class="btn btn-ghost btn-sm" type="button" data-del="${c.commentId}">삭제</button>` : '<span></span>'}
        </div>`).join('') : '<p class="muted" style="padding:12px 0">첫 댓글을 남겨 보세요.</p>';
    } catch (e) { toast(e.message, 'err'); }
  }

  $('#c-list').addEventListener('click', async (e) => {
    const b = e.target.closest('[data-del]');
    if (!b) return;
    const ok = await confirmModal({ title: '댓글을 삭제할까요?', message: '삭제하면 되돌릴 수 없어요.', okText: '삭제', danger: true });
    if (!ok) return;
    try {
      await api('/api/comments/' + b.dataset.del, { method: 'DELETE' });
      toast('삭제했어요', 'ok');
      loadComments();
    } catch (err) { handleApiError(err); }
  });

  $('#c-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!ME.loggedIn) { handleApiError({ status: 401 }); return; }
    const input = $('#c-input');
    const text = input.value.trim();
    if (!text) { toast('댓글을 입력해 주세요.', 'err'); input.focus(); return; }
    try {
      await api(`/api/boards/${id}/comments`, { method: 'POST', body: { content: text } });
      input.value = '';
      loadComments();
    } catch (err) { handleApiError(err); }
  });

  if (await loadArticle()) loadComments();
})();
