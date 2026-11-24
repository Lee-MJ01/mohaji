/* 공지 등록 / 수정 (F109, 관리자) : 상단 고정 스위치, 글자 수 카운터, 이탈 경고 */
(async function () {
  const root = $('#write');
  const id = Number(root.dataset.id) || null;
  const title = $('#f-title');
  const content = $('#f-content');
  const counter = $('#f-counter');
  let dirty = false;
  let submitting = false;

  const updateCounter = () => { counter.textContent = `${content.value.length} / 5000`; };
  content.addEventListener('input', () => { updateCounter(); dirty = true; });
  title.addEventListener('input', () => { dirty = true; title.classList.remove('invalid'); $('#f-title-hint').textContent = ''; });
  $('#f-pinned').addEventListener('change', () => { dirty = true; });
  window.addEventListener('beforeunload', (e) => { if (dirty && !submitting) { e.preventDefault(); e.returnValue = ''; } });

  if (id) {
    $('#f-heading').textContent = '공지 수정';
    $('#f-submit').textContent = '저장하기';
    $('#f-cancel').href = '/notices/' + id;
    try {
      const n = await api('/api/notices/' + id);
      title.value = n.title;
      content.value = n.content;
      $('#f-pinned').checked = !!n.pinned;
      updateCounter();
      dirty = false;
    } catch (e) { handleApiError(e); return; }
  }

  $('#notice-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = title.value.trim();
    const c = content.value.trim();
    if (!t) { title.classList.add('invalid'); $('#f-title-hint').textContent = '제목을 입력해 주세요.'; $('#f-title-hint').className = 'hint err'; title.focus(); return; }
    if (!c) { content.classList.add('invalid'); toast('내용을 입력해 주세요.', 'err'); content.focus(); return; }
    content.classList.remove('invalid');
    const body = { title: t, content: c, pinned: $('#f-pinned').checked };
    submitting = true;
    $('#f-submit').disabled = true;
    try {
      if (id) {
        await api('/api/notices/' + id, { method: 'PUT', body });
        toast('수정했어요', 'ok');
        setTimeout(() => { location.href = '/notices/' + id; }, 500);
      } else {
        const res = await api('/api/notices', { method: 'POST', body });
        toast('등록했어요', 'ok');
        setTimeout(() => { location.href = '/notices/' + res.id; }, 500);
      }
    } catch (err) {
      submitting = false;
      $('#f-submit').disabled = false;
      handleApiError(err);
    }
  });
})();
