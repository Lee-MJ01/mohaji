/* 여행 계획 목록 (F104) : 내 계획 / 공개된 계획 둘러보기, D-day 계산 */
(async function () {
  const box = $('#tickets');
  const pager = $('#pager');
  const tabs = $('#tabs');
  const qs = new URLSearchParams(location.search);
  const state = { tab: qs.get('tab') === 'public' ? 'public' : 'mine', page: Number(qs.get('page')) || 1 };

  const dayMs = 86400000;
  const toDay = (s) => new Date(String(s).slice(0, 10) + 'T00:00:00');
  function ddayLabel(p) {
    const today = new Date(); today.setHours(0, 0, 0, 0);
    const start = toDay(p.startDate);
    const end = toDay(p.endDate);
    if (end < today) return '<span class="dday" style="color:var(--muted)">다녀옴</span>';
    if (start <= today) return '<span class="dday">여행 중</span>';
    return `<span class="dday">D-${Math.round((start - today) / dayMs)}</span>`;
  }

  function ticket(p, showWriter) {
    const meta = [`📅 ${fmtShort(p.startDate)} – ${fmtShort(p.endDate)}`, `📍 ${p.itemCount}곳`];
    if (p.totalCost > 0) meta.push(`💰 ${won(p.totalCost)}`);
    const tag = showWriter
      ? `<span class="tag sky">✍ ${esc(p.userName)}</span>`
      : (p.isPublic ? '<span class="tag forest">공개</span>' : '<span class="tag plain">비공개</span>');
    return `<a class="ticket" href="/plans/${p.planId}" data-pop>
        <div class="ph">${imgOrBlank(p.thumbnail, p.title)}</div>
        <div class="bd">${ddayLabel(p)}<b>${esc(p.title)}</b>
          <div class="meta">${meta.map((m) => `<span>${esc(m)}</span>`).join('')}</div>
          <div>${tag}</div></div></a>`;
  }

  async function load() {
    const url = new URLSearchParams();
    if (state.tab === 'public') url.set('tab', 'public');
    if (state.page > 1) url.set('page', state.page);
    history.replaceState(null, '', '/plans' + (url.toString() ? '?' + url : ''));
    tabs.querySelectorAll('.sticker').forEach((b) => b.classList.toggle('on', b.dataset.tab === state.tab));
    $('h1.title', document).lastChild.textContent = state.tab === 'mine' ? '내 여행 계획' : '공개된 여행 계획';
    $('h1.title .hand').textContent = state.tab === 'mine' ? '떠날 날을 세어 봐요' : '다른 여행자의 일정';

    box.innerHTML = '<div class="sk-card skeleton" style="height:150px"></div>'.repeat(4);
    pager.innerHTML = '';
    try {
      if (state.tab === 'mine') {
        const list = await api('/api/plans/me');
        box.innerHTML = list.length ? list.map((p) => ticket(p, false)).join('')
          : emptyBox({ em: '🧳', title: '아직 여행 계획이 없어요', desc: '관광지를 담아 첫 번째 계획을 만들어 보세요.', action: '<a class="btn btn-coral" href="/plans/new">+ 첫 계획 만들기</a>' });
      } else {
        const res = await api('/api/plans/public', { params: { page: state.page, size: 8 } });
        box.innerHTML = res.items.length ? res.items.map((p) => ticket(p, true)).join('')
          : emptyBox({ em: '🔎', title: '공개된 계획이 아직 없어요', desc: '내 계획을 공개로 바꿔 먼저 공유해 보세요.' });
        renderPager(pager, res, (p) => { state.page = p; load(); window.scrollTo({ top: 0 }); });
      }
      observePop(box);
    } catch (e) {
      if (e.status === 401) return handleApiError(e);
      box.innerHTML = emptyBox({ em: '😢', title: '목록을 불러오지 못했어요', desc: e.message });
    }
  }

  tabs.addEventListener('click', (e) => {
    const b = e.target.closest('[data-tab]');
    if (!b) return;
    state.tab = b.dataset.tab;
    state.page = 1;
    load();
  });
  load();
})();
