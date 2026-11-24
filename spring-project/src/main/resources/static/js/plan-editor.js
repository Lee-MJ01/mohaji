/* 여행 계획 에디터 (F104) : Day 별 장소 목록(드래그앤드롭), 번호 핀·폴리라인 지도, 검색 패널, 저장 */
(async function () {
  const root = $('#editor');
  const DAY_MS = 86400000;
  const MAX_DAYS = 30;
  const MAX_ITEMS = 100;
  const WEEK = ['일', '월', '화', '수', '목', '금', '토'];

  const state = {
    planId: Number(root.dataset.planId) || null,
    title: '', startDate: '', endDate: '', budget: 0, memo: '', isPublic: false,
    days: [],          // days[d] = [ { attractionNo, title, firstImage1, latitude, longitude, contentTypeId, visitTime, cost, memo } ]
    curDay: 0,         // 검색 결과 ＋ 가 들어갈 Day
    dirty: false,
    showRoute: true,
  };

  const els = {
    title: $('#p-title'), start: $('#p-start'), end: $('#p-end'), pub: $('#p-public'), budget: $('#p-budget'),
    spent: $('#e-spent'), bar: $('#e-bar'), tabs: $('#e-tabs'), days: $('#e-days'),
    km: $('#e-km'), cnt: $('#e-cnt'), results: $('#e-results'), sheet: $('#sheet'), search: $('#e-search'),
  };

  // ---------------- 날짜 계산 ----------------
  const toDate = (s) => new Date(s + 'T00:00:00');
  const iso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  const addDays = (s, n) => iso(new Date(toDate(s).getTime() + n * DAY_MS));
  const dayLabel = (d) => { const dt = toDate(addDays(state.startDate, d)); return `${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})`; };

  // ---------------- 지도 ----------------
  const map = createMap('editorMap');
  const routeLayer = L.layerGroup().addTo(map);
  const searchLayer = L.layerGroup().addTo(map);
  let sortables = [];
  let results = [];

  // ---------------- 렌더링 ----------------
  const sum = (arr) => arr.reduce((a, b) => a + b, 0);
  const allItems = () => state.days.flat();
  const spentTotal = () => sum(allItems().map((it) => Number(it.cost) || 0));

  function dayKm(items) {
    let km = 0;
    for (let i = 1; i < items.length; i++) {
      const a = items[i - 1]; const b = items[i];
      if (a.latitude && b.latitude) km += haversineKm([a.latitude, a.longitude], [b.latitude, b.longitude]);
    }
    return km;
  }

  function renderHead() {
    if (document.activeElement !== els.title) els.title.value = state.title;
    els.start.value = state.startDate;
    els.end.value = state.endDate;
    els.pub.checked = state.isPublic;
    if (document.activeElement !== els.budget) els.budget.value = state.budget || '';
    const spent = spentTotal();
    els.spent.textContent = won(spent);
    const ratio = state.budget > 0 ? Math.min(100, (spent / state.budget) * 100) : 0;
    els.bar.firstElementChild.style.width = ratio + '%';
    els.bar.classList.toggle('over', state.budget > 0 && spent > state.budget);
  }

  function stopHtml(it, d, i) {
    return `<div class="stop" data-d="${d}" data-i="${i}" style="--c:${dayColor(d)}">
      <span class="n">${i + 1}</span>
      <img src="${esc(it.firstImage1 || '')}" alt="" onerror="this.style.visibility='hidden'">
      <div><b data-toggle>${esc(it.title)}</b><small>${esc(it.visitTime || '시간 미정')}${it.cost ? ' · ' + won(it.cost) : ''}</small></div>
      <button class="x" type="button" title="빼기" aria-label="빼기">✕</button>
      <div class="stop-detail hidden">
        <input type="time" data-f="visitTime" value="${esc(it.visitTime || '')}" aria-label="방문 시각">
        <input type="number" min="0" step="1000" data-f="cost" value="${it.cost ?? ''}" placeholder="비용" aria-label="비용">
        <input class="memo" maxlength="300" data-f="memo" value="${esc(it.memo || '')}" placeholder="메모" aria-label="메모">
      </div>
    </div>`;
  }

  function renderDays() {
    sortables.forEach((s) => s.destroy());
    sortables = [];
    els.tabs.innerHTML = state.days.map((_, d) =>
      `<button type="button" data-day="${d}" class="${d === state.curDay ? 'on' : ''}" style="--c:${dayColor(d)}">Day ${d + 1}</button>`).join('');
    els.days.innerHTML = state.days.map((items, d) => `
      <div class="day-block" data-day-block="${d}" style="--c:${dayColor(d)}">
        <h4><i></i>Day ${d + 1} · ${dayLabel(d)}<small>${items.length}곳${items.length > 1 ? ' · ' + dayKm(items).toFixed(1) + 'km' : ''}</small></h4>
        <div class="stops" data-d="${d}">${items.map((it, i) => stopHtml(it, d, i)).join('')}</div>
      </div>`).join('');
    $$('.stops', els.days).forEach((el) => sortables.push(Sortable.create(el, {
      group: 'plan', animation: 180,
      filter: 'input,button', preventOnFilter: false,   // 입력칸·버튼에서는 드래그 시작 안 함
      delay: 150, delayOnTouchOnly: true,               // 모바일은 길게 눌러 시작
      ghostClass: 'sortable-ghost', chosenClass: 'sortable-chosen',
      onEnd: syncFromDom,
    })));
  }

  function syncFromDom() {
    const old = state.days.map((d) => d.slice());
    state.days = $$('.stops', els.days).map((list) => $$('.stop', list).map((s) => old[+s.dataset.d][+s.dataset.i]));
    state.dirty = true;
    renderAll(false);
  }

  function renderMap(fit) {
    routeLayer.clearLayers();
    const bounds = [];
    state.days.forEach((items, d) => {
      const pts = [];
      items.forEach((it, i) => {
        if (!it.latitude || !it.longitude) return;
        const p = [it.latitude, it.longitude];
        pts.push(p); bounds.push(p);
        L.marker(p, { icon: numIcon(i + 1, dayColor(d)), zIndexOffset: 500 }).bindTooltip(esc(it.title)).addTo(routeLayer);
      });
      if (state.showRoute && pts.length > 1) {
        L.polyline(pts, { color: dayColor(d), weight: 4, dashArray: '2 8', opacity: 0.95 }).addTo(routeLayer);
      }
    });
    if (fit && bounds.length) map.fitBounds(bounds, { padding: [60, 60], maxZoom: 14 });
  }

  function renderFoot() {
    els.km.textContent = sum(state.days.map(dayKm)).toFixed(1) + 'km';
    els.cnt.textContent = allItems().length;
  }

  function renderAll(fit) {
    renderHead();
    renderDays();
    renderMap(fit);
    renderFoot();
  }

  // ---------------- 기간 변경 ----------------
  function resizeDays(n) {
    if (n > state.days.length) {
      while (state.days.length < n) state.days.push([]);
    } else if (n < state.days.length) {
      const cut = state.days.splice(n);
      const moved = cut.flat();
      if (moved.length) {
        state.days[n - 1].push(...moved);
        toast(`${n + 1}일차 이후 장소를 마지막 날로 옮겼어요`, '');
      }
    }
    if (state.curDay >= n) state.curDay = n - 1;
  }

  function onDateChange() {
    let s = els.start.value || state.startDate;
    let e = els.end.value || state.endDate;
    if (toDate(e) < toDate(s)) e = s;
    if (Math.round((toDate(e) - toDate(s)) / DAY_MS) + 1 > MAX_DAYS) { e = addDays(s, MAX_DAYS - 1); toast('여행 기간은 30일까지예요', 'err'); }
    state.startDate = s; state.endDate = e; state.dirty = true;
    resizeDays(Math.round((toDate(e) - toDate(s)) / DAY_MS) + 1);
    renderAll(false);
  }
  els.start.addEventListener('change', onDateChange);
  els.end.addEventListener('change', onDateChange);
  els.title.addEventListener('input', () => { state.title = els.title.value; state.dirty = true; els.title.classList.remove('invalid'); });
  els.pub.addEventListener('change', () => { state.isPublic = els.pub.checked; state.dirty = true; });
  els.budget.addEventListener('input', () => { state.budget = Number(els.budget.value) || 0; state.dirty = true; renderHead(); });

  // ---------------- 목록 조작 : 탭, 펼침 상세, 빼기, 입력 ----------------
  els.tabs.addEventListener('click', (e) => {
    const b = e.target.closest('[data-day]');
    if (!b) return;
    state.curDay = Number(b.dataset.day);
    $$('button', els.tabs).forEach((x) => x.classList.toggle('on', x === b));
    const block = $(`[data-day-block="${state.curDay}"]`, els.days);
    if (block) block.scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth', block: 'start' });
  });

  els.days.addEventListener('click', (e) => {
    const stop = e.target.closest('.stop');
    if (!stop) return;
    const d = Number(stop.dataset.d); const i = Number(stop.dataset.i);
    if (e.target.closest('.x')) {
      state.days[d].splice(i, 1);
      state.dirty = true;
      renderAll(false);
      return;
    }
    if (e.target.closest('b,img')) $('.stop-detail', stop).classList.toggle('hidden');
  });
  // 입력값은 상태에만 반영 (포커스 유지를 위해 renderDays 는 호출하지 않는다)
  els.days.addEventListener('input', (e) => {
    const f = e.target.dataset.f;
    const stop = e.target.closest('.stop');
    if (!f || !stop) return;
    const it = state.days[+stop.dataset.d][+stop.dataset.i];
    if (f === 'cost') it.cost = e.target.value === '' ? null : Math.max(0, Number(e.target.value));
    else it[f] = e.target.value || null;
    state.dirty = true;
    renderHead();
    const small = $('small', stop);
    small.textContent = `${it.visitTime || '시간 미정'}${it.cost ? ' · ' + won(it.cost) : ''}`;
  });

  // ---------------- 장소 추가 (검색 결과 ＋, 상세에서 넘어온 ?add=) ----------------
  function addPlace(a) {
    if (allItems().length >= MAX_ITEMS) { toast('장소는 100개까지 담을 수 있어요', 'err'); return; }
    const day = state.days[state.curDay];
    if (day.some((it) => it.attractionNo === a.no)) { toast('이미 담긴 장소예요', 'err'); return; }
    day.push({
      attractionNo: a.no, title: a.title, firstImage1: a.firstImage1, latitude: a.latitude, longitude: a.longitude,
      contentTypeId: a.contentTypeId, visitTime: null, cost: null, memo: null,
    });
    state.dirty = true;
    renderAll(false);
    toast(`Day ${state.curDay + 1} 에 담았어요`, 'ok');
    const stops = $$('.stops', els.days)[state.curDay];
    if (stops && stops.lastElementChild) stops.lastElementChild.scrollIntoView({ block: 'nearest' });
  }

  function renderResults() {
    searchLayer.clearLayers();
    if (!results.length) { els.results.innerHTML = '<p class="muted" style="padding:10px;font-size:13px">검색 결과가 없어요.</p>'; return; }
    els.results.innerHTML = results.map((a) => `
      <div class="result-item" data-no="${a.no}">
        ${a.firstImage1 ? `<img src="${esc(a.firstImage1)}" alt="" loading="lazy" onerror="this.style.visibility='hidden'">` : '<div class="noimg">·</div>'}
        <div><b>${esc(a.title)}</b><small>${esc(typeName(a.contentTypeId))} · ${esc(areaText(a))}</small></div>
        <button class="btn btn-sm btn-yellow" type="button" data-add="${a.no}" aria-label="담기">＋</button>
      </div>`).join('');
    results.forEach((a) => {
      if (!a.latitude || !a.longitude) return;
      const icon = L.divIcon({ className: '', iconSize: [22, 22], iconAnchor: [11, 11], html: '<div class="pin-search"></div>' });
      L.marker([a.latitude, a.longitude], { icon })
        .bindPopup(`<b>${esc(a.title)}</b><br><button class="btn btn-sm btn-yellow" type="button" data-pop-add="${a.no}">일정에 추가</button>`)
        .addTo(searchLayer);
    });
  }

  els.results.addEventListener('click', (e) => {
    const b = e.target.closest('[data-add]');
    if (b) { const a = results.find((x) => x.no === Number(b.dataset.add)); if (a) addPlace(a); return; }
    const row = e.target.closest('.result-item');
    if (row) {
      const a = results.find((x) => x.no === Number(row.dataset.no));
      if (a && a.latitude) map.flyTo([a.latitude, a.longitude], 15, { duration: reduceMotion ? 0 : 0.6 });
    }
  });
  $('#editorMap').addEventListener('click', (e) => {
    const b = e.target.closest('[data-pop-add]');
    if (!b) return;
    const a = results.find((x) => x.no === Number(b.dataset.popAdd));
    if (a) { addPlace(a); map.closePopup(); }
  });

  $('#s-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    els.results.innerHTML = '<p class="muted" style="padding:10px;font-size:13px">찾는 중…</p>';
    try {
      const res = await api('/api/attractions', { params: {
        sidoCode: $('#s-sido').value, contentTypeId: $('#s-type').value, keyword: $('#s-keyword').value.trim(), size: 20 } });
      results = res.items;
      renderResults();
      const pts = results.filter((a) => a.latitude && a.longitude).map((a) => [a.latitude, a.longitude]);
      if (pts.length) map.fitBounds(pts, { padding: [60, 60], maxZoom: 14 });
    } catch (err) {
      els.results.innerHTML = `<p class="muted" style="padding:10px;font-size:13px">${esc(err.message)}</p>`;
    }
  });

  // ---------------- 지도 도구 / 모바일 시트 ----------------
  $('#t-route').addEventListener('click', (e) => {
    state.showRoute = !state.showRoute;
    e.currentTarget.classList.toggle('on', state.showRoute);
    renderMap(false);
  });
  // ⚡ 충전소 레이어 : 켜면 지도 중심 5km 안의 충전소를 보여 주고, 지도를 움직이면(300ms 디바운스) 다시 조회
  const evLayer = L.layerGroup();
  let evOn = false;
  let evTimer = null;
  async function loadEv() {
    if (!evOn) return;
    const c = map.getCenter();
    try {
      const res = await api('/api/ev-chargers', { params: { lat: c.lat, lng: c.lng, radiusKm: 5 } });
      evLayer.clearLayers();
      res.stations.forEach((s) => L.marker([s.lat, s.lng], { icon: evIcon(s.state), zIndexOffset: 300 })
        .bindPopup(`<b>${esc(s.statNm)}</b><br>${s.state === 'ok' ? '대기 ' + s.available : s.state === 'use' ? '충전중 ' + s.charging : '점검중'} / ${s.total}대${res.mock ? ' · 샘플' : ''}`).addTo(evLayer));
    } catch (err) { toast(err.message, 'err'); }
  }
  $('#t-ev').addEventListener('click', (e) => {
    evOn = !evOn;
    e.currentTarget.classList.toggle('on', evOn);
    if (evOn) { evLayer.addTo(map); loadEv(); } else { map.removeLayer(evLayer); evLayer.clearLayers(); }
  });
  map.on('moveend', () => { clearTimeout(evTimer); evTimer = setTimeout(loadEv, 300); });

  $('#e-handle').addEventListener('click', () => {
    const open = els.sheet.classList.toggle('expanded');
    els.search.classList.toggle('hidden', open);   // 시트가 펼쳐지면 검색 패널을 숨긴다
    setTimeout(() => map.invalidateSize(), 350);
  });

  // ---------------- 저장 ----------------
  function buildBody() {
    return {
      title: state.title.trim(), startDate: state.startDate, endDate: state.endDate,
      budget: state.budget || null, memo: state.memo || null, isPublic: state.isPublic,
      items: state.days.flatMap((d, di) => d.map((it, i) => ({
        dayNo: di + 1, seq: i + 1, attractionNo: it.attractionNo,
        visitTime: it.visitTime || null, cost: it.cost ?? null, memo: it.memo || null,
      }))),
    };
  }
  $('#e-save').addEventListener('click', async () => {
    if (!state.title.trim()) { els.title.classList.add('invalid'); els.title.focus(); toast('제목을 입력해 주세요', 'err'); return; }
    if (!state.startDate || !state.endDate || toDate(state.endDate) < toDate(state.startDate)) { els.end.classList.add('invalid'); toast('날짜를 확인해 주세요', 'err'); return; }
    const btn = $('#e-save');
    btn.disabled = true;
    try {
      const body = buildBody();
      const res = state.planId
        ? await api(`/api/plans/${state.planId}`, { method: 'PUT', body })
        : await api('/api/plans', { method: 'POST', body });
      if (!state.planId) { state.planId = res.planId; history.replaceState(null, '', `/plans/${res.planId}/edit`); }
      state.dirty = false;
      toast('저장했어요', 'ok');
    } catch (err) { handleApiError(err); } finally { btn.disabled = false; }
  });
  window.addEventListener('beforeunload', (e) => { if (state.dirty) { e.preventDefault(); e.returnValue = ''; } });

  // ---------------- 초기화 ----------------
  try {
    await fillSidoSelect($('#s-sido'), { placeholder: '전체 지역' });
    $('#s-type').innerHTML = '<option value="">전체 유형</option>' + CONTENT_TYPES.map((t) => `<option value="${t.id}">${t.name}</option>`).join('');
  } catch (err) { toast(err.message, 'err'); }

  if (state.planId) {
    try {
      const res = await api(`/api/plans/${state.planId}`);
      if (!res.mine) { toast('내 계획만 고칠 수 있어요', 'err'); setTimeout(() => { location.href = `/plans/${state.planId}`; }, 800); return; }
      const p = res.plan;
      Object.assign(state, { title: p.title, startDate: p.startDate, endDate: p.endDate, budget: p.budget || 0, memo: p.memo || '', isPublic: !!p.isPublic });
      const n = Math.round((toDate(p.endDate) - toDate(p.startDate)) / DAY_MS) + 1;
      state.days = Array.from({ length: n }, () => []);
      res.items.forEach((it) => {
        state.days[it.dayNo - 1].push({ ...it, visitTime: it.visitTime ? String(it.visitTime).slice(0, 5) : null });
      });
    } catch (err) {
      els.days.innerHTML = emptyBox({ em: '🧭', title: '계획을 불러오지 못했어요', desc: err.message, action: '<a class="btn btn-coral" href="/plans">목록으로</a>' });
      return;
    }
  } else {
    const start = iso(new Date(Date.now() + 7 * DAY_MS));
    Object.assign(state, { title: '새 여행', startDate: start, endDate: addDays(start, 1) });
    state.days = [[], []];
    const addNo = Number(new URLSearchParams(location.search).get('add'));
    if (addNo) {
      try {
        const a = await api(`/api/attractions/${addNo}`);
        state.days[0].push({ attractionNo: a.no, title: a.title, firstImage1: a.firstImage1, latitude: a.latitude, longitude: a.longitude,
          contentTypeId: a.contentTypeId, visitTime: null, cost: null, memo: null });
        state.dirty = true;
      } catch (err) { toast(err.message, 'err'); }
    }
  }
  renderAll(true);
  setTimeout(() => map.invalidateSize(), 200);
})();
