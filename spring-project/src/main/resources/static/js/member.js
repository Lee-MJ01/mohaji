/* 회원 화면 (F107, F108) : body[data-page] 로 화면을 구분한다 */
(function () {
  const page = document.body.dataset.page;
  const ID_RULE = /^[a-z0-9]{4,20}$/;
  const EMAIL_ID_RULE = /^[A-Za-z0-9._%+-]+$/;
  const DOMAIN_RULE = /^[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

  const val = (id) => ($('#' + id)?.value ?? '').trim();
  const intOrNull = (id) => (val(id) ? Number(val(id)) : null);

  function emailOk() {
    if (!EMAIL_ID_RULE.test(val('emailId')) || !DOMAIN_RULE.test(val('emailDomain'))) {
      toast('이메일을 올바르게 입력해 주세요.', 'err');
      return false;
    }
    return true;
  }

  /** 비밀번호 + 확인 검사 (required=false 면 둘 다 비었을 때 통과) */
  function pwOk(required) {
    const pw = $('#userPw').value;
    const pw2 = $('#userPw2').value;
    const hint = $('#pw-hint');
    if (!required && !pw && !pw2) { hint.textContent = ''; return true; }
    if (pw.length < 8) { hint.className = 'hint err'; hint.textContent = '비밀번호는 8자 이상이어야 해요.'; return false; }
    if (pw !== pw2) { hint.className = 'hint err'; hint.textContent = '비밀번호가 서로 달라요.'; return false; }
    hint.className = 'hint ok'; hint.textContent = '비밀번호가 일치해요.';
    return true;
  }

  async function initRegion(selectedSido, selectedGugun) {
    const sido = $('#sidoCode');
    const gugun = $('#gugunCode');
    await fillSidoSelect(sido, { placeholder: '시·도 선택', selected: selectedSido ?? '' });
    await fillGugunSelect(gugun, sido.value, { placeholder: '구·군 선택', selected: selectedGugun ?? '' });
    sido.addEventListener('change', () => fillGugunSelect(gugun, sido.value, { placeholder: '구·군 선택' }));
  }

  function lock(form, on) {
    $$('button[type=submit]', form).forEach((b) => { b.disabled = on; });
  }

  // ---------------- 로그인 ----------------
  if (page === 'login') {
    const form = $('#login-form');
    const saved = localStorage.getItem('savedUserId');
    if (saved) { $('#userId').value = saved; $('#remember').checked = true; $('#userPw').focus(); }

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const msg = $('#login-msg');
      if (!val('userId') || !$('#userPw').value) { msg.textContent = '아이디와 비밀번호를 입력해 주세요.'; return; }
      lock(form, true);
      try {
        await api('/api/auth/login', { method: 'POST', body: { userId: val('userId'), userPw: $('#userPw').value } });
        if ($('#remember').checked) localStorage.setItem('savedUserId', val('userId'));
        else localStorage.removeItem('savedUserId');
        const redirect = new URLSearchParams(location.search).get('redirect');
        location.href = redirect && redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/';
      } catch (err) {
        msg.textContent = err.message;
        $('#userPw').value = '';
        lock(form, false);
      }
    });
  }

  // ---------------- 회원가입 ----------------
  if (page === 'join') {
    const form = $('#join-form');
    let checkedId = null;
    let idTimer;

    initRegion().catch((e) => toast(e.message, 'err'));

    $('#userId').addEventListener('input', () => {
      const hint = $('#id-hint');
      const id = val('userId');
      checkedId = null;
      clearTimeout(idTimer);
      if (!ID_RULE.test(id)) { hint.className = 'hint err'; hint.textContent = '영문 소문자와 숫자로 4~20자를 입력해 주세요.'; return; }
      hint.className = 'hint'; hint.textContent = '확인 중…';
      idTimer = setTimeout(async () => {
        try {
          const res = await api('/api/members/exists', { params: { userId: id } });
          if (val('userId') !== id) return;
          if (res.exists) { hint.className = 'hint err'; hint.textContent = '이미 사용 중인 아이디예요.'; }
          else { hint.className = 'hint ok'; hint.textContent = '사용할 수 있는 아이디예요.'; checkedId = id; }
        } catch (err) { hint.className = 'hint err'; hint.textContent = err.message; }
      }, 350);
    });
    $('#userPw2').addEventListener('input', () => pwOk(true));

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (checkedId !== val('userId')) { toast('아이디 중복 확인이 필요해요.', 'err'); $('#userId').focus(); return; }
      if (!pwOk(true)) { $('#userPw').focus(); return; }
      if (!val('userName')) { toast('이름을 입력해 주세요.', 'err'); return; }
      if (!emailOk()) return;
      lock(form, true);
      try {
        await api('/api/members', {
          method: 'POST',
          body: {
            userId: val('userId'), userPw: $('#userPw').value, userName: val('userName'),
            emailId: val('emailId'), emailDomain: val('emailDomain'),
            sidoCode: intOrNull('sidoCode'), gugunCode: intOrNull('gugunCode'),
          },
        });
        toast('가입을 환영해요! 로그인해 주세요.');
        setTimeout(() => { location.href = '/members/login'; }, 700);
      } catch (err) {
        toast(err.message, 'err');
        lock(form, false);
      }
    });
  }

  // ---------------- 아이디 / 비밀번호 찾기 ----------------
  if (page === 'find-id' || page === 'find-pw') {
    const form = $(page === 'find-id' ? '#find-id-form' : '#find-pw-form');
    const box = $('#result');
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      if ((page === 'find-pw' && !val('userId')) || !val('userName')) { toast('모든 항목을 입력해 주세요.', 'err'); return; }
      if (!emailOk()) return;
      const body = { userName: val('userName'), emailId: val('emailId'), emailDomain: val('emailDomain') };
      if (page === 'find-pw') body.userId = val('userId');
      lock(form, true);
      try {
        const res = await api(`/api/members/${page}`, { method: 'POST', body });
        box.className = 'result-box';
        box.innerHTML = page === 'find-id'
          ? `회원님의 아이디는<strong>${esc(res.userId)}</strong>`
          : `임시 비밀번호가 발급되었어요<strong>${esc(res.tempPassword)}</strong>
             <div class="muted" style="margin-top:6px;font-size:13px">로그인 후 내 정보 수정에서 꼭 바꿔 주세요.</div>`;
      } catch (err) {
        box.className = 'result-box err';
        box.textContent = err.message;
      } finally {
        lock(form, false);
      }
    });
  }

  // ---------------- 내 정보 ----------------
  if (page === 'mypage') {
    (async () => {
      try {
        const m = await api('/api/members/me');
        $('#avatar').textContent = (m.userName || '?').charAt(0);
        $('#p-name').textContent = m.userName;
        const region = [m.sidoName, m.gugunName].filter(Boolean).join(' ') || '선택하지 않음';
        const joined = m.joinDate ? fmtDate(m.joinDate) : '-';
        $('#p-id').textContent = `${m.userId} · ${joined} 가입`;
        $('#p-info').innerHTML = [
          ['아이디', m.userId], ['이름', m.userName], ['이메일', `${m.emailId}@${m.emailDomain}`],
          ['관심 지역', region], ['가입일', joined],
        ].map(([k, v]) => `<dt>${k}</dt><dd>${esc(v)}</dd>`).join('');
        if (m.role === 'ADMIN') $('#p-tags').innerHTML = '<span class="tag coral">관리자</span>';
        api('/api/members/me/stats').then((c) => {
          $('#p-tags').insertAdjacentHTML('beforeend',
            `<a class="tag" href="/plans">계획 ${c.plans}</a><a class="tag forest" href="/hotplaces">핫플 ${c.hotplaces}</a><a class="tag sky" href="/boards">글 ${c.boards}</a>`);
        }).catch(() => {});
      } catch (err) {
        if (err.status === 401) location.href = '/members/login?redirect=/members/mypage';
        else toast(err.message, 'err');
      }
    })();

    $('#btn-withdraw').addEventListener('click', async () => {
      const ok = await confirmModal({ title: '정말 탈퇴할까요?', message: '회원 정보가 모두 삭제되고 되돌릴 수 없어요.', okText: '탈퇴하기', danger: true });
      if (!ok) return;
      try {
        await api('/api/members/me', { method: 'DELETE' });
        localStorage.removeItem('savedUserId');
        location.href = '/';
      } catch (err) { toast(err.message, 'err'); }
    });
  }

  // ---------------- 내 정보 수정 ----------------
  if (page === 'modify') {
    const form = $('#modify-form');
    (async () => {
      try {
        const m = await api('/api/members/me');
        $('#userId').value = m.userId;
        $('#userName').value = m.userName;
        $('#emailId').value = m.emailId;
        $('#emailDomain').value = m.emailDomain;
        await initRegion(m.sidoCode, m.gugunCode);
      } catch (err) {
        if (err.status === 401) location.href = '/members/login?redirect=/members/modify';
        else toast(err.message, 'err');
      }
    })();
    $('#userPw2').addEventListener('input', () => pwOk(false));

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!val('userName')) { toast('이름을 입력해 주세요.', 'err'); return; }
      if (!emailOk() || !pwOk(false)) return;
      lock(form, true);
      try {
        await api('/api/members/me', {
          method: 'PUT',
          body: {
            userName: val('userName'), emailId: val('emailId'), emailDomain: val('emailDomain'),
            sidoCode: intOrNull('sidoCode'), gugunCode: intOrNull('gugunCode'),
            userPw: $('#userPw').value || null,
          },
        });
        toast('정보를 저장했어요.');
        setTimeout(() => { location.href = '/members/mypage'; }, 600);
      } catch (err) {
        toast(err.message, 'err');
        lock(form, false);
      }
    });
  }
})();
