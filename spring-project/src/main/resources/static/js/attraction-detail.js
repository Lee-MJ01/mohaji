/* 관광지 상세 */
function hostOf(href) {
  try { return new URL(href).hostname; } catch (e) { return href; }
}
(async function () {
  const root = $('#detail');
  const no = root.dataset.no;

  try {
    const a = await api(`/api/attractions/${no}`);
    document.title = `${a.title} · EnjoyTrip`;

    const area = areaText(a);
    $('#crumb').innerHTML = `<a href="/">홈</a><span>›</span><a href="/attractions">관광지 찾기</a><span>›</span>
      <a href="/attractions?sidoCode=${a.areaCode}">${esc(a.sidoName || '')}</a><span>›</span><span>${esc(a.title)}</span>`;
    const tag = $('#d-type');
    tag.dataset.type = a.contentTypeId;
    tag.textContent = typeName(a.contentTypeId);
    $('#d-title').textContent = a.title;
    $('#d-area').textContent = area;

    // 사진
    const imgs = [a.firstImage1, a.firstImage2].filter(Boolean).filter((v, i, arr) => arr.indexOf(v) === i);
    const gallery = $('#gallery');
    gallery.dataset.type = a.contentTypeId;
    if (imgs.length === 0) {
      gallery.classList.add('single');
      gallery.style.height = '260px';
      gallery.innerHTML = `<div>${thumbHtml(a)}</div>`;
    } else if (imgs.length === 1) {
      gallery.classList.add('single');
      gallery.innerHTML = `<div>${thumbHtml(a)}</div>`;
    } else {
      gallery.innerHTML = imgs.map((src) => `<div>${thumbHtml({ ...a, firstImage1: src })}</div>`).join('');
    }

    // 소개 (원본 데이터에 <br> 등이 섞여 있어 텍스트로 정리)
    const tmp = document.createElement('div');
    tmp.innerHTML = (a.overview || '').replace(/<br\s*\/?>/gi, '\n');
    $('#d-overview').textContent = tmp.textContent.trim() || '등록된 소개가 없어요.';

    // 이용 정보
    const homepage = (() => {
      if (!a.homepage) return '';
      tmp.innerHTML = a.homepage;
      const link = tmp.querySelector('a');
      const href = link ? link.getAttribute('href') : tmp.textContent.trim();
      if (!/^https?:\/\//.test(href || '')) return esc(tmp.textContent);
      return `<a href="${esc(href)}" target="_blank" rel="noopener">${esc(hostOf(href))} ↗</a>`;
    })();
    const rows = [
      ['테마', esc(typeName(a.contentTypeId))],
      ['지역', esc(area)],
      ['주소', esc([a.addr1, a.addr2].filter(Boolean).join(' '))],
      ['전화', esc(a.tel)],
      ['홈페이지', homepage],
    ].filter(([, v]) => v);
    $('#d-info').innerHTML = rows.map(([k, v]) => `<dt>${k}</dt><dd>${v}</dd>`).join('');

    // 위치
    if (a.latitude && a.longitude) {
      const map = createMap('detail-map', { center: [a.latitude, a.longitude], zoom: 15 });
      L.marker([a.latitude, a.longitude], { icon: pinIcon(a.contentTypeId) }).addTo(map);
    } else {
      $('#detail-map').remove();
    }
  } catch (e) {
    root.innerHTML = `<div class="empty" style="margin:40px 0">
      <b>${e.status === 404 ? '관광지를 찾을 수 없어요' : '정보를 불러오지 못했어요'}</b>${esc(e.message)}
      <div style="margin-top:16px"><a class="btn" href="/attractions">관광지 찾기로</a></div></div>`;
  }
})();
