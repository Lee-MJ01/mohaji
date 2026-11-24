/* 핫플 등록 / 수정 (F105) : 사진 드롭존·미리보기, 지도 클릭 위치(드래그 가능 마커), 유형 스티커, 오늘 이후 날짜 불가 */
(async function () {
  const root = $('#hotnew');
  const id = Number(root.dataset.id) || null;
  const MAX_BYTES = 5 * 1024 * 1024;
  const EXT = ['jpg', 'jpeg', 'png', 'webp', 'gif'];
  const today = new Date();
  const todayIso = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;

  const values = { contentTypeId: 12, latitude: null, longitude: null };
  let file = null;
  let marker = null;

  // ---------- 유형 스티커 (단일 선택) ----------
  const types = $('#f-types');
  const typeList = CONTENT_TYPES.filter((t) => [12, 14, 15, 39, 38, 32, 28, 25].includes(t.id));
  types.innerHTML = typeList.map((t) => `<button type="button" class="sticker" data-type="${t.id}" data-id="${t.id}"><span class="dot"></span>${t.name}</button>`).join('');
  const paintTypes = () => types.querySelectorAll('.sticker').forEach((b) => b.classList.toggle('on', Number(b.dataset.id) === values.contentTypeId));
  types.addEventListener('click', (e) => {
    const b = e.target.closest('.sticker');
    if (!b) return;
    values.contentTypeId = Number(b.dataset.id);
    paintTypes();
  });
  paintTypes();

  $('#f-date').max = todayIso;
  $('#f-date').value = todayIso;
  const desc = $('#f-desc');
  desc.addEventListener('input', () => { $('#f-counter').textContent = `${desc.value.length} / 2000`; });

  // ---------- 사진 드롭존 ----------
  const dz = $('#dz');
  const input = $('#dz-input');
  function setFile(f) {
    const msg = $('#dz-msg');
    msg.className = 'hint err';
    if (!f) return;
    const ext = (f.name.split('.').pop() || '').toLowerCase();
    if (!EXT.includes(ext) || !f.type.startsWith('image/')) { msg.textContent = '이미지 파일(jpg·png·webp·gif)만 올릴 수 있어요.'; input.value = ''; return; }
    if (f.size > MAX_BYTES) { msg.textContent = '사진은 5MB 이하만 올릴 수 있어요.'; input.value = ''; return; }
    file = f;
    msg.textContent = '';
    showPreview(URL.createObjectURL(f));
  }
  function showPreview(src) {
    let img = $('img.preview', dz);
    if (!img) { img = document.createElement('img'); img.className = 'preview'; img.alt = '미리보기'; dz.appendChild(img); }
    img.src = src;
    $('#dz-hint').classList.add('hidden');
  }
  input.addEventListener('change', () => setFile(input.files[0]));
  ['dragenter', 'dragover'].forEach((ev) => dz.addEventListener(ev, (e) => { e.preventDefault(); dz.classList.add('over'); }));
  ['dragleave', 'drop'].forEach((ev) => dz.addEventListener(ev, (e) => { e.preventDefault(); dz.classList.remove('over'); }));
  dz.addEventListener('drop', (e) => { if (e.dataTransfer.files[0]) setFile(e.dataTransfer.files[0]); });

  // ---------- 지도 : 클릭하면 마커, 마커는 끌어서 옮길 수 있다 ----------
  const map = createMap('pickMap');
  function setPoint(lat, lng) {
    values.latitude = Number(lat.toFixed(6));
    values.longitude = Number(lng.toFixed(6));
    if (!marker) {
      marker = L.marker([lat, lng], { draggable: true, icon: pinIcon(values.contentTypeId) }).addTo(map);
      marker.on('dragend', () => { const p = marker.getLatLng(); setPoint(p.lat, p.lng); });
    } else {
      marker.setLatLng([lat, lng]);
    }
    $('#pick-hint').className = 'hint ok';
    $('#pick-hint').textContent = `위도 ${values.latitude}, 경도 ${values.longitude}`;
  }
  map.on('click', (e) => setPoint(e.latlng.lat, e.latlng.lng));
  setTimeout(() => map.invalidateSize(), 200);

  // ---------- 수정 모드 : 기존 값 채우기 ----------
  if (id) {
    $('#f-heading').textContent = '핫플 수정';
    $('#f-submit').textContent = '저장하기';
    $('#f-cancel').href = '/hotplaces/' + id;
    try {
      const h = await api('/api/hotplaces/' + id);
      if (h.userId !== ME.userId) { toast('작성자만 수정할 수 있어요.', 'err'); setTimeout(() => { location.href = '/hotplaces/' + id; }, 800); return; }
      $('#f-title').value = h.title;
      $('#f-date').value = String(h.visitDate).slice(0, 10);
      $('#f-address').value = h.address || '';
      desc.value = h.description || '';
      $('#f-counter').textContent = `${desc.value.length} / 2000`;
      values.contentTypeId = h.contentTypeId;
      paintTypes();
      showPreview(h.imagePath);
      setPoint(h.latitude, h.longitude);
      map.setView([h.latitude, h.longitude], 14);
    } catch (e) { handleApiError(e); return; }
  }

  // ---------- 저장 ----------
  $('#hot-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const title = $('#f-title').value.trim();
    if (!id && !file) { toast('사진을 골라 주세요.', 'err'); return; }
    if (!title) { $('#f-title').classList.add('invalid'); toast('장소 이름을 입력해 주세요.', 'err'); $('#f-title').focus(); return; }
    $('#f-title').classList.remove('invalid');
    if (values.latitude == null) { toast('지도에서 위치를 골라 주세요.', 'err'); return; }
    if (!$('#f-date').value || $('#f-date').value > todayIso) { toast('다녀온 날은 오늘까지만 고를 수 있어요.', 'err'); return; }

    const fd = new FormData();
    if (file) fd.append('image', file);
    fd.append('title', title);
    fd.append('contentTypeId', values.contentTypeId);
    fd.append('visitDate', $('#f-date').value);
    fd.append('description', desc.value);
    fd.append('latitude', values.latitude);
    fd.append('longitude', values.longitude);
    fd.append('address', $('#f-address').value.trim());
    const btn = $('#f-submit');
    btn.disabled = true;
    try {
      const res = await apiForm(id ? `/api/hotplaces/${id}` : '/api/hotplaces', fd, id ? 'PUT' : 'POST');
      toast(id ? '저장했어요' : '붙였어요', 'ok');
      setTimeout(() => { location.href = '/hotplaces/' + res.hotplaceId; }, 500);
    } catch (err) {
      btn.disabled = false;
      handleApiError(err);
    }
  });
})();
