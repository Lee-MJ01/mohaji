/* 관광지 상세 : 갤러리(F112), 날씨(F111), 일출·일몰(F113), 탭(소개·근처 핫플·근처 관광지) — 위젯은 각자 독립 로드 */
function hostOf(href) {
  try { return new URL(href).hostname; } catch (e) { return href; }
}

const SOURCE_LABEL = { TOUR_API: '관광공사 사진', HOTPLACE: '회원 핫플 사진' };

(async function () {
  const root = $('#detail');
  const no = root.dataset.no;

  let a;
  try {
    a = await api(`/api/attractions/${no}`);
  } catch (e) {
    root.innerHTML = emptyBox({
      em: '🧭', title: e.status === 404 ? '관광지를 찾을 수 없어요' : '정보를 불러오지 못했어요', desc: e.message,
      action: '<a class="btn btn-coral" href="/attractions">관광지 찾기로</a>',
    });
    return;
  }
  document.title = `${a.title} · EnjoyTrip`;

  // ---------- 기본 정보 ----------
  const tag = $('#d-type');
  tag.dataset.type = a.contentTypeId;
  tag.textContent = typeName(a.contentTypeId);
  $('#d-title').textContent = a.title;
  $('#d-area').textContent = areaText(a);
  const tmp = document.createElement('div');
  const homepage = (() => {
    if (!a.homepage) return '';
    tmp.innerHTML = a.homepage;
    const link = tmp.querySelector('a');
    const href = link ? link.getAttribute('href') : tmp.textContent.trim();
    if (!/^https?:\/\//.test(href || '')) return esc(tmp.textContent);
    return `<a class="link-arrow" href="${esc(href)}" target="_blank" rel="noopener">${esc(hostOf(href))} ↗</a>`;
  })();
  $('#d-info').innerHTML = [
    ['📍', esc([a.addr1, a.addr2].filter(Boolean).join(' '))], ['☎', esc(a.tel)], ['🔗', homepage],
  ].filter(([, v]) => v).map(([k, v]) => `<div><span>${k}</span><span>${v}</span></div>`).join('');
  $('#btn-add-plan').setAttribute('data-add-plan', a.no);
  if (ME.isAdmin) $('#d-actions').insertAdjacentHTML('beforeend', `<a class="btn btn-ghost" href="/admin/attractions/${a.no}/edit">✎ 관리자 수정</a>`);

  const hasPos = a.latitude && a.longitude;
  if (hasPos) {
    const map = createMap('detail-map', { center: [a.latitude, a.longitude], zoom: 15 });
    L.marker([a.latitude, a.longitude], { icon: pinIcon(a.contentTypeId) }).addTo(map);
  } else { $('#d-map-frame').remove(); }

  // ---------- 갤러리 (F112) ----------
  function showGallery(photos) {
    const main = $('#g-main');
    const thumbs = $('#g-thumbs');
    const src = $('#g-src');
    if (!photos.length) { main.innerHTML = imgOrBlank('', a.title); return; }
    const show = (i) => {
      const p = photos[i];
      main.innerHTML = imgOrBlank(p.url, a.title);
      src.textContent = (SOURCE_LABEL[p.source] || '사진') + (p.source === 'HOTPLACE' && p.title ? ` · ${p.title}` : '');
      src.classList.remove('hidden');
      thumbs.querySelectorAll('button').forEach((b) => b.classList.toggle('on', Number(b.dataset.i) === i));
      main.dataset.cur = i;
    };
    if (photos.length > 1) {
      thumbs.innerHTML = photos.map((p, i) => `<button type="button" data-i="${i}" aria-label="사진 ${i + 1}"><img src="${esc(p.url)}" alt="" loading="lazy" onerror="this.closest('button').hidden=true"></button>`).join('');
      thumbs.addEventListener('click', (e) => { const b = e.target.closest('button[data-i]'); if (b) show(Number(b.dataset.i)); });
    }
    main.addEventListener('click', (e) => {
      const img = e.target.closest('img');
      if (!img) return;
      const wrap = document.createElement('div');
      wrap.className = 'modal-backdrop';
      wrap.innerHTML = `<img src="${esc(photos[Number(main.dataset.cur || 0)].url)}" alt="${esc(a.title)}" style="max-width:min(92vw,1000px);max-height:88vh;border:var(--bd);border-radius:var(--r);box-shadow:var(--sh-lg)">`;
      wrap.addEventListener('click', () => wrap.remove());
      document.body.appendChild(wrap);
    });
    show(0);
  }

  // ---------- 날씨 (F111) ----------
  function showWeather(res) {
    const box = $('#w-weather');
    if (!res.available) {
      box.innerHTML = `<div class="empty" style="padding:22px 12px"><b style="font-size:20px">날씨 안내</b><p style="margin:4px 0 0">${esc(res.message || 'API 키 설정 후 볼 수 있어요')}</p></div>`;
      return;
    }
    const todayIso = new Date().toISOString().slice(0, 10);
    box.innerHTML = '<div class="weather-row">' + res.days.map((d) => {
      const dt = new Date(d.date + 'T00:00:00');
      return `<div>${d.date === todayIso ? '오늘' : WEEK_KR[dt.getDay()]}<b title="${esc(d.description)}">${WEATHER_EMOJI[String(d.icon).slice(0, 2)] || '🌡'}</b>
        <span class="t">${d.max}° / ${d.min}°</span><br><span class="pop">☔ ${d.pop}%</span></div>`;
    }).join('') + '</div>' + (res.message ? '<p class="muted" style="font-size:12px;margin-top:8px">※ 샘플 데이터예요 (API 키 없이 시연 모드)</p>' : '');
  }

  // ---------- 일출·일몰 (F113) ----------
  function showSun(s) {
    const toMin = (hhmm) => Number(hhmm.slice(0, 2)) * 60 + Number(hhmm.slice(3, 5));
    const now = new Date();
    const t = Math.min(1, Math.max(0, (now.getHours() * 60 + now.getMinutes() - toMin(s.sunrise)) / (toMin(s.sunset) - toMin(s.sunrise))));
    // 아크 : 2차 베지어 (15,80) → (150,-30) → (285,80) 위의 현재 해 위치
    const x = (1 - t) ** 2 * 15 + 2 * (1 - t) * t * 150 + t ** 2 * 285;
    const y = (1 - t) ** 2 * 80 + 2 * (1 - t) * t * -30 + t ** 2 * 80;
    const h = Math.floor(s.dayLengthMinutes / 60); const m = s.dayLengthMinutes % 60;
    $('#w-sun').innerHTML = `<svg viewBox="0 0 300 90" role="img" aria-label="오늘의 해 위치"><path d="M15 80 Q150 -30 285 80" fill="none" stroke="#2b2118" stroke-width="2" stroke-dasharray="5 6"/>
      <line x1="0" y1="80" x2="300" y2="80" stroke="#2b2118" stroke-width="2"/><circle cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="10" fill="#ffc93c" stroke="#2b2118" stroke-width="2"/></svg>
      <div class="times"><span>🌅 ${s.sunrise}</span><span class="muted" style="font-weight:600">낮 ${h}시간 ${m}분</span><span>🌇 ${s.sunset}</span></div>`;
  }

  // ---------- 탭 ----------
  const panel = $('#d-panel');
  const tabs = [
    { id: 'info', label: '소개', render: async () => {
      tmp.innerHTML = (a.overview || '').replace(/<br\s*\/?>/gi, '\n');
      panel.innerHTML = `<p class="overview">${esc(tmp.textContent.trim() || '등록된 소개가 없어요.')}</p>`;
    } },
    { id: 'ev', label: '주변 충전소 ⚡', render: async () => {
      if (!hasPos) { panel.innerHTML = emptyBox({ em: '⚡', title: '위치 정보가 없어요', desc: '좌표가 없는 관광지는 충전소를 찾을 수 없어요.' }); return; }
      const res = await api('/api/ev-chargers', { params: { lat: a.latitude, lng: a.longitude, radiusKm: 5 } });
      const label = (x) => (x.state === 'ok' ? `대기 ${x.available} / ${x.total}` : x.state === 'use' ? `충전중 ${x.charging} / ${x.total}` : '점검중');
      const cls = (x) => (x.state === 'ok' ? 'forest' : x.state === 'use' ? '' : 'plain');
      panel.innerHTML = (res.mock ? '<p><span class="tag plain">샘플 데이터</span></p>' : '') + (res.stations.length
        ? `<div style="display:grid;gap:10px;margin-top:8px">${res.stations.slice(0, 8).map((x) => `
          <div class="news-item"><div><b>${esc(x.statNm)}</b><br><small>${esc(x.addr)} · ${x.fast ? '급속' : '완속'} · ${x.distanceKm}km</small></div>
          <span class="tag ${cls(x)}">${label(x)}</span></div>`).join('')}</div>
          <p style="margin-top:12px"><a class="link-arrow" href="/chargers?sidoCode=${a.areaCode}">충전소 지도에서 더 보기 →</a></p>`
        : emptyBox({ em: '⚡', title: '5km 안에 충전소가 없어요', desc: '충전소 지도에서 다른 지역을 찾아보세요.', action: '<a class="btn btn-coral" href="/chargers">충전소 지도</a>' }));
    } },
    { id: 'hot', label: '근처 핫플', render: async () => {
      const list = await api(`/api/attractions/${no}/nearby`, { params: { type: 'hotplace', size: 6 } });
      panel.innerHTML = list.length ? `<div class="scrap" style="columns:3 200px">${list.map((h) => `<a class="sc" href="/hotplaces/${h.hotplaceId}">
          <img src="${esc(h.imagePath)}" alt="${esc(h.title)}" loading="lazy"><div class="cap"><div><b>${esc(h.title)}</b><br><small>📍 ${h.distanceKm}km · ♥ ${h.likeCount}</small></div></div></a>`).join('')}</div>`
        : emptyBox({ em: '📷', title: '근처에 올라온 핫플이 없어요', desc: '3km 안에 회원이 올린 사진이 아직 없어요.', action: '<a class="btn btn-coral" href="/hotplaces/new">📷 내 핫플 붙이기</a>' });
    } },
    { id: 'news', label: '관련 뉴스', render: async () => {
      let res = await api('/api/news', { params: { keyword: a.title, size: 5 } });
      let note = '';
      if (!res.items.length) { res = await api('/api/news', { params: { sidoCode: a.areaCode, size: 5 } }); note = `<p class="muted" style="font-size:13px">이 관광지 이름이 들어간 기사가 없어 ${esc(a.sidoName || '')} 지역 뉴스를 보여 드려요.</p>`; }
      panel.innerHTML = note + (res.items.length ? res.items.map((n) => `<div class="news-item"><div>
          <a href="${esc(n.link)}" target="_blank" rel="noopener noreferrer"><b>${esc(n.title)}</b></a><br>
          <small>${esc([n.source, n.publishedAt ? fmtRelative(n.publishedAt) : ''].filter(Boolean).join(' · '))}</small></div>
          <a class="link-arrow" href="${esc(n.link)}" target="_blank" rel="noopener noreferrer">원문 ↗</a></div>`).join('')
        : emptyBox({ em: '📰', title: '관련 기사가 아직 없어요', desc: '뉴스는 6시간마다 새로 모아요.', action: '<a class="btn btn-coral" href="/news">여행 뉴스 보기</a>' }));
    } },
    { id: 'near', label: '근처 관광지', render: async () => {
      const list = await api(`/api/attractions/${no}/nearby`, { params: { type: 'attraction', size: 6 } });
      panel.innerHTML = list.length ? `<div class="pc-grid">${list.map((x) => pcCard(x, { addable: true })).join('')}</div>`
        : emptyBox({ title: '가까운 관광지가 없어요', desc: '반경 5km 안에 등록된 관광지가 없어요.' });
      observePop(panel);
    } },
  ];
  async function openTab(id) {
    $('#d-tabs').querySelectorAll('button').forEach((b) => b.classList.toggle('on', b.dataset.tab === id));
    panel.innerHTML = '<div class="skeleton sk-line" style="height:80px"></div>';
    try { await tabs.find((t) => t.id === id).render(); } catch (e) { panel.innerHTML = emptyBox({ em: '😢', title: '불러오지 못했어요', desc: e.message }); }
  }
  $('#d-tabs').innerHTML = tabs.map((t) => `<button type="button" data-tab="${t.id}">${t.label}</button>`).join('');
  $('#d-tabs').addEventListener('click', (e) => { const b = e.target.closest('[data-tab]'); if (b) openTab(b.dataset.tab); });
  $('#btn-hot').addEventListener('click', () => { openTab('hot'); $('#d-tabs').scrollIntoView({ behavior: reduceMotion ? 'auto' : 'smooth' }); });
  openTab('info');

  // ---------- 위젯 독립 로딩 ----------
  const jobs = [api(`/api/attractions/${no}/photos`)];
  if (hasPos) jobs.push(api('/api/weather', { params: { lat: a.latitude, lng: a.longitude } }), api('/api/sun', { params: { lat: a.latitude, lng: a.longitude } }));
  const [photos, weather, sun] = await Promise.allSettled(jobs);
  if (photos.status === 'fulfilled') showGallery(photos.value);
  else { showGallery([a.firstImage1, a.firstImage2].filter(Boolean).map((url) => ({ url, source: 'TOUR_API', title: a.title }))); }
  if (!hasPos) {
    $('#w-weather').innerHTML = '<p class="muted">위치 정보가 없어 날씨를 볼 수 없어요.</p>';
    $('#w-sun').innerHTML = '<p class="muted">위치 정보가 없어 일출·일몰을 볼 수 없어요.</p>';
    return;
  }
  if (weather.status === 'fulfilled') showWeather(weather.value);
  else $('#w-weather').innerHTML = `<p class="muted">${esc(weather.reason.message || '날씨 정보를 잠시 불러올 수 없어요.')}</p>`;
  if (sun.status === 'fulfilled') showSun(sun.value);
  else $('#w-sun').innerHTML = '<p class="muted">일출·일몰을 불러오지 못했어요.</p>';
})();
