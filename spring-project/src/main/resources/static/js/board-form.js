/* 글쓰기 / 수정 (F110) : 글자 수 카운터, 이탈 경고, 수정 모드는 data-id 로 구분 */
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
  window.addEventListener('beforeunload', (e) => { if (dirty && !submitting) { e.preventDefault(); e.returnValue = ''; } });

  if (id) {
    $('#f-heading').textContent = '글 수정';
    $('#f-submit').textContent = '저장하기';
    $('#f-cancel').href = '/boards/' + id;
    try {
      const b = await api('/api/boards/' + id);
      if (b.userId !== ME.userId) { toast('작성자만 수정할 수 있어요.', 'err'); setTimeout(() => { location.href = '/boards/' + id; }, 800); return; }
      title.value = b.title;
      content.value = b.content;
      updateCounter();
      dirty = false;
    } catch (e) { handleApiError(e); return; }
  }

  $('#board-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const t = title.value.trim();
    const c = content.value.trim();
    if (!t) { title.classList.add('invalid'); $('#f-title-hint').textContent = '제목을 입력해 주세요.'; $('#f-title-hint').className = 'hint err'; title.focus(); return; }
    if (!c) { content.classList.add('invalid'); toast('내용을 입력해 주세요.', 'err'); content.focus(); return; }
    content.classList.remove('invalid');
    submitting = true;
    $('#f-submit').disabled = true;
    try {
      if (id) {
        await api('/api/boards/' + id, { method: 'PUT', body: { title: t, content: c } });
        toast('수정했어요', 'ok');
        setTimeout(() => { location.href = '/boards/' + id; }, 500);
      } else {
        const res = await api('/api/boards', { method: 'POST', body: { title: t, content: c } });
        toast('등록했어요', 'ok');
        setTimeout(() => { location.href = '/boards/' + res.id; }, 500);
      }
    } catch (err) {
      submitting = false;
      $('#f-submit').disabled = false;
      handleApiError(err);
    }
  });
})();
