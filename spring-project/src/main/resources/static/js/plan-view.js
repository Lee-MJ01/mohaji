/* 여행 계획 보기 (F104) : 읽기 전용 Day 목록 + 지도, 소유자에게만 수정·삭제, 공유 링크 복사 */
(async function () {
  const root = $('#plan-view');
  const planId = Number(root.dataset.planId);
  const DAY_MS = 86400000;
  const WEEK = ['일', '월', '화', '수', '목', '금', '토'];
  const toDate = (s) => new Date(String(s).slice(0, 10) + 'T00:00:00');
  const iso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

  function showError(e) {
    root.innerHTML = emptyBox({
      em: e.status === 403 ? '🔒' : '🧭',
      title: e.status === 403 ? '비공개 계획이에요' : e.status === 404 ? '계획을 찾을 수 없어요' : '계획을 불러오지 못했어요',
      desc: e.status === 403 ? '글쓴이가 공개로 바꾸면 볼 수 있어요.' : e.message,
      action: '<a class="btn btn-coral" href="/plans">계획 목록으로</a>',
    });
  }

  let res;
  try {
    res = await api(`/api/plans/${planId}`);
  } catch (e) { showError(e); return; }

  const p = res.plan;
  const n = Math.round((toDate(p.endDate) - toDate(p.startDate)) / DAY_MS) + 1;
  const days = Array.from({ length: n }, () => []);
  res.items.forEach((it) => days[it.dayNo - 1].push(it));

  document.title = `${p.title} · EnjoyTrip`;
  $('#v-title').textContent = p.title;
  $('#v-hand').textContent = res.mine ? '내 여행 계획' : `${p.userName} 님의 여행`;
  $('#v-sub').textContent = `${fmtDate(p.startDate)} ~ ${fmtDate(p.endDate)} · ${n}일`;
  $('#v-tags').innerHTML = (p.isPublic ? '<span class="tag forest">공개</span>' : '<span class="tag plain">비공개</span>')
    + `<span class="tag sky">${n}일</span>`;
  $('#v-memo').textContent = p.memo || '';

  const spent = res.items.reduce((a, it) => a + (Number(it.cost) || 0), 0);
  $('#v-spent').textContent = won(spent);
  $('#v-budget').textContent = p.budget ? won(p.budget) : '미정';
  const bar = $('#v-bar');
  bar.firstElementChild.style.width = (p.budget > 0 ? Math.min(100, (spent / p.budget) * 100) : 0) + '%';
  bar.classList.toggle('over', p.budget > 0 && spent > p.budget);

  // 지도
  const map = createMap('viewMap');
  const layer = L.layerGroup().addTo(map);
  const bounds = [];
  let totalKm = 0;
  function dayKm(items) {
    let km = 0;
    for (let i = 1; i < items.length; i++) {
      const a = items[i - 1]; const b = items[i];
      if (a.latitude && b.latitude) km += haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]);
    }
    return km;
  }
  days.forEach((items, d) => {
    const pts = [];
    items.forEach((it, i) => {
      if (!it.latitude || !it.longitude) return;
      const pt = [it.latitude, it.longitude];
      pts.push(pt); bounds.push(pt);
      L.marker(pt, { icon: numIcon(i + 1, dayColor(d)) }).bindTooltip(esc(it.title)).addTo(layer);
    });
    if (pts.length > 1) L.polyline(pts, { color: dayColor(d), weight: 4, dashArray: '2 8' }).addTo(layer);
    totalKm += dayKm(items);
  });
  if (bounds.length) map.fitBounds(bounds, { padding: [60, 60], maxZoom: 14 });
  setTimeout(() => map.invalidateSize(), 200);

  // Day 탭 + 목록
  $('#v-tabs').innerHTML = days.map((_, d) => `<button type="button" data-day="${d}" class="${d === 0 ? 'on' : ''}" style="--c:${dayColor(d)}">Day ${d + 1}</button>`).join('');
  $('#v-days').innerHTML = days.map((items, d) => {
    const dt = new Date(toDate(p.startDate).getTime() + d * DAY_MS);
    return `<div class="day-block" data-day-block="${d}" style="--c:${dayColor(d)}">
      <h4><i></i>Day ${d + 1} · ${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})<small>${items.length}곳</small></h4>
      ${items.length ? items.map((it, i) => `
        <div class="stop" style="--c:${dayColor(d)};cursor:default">
          <span class="n">${i + 1}</span>
          <img src="${esc(it.firstImage1 || '')}" alt="" onerror="this.style.visibility='hidden'">
          <div><b><a href="/attractions/${it.attractionNo}">${esc(it.title)}</a></b>
            <small>${esc(it.visitTime ? String(it.visitTime).slice(0, 5) : '시간 미정')}${it.cost ? ' · ' + won(it.cost) : ''}</small></div>
          <span></span>
          ${it.memo ? `<div class="stop-detail" style="grid-template-columns:1fr"><span class="muted" style="font-size:13px">📝 ${esc(it.memo)}</span></div>` : ''}
        </div>`).join('') : '<p class="muted" style="font-size:13px;padding:6px">담긴 장소가 없어요.</p>'}
    </div>`;
  }).join('');
  $('#v-km').textContent = totalKm.toFixed(1) + 'km';
  $('#v-cnt').textContent = res.items.length;

  $('#v-tabs').addEventListener('click', (e) => {
    const b = e.target.closest('[data-day]');
    if (!b) return;
    $('#v-tabs').querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b));
    const block = $(`[data-day-block="${b.dataset.day}"]`, $('#v-days'));
    if (block) block.scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'start' });
  });
  // 여행 기간과 겹치는 날의 날씨 (첫 장소 좌표 기준, 키가 없거나 실패하면 조용히 생략)
  const first = res.items.find((it) => it.latitude && it.longitude);
  if (first) {
    api('/api/weather', { params: { lat: first.latitude, lng: first.longitude } }).then((w) => {
      if (!w.available) return;
      w.days.forEach((wd) => {
        const d = Math.round((toDate(wd.date) - toDate(p.startDate)) / DAY_MS);
        const head = d >= 0 && d < n ? $(`[data-day-block="${d}"] h4`, $('#v-days')) : null;
        if (head) head.insertAdjacentHTML('beforeend', `<span title="${esc(wd.description)}" style="font-size:13px;font-weight:600">${WEATHER_EMOJI[String(wd.icon).slice(0, 2)] || ''} ${wd.max}°/${wd.min}°</span>`);
      });
    }).catch(() => {});
  }

  $('#v-handle').addEventListener('click', () => {
    $('#sheet').classList.toggle('expanded');
    setTimeout(() => map.invalidateSize(), 350);
  });

  // 버튼 : 공유 링크 복사, (소유자) 수정·삭제
  let actions = '<button class="btn" type="button" id="btn-share">🔗 공유 링크 복사</button>';
  if (res.mine) {
    actions += `<a class="btn btn-coral" href="/plans/${planId}/edit">✎ 수정</a>`
      + '<button class="btn btn-danger" type="button" id="btn-del">삭제</button>';
  }
  $('#v-actions').innerHTML = actions;
  $('#btn-share').addEventListener('click', async () => {
    try {
      await navigator.clipboard.writeText(location.href);
      toast('링크를 복사했어요', 'ok');
    } catch (e) { toast('링크를 복사하지 못했어요. 주소창의 주소를 직접 복사해 주세요.', 'err'); }
  });
  const del = $('#btn-del');
  if (del) del.addEventListener('click', async () => {
    const ok = await confirmModal({ title: '계획을 삭제할까요?', message: '담아 둔 장소도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true });
    if (!ok) return;
    try {
      await api(`/api/plans/${planId}`, { method: 'DELETE' });
      toast('삭제했어요', 'ok');
      setTimeout(() => { location.href = '/plans'; }, 500);
    } catch (e) { handleApiError(e); }
  });
})();
