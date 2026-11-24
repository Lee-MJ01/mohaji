/* 관광지 상세 : 갤러리, 이용 정보, 지도 (위젯은 Step 6 에서 추가) */
function hostOf(href) {
  try { return new URL(href).hostname; } catch (e) { return href; }
}
(async function () {
  const root = $('#detail');
  const no = root.dataset.no;

  try {
    const a = await api(`/api/attractions/${no}`);
    document.title = `${a.title} · EnjoyTrip`;

    const tag = $('#d-type');
    tag.dataset.type = a.contentTypeId;
    tag.textContent = typeName(a.contentTypeId);
    $('#d-title').textContent = a.title;
    const area = areaText(a);
    $('#d-area').textContent = area;

    // 갤러리 : 대표 사진 + 썸네일 (사진 소스 확장은 Step 6)
    const imgs = [a.firstImage1, a.firstImage2].filter(Boolean).filter((v, i, arr) => arr.indexOf(v) === i);
    const main = $('#g-main');
    const thumbs = $('#g-thumbs');
    const show = (src) => { main.innerHTML = imgOrBlank(src, a.title); };
    show(imgs[0]);
    if (imgs.length > 1) {
      thumbs.innerHTML = imgs.map((src, i) => `<button type="button" data-i="${i}" class="${i === 0 ? 'on' : ''}"><img src="${esc(src)}" alt=""></button>`).join('');
      thumbs.addEventListener('click', (e) => {
        const b = e.target.closest('button[data-i]');
        if (!b) return;
        $$('button', thumbs).forEach((x) => x.classList.toggle('on', x === b));
        show(imgs[Number(b.dataset.i)]);
      });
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
      return `<a class="link-arrow" href="${esc(href)}" target="_blank" rel="noopener">${esc(hostOf(href))} ↗</a>`;
    })();
    const rows = [
      ['📍', esc([a.addr1, a.addr2].filter(Boolean).join(' '))],
      ['☎', esc(a.tel)],
      ['🔗', homepage],
    ].filter(([, v]) => v);
    $('#d-info').innerHTML = rows.map(([k, v]) => `<div><span>${k}</span><span>${v}</span></div>`).join('');

    // 여행 계획에 담기 (common.js 의 [data-add-plan] 클릭 처리 사용)
    $('#btn-add-plan').setAttribute('data-add-plan', a.no);

    // 관리자 수정 버튼
    if (ME.isAdmin) {
      $('#d-actions').insertAdjacentHTML('beforeend', `<a class="btn btn-ghost" href="/admin/attractions/${a.no}/edit">✎ 관리자 수정</a>`);
    }

    // 위치
    if (a.latitude && a.longitude) {
      const map = createMap('detail-map', { center: [a.latitude, a.longitude], zoom: 15 });
      L.marker([a.latitude, a.longitude], { icon: pinIcon(a.contentTypeId) }).addTo(map);
    } else {
      $('#d-map-frame').remove();
    }
  } catch (e) {
    root.innerHTML = emptyBox({
      em: '🧭', title: e.status === 404 ? '관광지를 찾을 수 없어요' : '정보를 불러오지 못했어요', desc: e.message,
      action: '<a class="btn btn-coral" href="/attractions">관광지 찾기로</a>',
    });
  }
})();
