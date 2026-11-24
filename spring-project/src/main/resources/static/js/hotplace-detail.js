/* 핫플레이스 상세 (F105) : 폴라로이드 + 지도 + 설명 + 좋아요 + 근처 관광지 3곳 */
(async function () {
  const root = $('#hot-detail');
  const id = Number(root.dataset.id);

  function showError(e) {
    root.innerHTML = emptyBox({
      em: '🧭', title: e.status === 404 ? '핫플레이스를 찾을 수 없어요' : '불러오지 못했어요', desc: e.message,
      action: '<a class="btn btn-coral" href="/hotplaces">핫플레이스로</a>',
    });
  }

  let h;
  try { h = await api('/api/hotplaces/' + id); } catch (e) { showError(e); return; }

  document.title = `${h.title} · EnjoyTrip`;
  const img = $('#h-img');
  img.src = h.imagePath;
  img.alt = h.title;
  img.onerror = () => { img.style.minHeight = '240px'; };
  $('#h-cap').textContent = h.title;
  const tag = $('#h-type');
  tag.dataset.type = h.contentTypeId;
  tag.textContent = h.contentTypeName || typeName(h.contentTypeId);
  $('#h-title').textContent = h.title;
  $('#h-meta').textContent = [`✍ ${h.userName}`, `📅 ${fmtDate(h.visitDate)} 다녀옴`, h.sidoName ? `📍 ${h.sidoName}` : null].filter(Boolean).join(' · ');
  $('#h-desc').textContent = h.description || '';
  if (h.address) $('#h-meta').textContent += ' · ' + h.address;

  // 좋아요
  const like = $('#h-like');
  const paintLike = (liked, count) => { like.classList.toggle('on', liked); like.textContent = `♥ ${count}`; };
  paintLike(h.liked, h.likeCount);
  like.addEventListener('click', async () => {
    try {
      const res = await api(`/api/hotplaces/${id}/like`, { method: like.classList.contains('on') ? 'DELETE' : 'POST' });
      paintLike(res.liked, res.likeCount);
      like.classList.add('pop');
      setTimeout(() => like.classList.remove('pop'), 220);
    } catch (e) { handleApiError(e); }
  });

  // 작성자 : 수정, 작성자·관리자 : 삭제
  let owner = '';
  if (ME.loggedIn && ME.userId === h.userId) owner += `<a class="btn btn-sm" href="/hotplaces/${id}/edit">수정</a>`;
  if (ME.loggedIn && (ME.userId === h.userId || ME.isAdmin)) owner += '<button class="btn btn-sm btn-danger" type="button" id="h-del">삭제</button>';
  $('#h-owner').innerHTML = owner;
  const del = $('#h-del');
  if (del) del.addEventListener('click', async () => {
    const ok = await confirmModal({ title: '핫플을 삭제할까요?', message: '사진도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true });
    if (!ok) return;
    try {
      await api('/api/hotplaces/' + id, { method: 'DELETE' });
      toast('삭제했어요', 'ok');
      setTimeout(() => { location.href = '/hotplaces'; }, 500);
    } catch (e) { handleApiError(e); }
  });

  // 지도
  const map = createMap('h-map', { center: [h.latitude, h.longitude], zoom: 15 });
  L.marker([h.latitude, h.longitude], { icon: pinIcon(h.contentTypeId) }).addTo(map);
  setTimeout(() => map.invalidateSize(), 200);

  // 근처 관광지 3곳
  const near = $('#h-nearby');
  near.innerHTML = skeletonCards(3);
  try {
    const list = await api(`/api/hotplaces/${id}/nearby`, { params: { size: 3 } });
    near.innerHTML = list.length ? list.map((a) => pcCard(a, { addable: true })).join('')
      : emptyBox({ em: '🧭', title: '가까운 관광지가 없어요', desc: '반경 5km 안에 등록된 관광지가 없어요.' });
    observePop(near);
  } catch (e) {
    near.innerHTML = emptyBox({ em: '😢', title: '근처 관광지를 불러오지 못했어요', desc: e.message });
  }
})();
