/* 관리자 관광지 등록·수정 : 유형 스티커, 시도·구군 선택, 지도 클릭 좌표, 사진 주소 또는 업로드, 삭제(계획에 담겼으면 409) */
(async function () {
  const root = $('#hotnew');
  const no = Number(root.dataset.no) || null;
  const values = { contentTypeId: 12, latitude: null, longitude: null };
  let marker = null;

  // ---------- 유형 스티커 (단일 선택) ----------
  const types = $('#f-types');
  types.innerHTML = CONTENT_TYPES.map((t) => `<button type="button" class="sticker" data-type="${t.id}" data-id="${t.id}"><span class="dot"></span>${t.name}</button>`).join('');
  const paintTypes = () => types.querySelectorAll('.sticker').forEach((b) => b.classList.toggle('on', Number(b.dataset.id) === values.contentTypeId));
  types.addEventListener('click', (e) => {
    const b = e.target.closest('.sticker');
    if (!b) return;
    values.contentTypeId = Number(b.dataset.id);
    paintTypes();
    if (marker) marker.setIcon(pinIcon(values.contentTypeId));
  });
  paintTypes();

  // ---------- 지역 ----------
  const sido = $('#f-sido');
  const gugun = $('#f-gugun');
  sido.addEventListener('change', () => fillGugunSelect(gugun, sido.value, { placeholder: '구·군 선택' }).catch((e) => toast(e.message, 'err')));
  try { await fillSidoSelect(sido, { placeholder: '시·도 선택' }); } catch (e) { toast(e.message, 'err'); }

  const overview = $('#f-overview');
  overview.addEventListener('input', () => { $('#f-counter').textContent = `${overview.value.length} / 10000`; });

  // ---------- 지도 : 클릭하면 마커, 마커는 끌어서 옮길 수 있다 ----------
  const map = createMap('pickMap');
  function setPoint(lat, lng) {
    values.latitude = Number(lat.toFixed(6));
    values.longitude = Number(lng.toFixed(6));
    if (!marker) {
      marker = L.marker([lat, lng], { draggable: true, icon: pinIcon(values.contentTypeId) }).addTo(map);
      marker.on('dragend', () => { const p = marker.getLatLng(); setPoint(p.lat, p.lng); });
    } else { marker.setLatLng([lat, lng]); }
    $('#pick-hint').className = 'hint ok';
    $('#pick-hint').textContent = `위도 ${values.latitude}, 경도 ${values.longitude}`;
  }
  map.on('click', (e) => setPoint(e.latlng.lat, e.latlng.lng));
  setTimeout(() => map.invalidateSize(), 200);

  // ---------- 사진 업로드 : 올리고 나면 주소 칸에 웹 경로를 채운다 ----------
  $('#f-file').addEventListener('change', async (e) => {
    const f = e.target.files[0];
    const msg = $('#f-img-msg');
    if (!f) return;
    msg.className = 'hint';
    if (f.size > 5 * 1024 * 1024) { msg.className = 'hint err'; msg.textContent = '사진은 5MB 이하만 올릴 수 있어요.'; return; }
    msg.textContent = '올리는 중…';
    try {
      const fd = new FormData();
      fd.append('image', f);
      const res = await apiForm('/api/admin/attractions/image', fd);
      $('#f-img').value = res.url;
      msg.className = 'hint ok';
      msg.textContent = '올렸어요. 저장하면 반영돼요.';
    } catch (err) { msg.className = 'hint err'; msg.textContent = err.message; }
  });

  // ---------- 수정 모드 : 기존 값 채우기 ----------
  if (no) {
    $('#f-heading').textContent = '관광지 수정';
    $('#f-submit').textContent = '저장하기';
    $('#f-cancel').href = '/attractions/' + no;
    $('#f-delete').classList.remove('hidden');
    try {
      const a = await api('/api/attractions/' + no);
      $('#f-title').value = a.title || '';
      values.contentTypeId = a.contentTypeId || 12;
      paintTypes();
      sido.value = a.areaCode || '';
      await fillGugunSelect(gugun, sido.value, { placeholder: '구·군 선택', selected: a.siGunGuCode });
      $('#f-addr1').value = a.addr1 || '';
      $('#f-addr2').value = a.addr2 || '';
      $('#f-tel').value = a.tel || '';
      $('#f-home').value = a.homepage || '';
      $('#f-img').value = a.firstImage1 || '';
      overview.value = a.overview || '';
      $('#f-counter').textContent = `${overview.value.length} / 10000`;
      if (a.latitude && a.longitude) { setPoint(a.latitude, a.longitude); map.setView([a.latitude, a.longitude], 14); }
    } catch (e) { handleApiError(e); return; }
  }

  // ---------- 저장 ----------
  const val = (id) => $('#' + id).value.trim();
  $('#attr-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!val('f-title')) { $('#f-title').classList.add('invalid'); toast('관광지 이름을 입력해 주세요.', 'err'); $('#f-title').focus(); return; }
    $('#f-title').classList.remove('invalid');
    if (!sido.value) { toast('시·도를 골라 주세요.', 'err'); return; }
    if (values.latitude == null) { toast('지도에서 위치를 골라 주세요.', 'err'); return; }
    const body = {
      title: val('f-title'), contentTypeId: values.contentTypeId, areaCode: Number(sido.value),
      siGunGuCode: gugun.value ? Number(gugun.value) : null, addr1: val('f-addr1') || null, addr2: val('f-addr2') || null,
      tel: val('f-tel') || null, homepage: val('f-home') || null, firstImage1: val('f-img') || null,
      overview: overview.value.trim() || null, latitude: values.latitude, longitude: values.longitude,
    };
    const btn = $('#f-submit');
    btn.disabled = true;
    try {
      const res = no ? await api('/api/admin/attractions/' + no, { method: 'PUT', body })
                     : await api('/api/admin/attractions', { method: 'POST', body });
      toast(no ? '저장했어요' : '등록했어요', 'ok');
      setTimeout(() => { location.href = '/attractions/' + res.no; }, 500);
    } catch (err) { btn.disabled = false; handleApiError(err); }
  });

  $('#f-delete').addEventListener('click', async () => {
    const ok = await confirmModal({ title: '관광지를 삭제할까요?', message: '여행 계획에 담긴 관광지는 지울 수 없어요. 삭제하면 되돌릴 수 없어요.', okText: '삭제', danger: true });
    if (!ok) return;
    try {
      await api('/api/admin/attractions/' + no, { method: 'DELETE' });
      toast('삭제했어요', 'ok');
      setTimeout(() => { location.href = '/attractions'; }, 500);
    } catch (err) { handleApiError(err); }
  });
})();
