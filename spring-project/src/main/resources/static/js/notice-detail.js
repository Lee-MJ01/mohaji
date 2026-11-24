/* 공지 상세 (F109) : 관리자에게만 수정·삭제 버튼 (서버에서도 다시 검사) */
(async function () {
  const root = $('#article');
  const id = Number(root.dataset.id);

  try {
    const n = await api('/api/notices/' + id);
    document.title = `${n.title} · EnjoyTrip`;
    $('#a-title').textContent = n.title;
    $('#a-writer').textContent = '✍ ' + n.userName;
    $('#a-date').textContent = '🕑 ' + fmtDate(n.createdAt) + ' ' + String(n.createdAt).slice(11, 16);
    $('#a-hit').textContent = '👀 ' + n.hit;
    $('#a-body').textContent = n.content;
    if (n.pinned) $('#a-pin').classList.remove('hidden');

    if (ME.isAdmin) {
      $('#a-actions').innerHTML = `<a class="btn btn-sm" href="/notices/${id}/edit">수정</a>
        <button class="btn btn-sm btn-danger" type="button" id="btn-del">삭제</button>`;
      $('#btn-del').addEventListener('click', async () => {
        const ok = await confirmModal({ title: '공지를 삭제할까요?', message: '삭제하면 되돌릴 수 없어요.', okText: '삭제', danger: true });
        if (!ok) return;
        try {
          await api('/api/notices/' + id, { method: 'DELETE' });
          toast('삭제했어요', 'ok');
          setTimeout(() => { location.href = '/notices'; }, 500);
        } catch (e) { handleApiError(e); }
      });
    }
  } catch (e) {
    root.innerHTML = emptyBox({
      em: '🧭', title: e.status === 404 ? '공지를 찾을 수 없어요' : '공지를 불러오지 못했어요', desc: e.message,
      action: '<a class="btn btn-coral" href="/notices">목록으로</a>',
    });
  }
})();
