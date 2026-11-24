/* 메인 (포스트카드 디자인) : 히어로 검색·폴라로이드, 시도 띠, 오늘 도착한 엽서, 탑승권, 여행 노트 미리보기, 핫플 스크랩북, 커뮤니티 메모 */
(async function () {
  const SHORT = { 8: '세종', 31: '경기', 32: '강원', 33: '충북', 34: '충남', 35: '경북', 36: '경남', 37: '전북', 38: '전남', 39: '제주' };
  const CODE = { 1: 'SEL', 2: 'ICN', 3: 'TJN', 4: 'TAE', 5: 'KWJ', 6: 'PUS', 7: 'USN', 8: 'SJN', 31: 'GGI', 32: 'GWN', 33: 'CBK', 34: 'CNM', 35: 'GSB', 36: 'GSN', 37: 'JBK', 38: 'JNM', 39: 'CJU' };
  const PASS_COLORS = ['#ffc93c', '#8ecae6', '#ff9f8f', '#95d5b2'];
  const shortName = (s) => SHORT[s.sidoCode] || s.sidoName;
  const sido = $('#q-sido');
  const gugun = $('#q-gugun');
  let contentTypeId = '';

  // ---------- 1. 히어로 : 검색 ----------
  $('#q-segment').addEventListener('click', (e) => {
    const b = e.target.closest('button');
    if (!b) return;
    $('#q-segment').querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b));
    contentTypeId = b.dataset.type;
  });
  sido.addEventListener('change', () => fillGugunSelect(gugun, sido.value, { placeholder: '구·군' }).catch((e) => toast(e.message, 'err')));
  $('#quick-search').addEventListener('submit', (e) => {
    e.preventDefault();
    const qs = new URLSearchParams();
    if (sido.value) qs.append('sidoCode', sido.value);
    if (gugun.value) qs.append('gugunCode', gugun.value);
    if (contentTypeId) qs.append('contentTypeId', contentTypeId);
    const kw = $('#q-keyword').value.trim();
    if (kw) qs.append('keyword', kw);
    location.href = '/attractions' + (qs.toString() ? '?' + qs : '');
  });

  // ---------- 3. 오늘 도착한 엽서 (+ 1-1 폴라로이드 3장) ----------
  async function loadPicks(first) {
    const box = $('#picks');
    box.innerHTML = skeletonCards(6);
    try {
      const list = await api('/api/attractions/random', { params: { size: 6 } });
      box.innerHTML = list.length ? list.map((a) => pcCard(a, { addable: true })).join('')
        : emptyBox({ title: '추천할 장소가 없어요', desc: '데이터를 확인해 주세요.' });
      observePop(box);
      if (first) {
        const photos = list.filter((a) => a.firstImage1).slice(0, 3);
        $('#stack').querySelectorAll('.polaroid').forEach((fig, i) => {
          const a = photos[i];
          if (!a) return;
          fig.querySelector('img').src = a.firstImage1;
          fig.querySelector('img').alt = a.title;
          fig.querySelector('figcaption').textContent = a.title.length > 10 ? a.title.slice(0, 10) + '…' : a.title;
          fig.addEventListener('click', () => { location.href = '/attractions/' + a.no; });
        });
      }
    } catch (e) {
      box.innerHTML = emptyBox({ em: '😢', title: '추천을 불러오지 못했어요', desc: e.message });
    }
  }
  $('#btn-reroll').addEventListener('click', () => loadPicks(false));
  loadPicks(true);

  // ---------- 2. 띠 + 4. 탑승권 + 시도 셀렉트 ----------
  try {
    const sidos = await fillSidoSelect(sido, { placeholder: '어느 지역?' });
    const total = sidos.reduce((a, s) => a + (s.attractionCount || 0), 0);
    $('#stat-total').textContent = total.toLocaleString();
    $('#sido-count').textContent = sidos.length;
    const names = sidos.map((s) => `<span>${esc(shortName(s))}</span>`).join('');
    $('#marquee').innerHTML = names + names;                      // 2번 반복해야 끊김 없이 흐른다
    $('#region-tiles').innerHTML = sidos.map((s, i) => `
      <a class="pass" href="/attractions?sidoCode=${s.sidoCode}" data-pop>
        <div class="l"><small>${CODE[s.sidoCode] || 'KOR'} · 관광지 ${(s.attractionCount ?? 0).toLocaleString()}</small><b>${esc(shortName(s))}</b></div>
        <div class="r" style="--c:${PASS_COLORS[i % 4]}">BOARDING</div>
      </a>`).join('');
    observePop($('#region-tiles'));
  } catch (e) {
    $('#region-tiles').innerHTML = emptyBox({ title: '지역을 불러오지 못했어요', desc: e.message });
  }

  // ---------- 5. 여행 노트 미리보기 (로그인하면 가장 가까운 내 계획, 아니면 최신 공개 계획) ----------
  async function loadNote() {
    const box = $('#note-box');
    const empty = (desc) => { box.innerHTML = emptyBox({ em: '🧳', title: '아직 보여 드릴 계획이 없어요', desc, action: '<a class="btn btn-coral" href="/plans/new">+ 첫 계획 만들기</a>' }); };
    try {
      let plan = null;
      if (ME.loggedIn) {
        const mine = await api('/api/plans/me');
        const today = new Date().toISOString().slice(0, 10);
        const upcoming = mine.filter((p) => String(p.endDate) >= today).sort((a, b) => String(a.startDate).localeCompare(String(b.startDate)));
        plan = upcoming[0] || mine[0] || null;
        $('#note-sub').textContent = plan ? '내 계획 중 가장 가까운 일정이에요' : '';
      }
      if (!plan) {
        const pub = await api('/api/plans/public', { params: { size: 1 } });
        plan = pub.items[0] || null;
        $('#note-sub').textContent = plan ? '다른 여행자가 공개한 최신 계획이에요' : '';
      }
      if (!plan) { empty('관광지를 담아 나만의 일정을 만들어 보세요.'); return; }
      const detail = await api(`/api/plans/${plan.planId}`);
      renderNote(detail);
    } catch (e) { empty(e.message); }
  }

  function renderNote(detail) {
    const p = detail.plan;
    const n = Math.round((new Date(String(p.endDate).slice(0, 10)) - new Date(String(p.startDate).slice(0, 10))) / 86400000) + 1;
    const days = Array.from({ length: n }, () => []);
    detail.items.forEach((it) => { if (days[it.dayNo - 1]) days[it.dayNo - 1].push(it); });
    const spent = detail.items.reduce((a, it) => a + (Number(it.cost) || 0), 0);
    let km = 0;
    days.forEach((items) => { for (let i = 1; i < items.length; i++) { const a = items[i - 1]; const b = items[i]; if (a.latitude && b.latitude) km += haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]); } });
    $('#note-box').innerHTML = `<div class="note" data-pop>
      <div class="page">
        <h3>${esc(p.title)} ☀</h3>
        <div class="dayt" id="note-days">${days.slice(0, 5).map((_, d) => `<button type="button" data-d="${d}" class="${d === 0 ? 'on' : ''}" style="--c:${dayColor(d)}">Day ${d + 1}</button>`).join('')}</div>
        <div class="todo" id="note-todo"></div>
        <div class="total">총 경비 <u>${won(spent)}</u> · 이동 <u>${km.toFixed(1)}km</u></div>
        <div class="note-actions"><a class="btn btn-coral btn-sm" href="/plans/${p.planId}">플래너 열기</a>${detail.mine ? `<a class="btn btn-sm" href="/plans/${p.planId}/edit">✎ 수정</a>` : ''}</div>
      </div>
      <div class="map-side"><div class="map" id="note-map"></div><div class="wx-card" id="note-wx"><b>여행 날씨</b><br><span class="muted">불러오는 중…</span></div></div>
    </div>`;
    observePop($('#note-box'));
    const todo = $('#note-todo');
    const showDay = (d) => {
      $('#note-days').querySelectorAll('button').forEach((b) => b.classList.toggle('on', Number(b.dataset.d) === d));
      todo.innerHTML = days[d].length ? days[d].map((it, i) => `<div class="it" style="--c:${dayColor(d)}"><span class="n">${i + 1}</span>
        <div><b>${esc(it.title)}</b><small>${esc(it.visitTime ? String(it.visitTime).slice(0, 5) : '시간 미정')}</small></div>
        ${it.cost ? `<span class="cost">${won(it.cost)}</span>` : ''}</div>`).join('') : '<p class="muted" style="padding:6px 0">이 날은 아직 비어 있어요.</p>';
    };
    $('#note-days').addEventListener('click', (e) => { const b = e.target.closest('[data-d]'); if (b) showDay(Number(b.dataset.d)); });
    showDay(0);

    const map = createMap('note-map');
    const pts = [];
    days.forEach((items, d) => {
      const line = [];
      items.forEach((it, i) => {
        if (!it.latitude || !it.longitude) return;
        const pt = [it.latitude, it.longitude]; pts.push(pt); line.push(pt);
        L.marker(pt, { icon: numIcon(i + 1, dayColor(d)) }).bindTooltip(esc(it.title)).addTo(map);
      });
      if (line.length > 1) L.polyline(line, { color: dayColor(d), weight: 4, dashArray: '2 8' }).addTo(map);
    });
    if (pts.length) map.fitBounds(pts, { padding: [50, 50], maxZoom: 13 });
    setTimeout(() => map.invalidateSize(), 250);

    // 날씨·일출일몰 카드 (첫 장소 기준, 날씨는 키가 없으면 일출·일몰만)
    const first = detail.items.find((it) => it.latitude && it.longitude);
    const wx = $('#note-wx');
    if (!first) { wx.remove(); return; }
    Promise.allSettled([api('/api/weather', { params: { lat: first.latitude, lng: first.longitude } }),
      api('/api/sun', { params: { lat: first.latitude, lng: first.longitude } })]).then(([w, s]) => {
      let html = `<b>${esc(first.sidoName || '여행지')} 날씨</b><br>`;
      if (w.status === 'fulfilled' && w.value.available) {
        html += w.value.days.slice(0, 2).map((d) => `${WEEK_KR[new Date(d.date + 'T00:00:00').getDay()]} ${WEATHER_EMOJI[String(d.icon).slice(0, 2)] || ''} ${d.max}°`).join(' · ') + '<br>';
      } else { html += '<span class="muted">날씨는 키 설정 후 볼 수 있어요</span><br>'; }
      if (s.status === 'fulfilled') html += `🌅 ${s.value.sunrise} 🌇 ${s.value.sunset}`;
      wx.innerHTML = html;
    });
  }
  loadNote();

  // ---------- 6. 핫플 스크랩북 ----------
  api('/api/hotplaces', { params: { sort: 'popular', size: 4 } }).then((res) => {
    $('#scrap').innerHTML = res.items.length ? res.items.map((h) => `<a class="sc" href="/hotplaces/${h.hotplaceId}" data-pop>
        <img src="${esc(h.imagePath)}" alt="${esc(h.title)}" loading="lazy">
        <div class="cap"><div><b>${esc(h.title)}</b></div><span class="heart on">♥ ${h.likeCount}</span></div></a>`).join('')
      : emptyBox({ em: '📷', title: '아직 붙여 둔 사진이 없어요', desc: '첫 번째 핫플을 붙여 보세요.' });
    observePop($('#scrap'));
  }).catch((e) => { $('#scrap').innerHTML = emptyBox({ em: '😢', title: '핫플을 불러오지 못했어요', desc: e.message }); });

  // ---------- 7. 커뮤니티 메모 ----------
  const memo = (title, href, rows) => `<div class="memo" data-pop><h3>${title} <a href="${href}">더 보기</a></h3>
    <ul>${rows.length ? rows.join('') : '<li><span class="muted">아직 없어요</span></li>'}</ul></div>`;
  const row = (href, text, side, external) => `<li><a href="${esc(href)}"${external ? ' target="_blank" rel="noopener noreferrer"' : ''}><span>${esc(text)}</span><span class="muted">${esc(side)}</span></a></li>`;
  Promise.allSettled([api('/api/notices', { params: { size: 3 } }), api('/api/boards', { params: { size: 3 } }), api('/api/news', { params: { size: 3 } })]).then(([nt, bd, nw]) => {
    const ok = (r) => (r.status === 'fulfilled' ? r.value.items : []);
    $('#memos').innerHTML =
      memo('📢 공지사항', '/notices', ok(nt).map((n) => row('/notices/' + n.noticeId, n.title, fmtShort(n.createdAt)))) +
      memo('💬 자유게시판', '/boards', ok(bd).map((b) => row('/boards/' + b.boardId, b.title + (b.commentCount ? ` [${b.commentCount}]` : ''), String(b.hit)))) +
      memo('📰 여행 뉴스', '/news', ok(nw).map((n) => row(n.link, n.title, n.publishedAt ? fmtRelative(n.publishedAt) : '', true)));
    observePop($('#memos'));
  });
})();
