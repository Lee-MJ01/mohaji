/* =========================================================
   공통 유틸 : REST 호출, 코드 상수, 카드 렌더링, 토스트, 확인 모달
   ========================================================= */

/** 콘텐츠 유형 (DB contenttypes 와 같은 값, 39 는 음식점으로 보정) */
const CONTENT_TYPES = [
  { id: 12, name: '관광지' },
  { id: 14, name: '문화시설' },
  { id: 15, name: '축제·공연' },
  { id: 25, name: '여행코스' },
  { id: 28, name: '레포츠' },
  { id: 32, name: '숙박' },
  { id: 38, name: '쇼핑' },
  { id: 39, name: '음식점' },
];
const typeName = (id) => (CONTENT_TYPES.find((t) => t.id === Number(id)) || {}).name || '기타';

/** REST API 호출. 실패하면 서버의 message 로 Error 를 던진다 */
class ApiError extends Error {
  constructor(message, status) { super(message); this.status = status; }
}
async function api(url, { method = 'GET', body, params } = {}) {
  if (params) {
    const qs = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => { if (v !== null && v !== undefined && v !== '') qs.append(k, v); });
    const s = qs.toString();
    if (s) url += (url.includes('?') ? '&' : '?') + s;
  }
  const opt = { method, headers: { Accept: 'application/json' } };
  if (body !== undefined) {
    opt.headers['Content-Type'] = 'application/json';
    opt.body = JSON.stringify(body);
  }
  const res = await fetch(url, opt);
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
  if (!res.ok) throw new ApiError((data && data.message) || '요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.', res.status);
  return data;
}

/** HTML 이스케이프 */
function esc(v) {
  return String(v ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

/** 지역 셀렉트 채우기 */
async function fillSidoSelect(select, { placeholder = '전체 지역', selected } = {}) {
  const sidos = await api('/api/regions/sidos');
  select.innerHTML = `<option value="">${placeholder}</option>` +
    sidos.map((s) => `<option value="${s.sidoCode}">${esc(s.sidoName)}</option>`).join('');
  if (selected != null) select.value = selected;
  return sidos;
}
async function fillGugunSelect(select, sidoCode, { placeholder = '전체 구·군', selected } = {}) {
  select.innerHTML = `<option value="">${placeholder}</option>`;
  select.disabled = !sidoCode;
  if (!sidoCode) return [];
  const guguns = await api(`/api/regions/sidos/${sidoCode}/guguns`);
  select.innerHTML += guguns.map((g) => `<option value="${g.gugunCode}">${esc(g.gugunName)}</option>`).join('');
  if (selected != null) select.value = selected;
  return guguns;
}

/** 썸네일 (이미지가 없거나 깨지면 유형 이름 패턴으로 대체) */
function thumbHtml(a) {
  const empty = `<div class="thumb-empty"><div><b>${esc(typeName(a.contentTypeId))}</b><span>NO IMAGE</span></div></div>`;
  if (!a.firstImage1) return empty;
  return `<img src="${esc(a.firstImage1)}" alt="${esc(a.title)}" loading="lazy"
           onerror="this.outerHTML=this.nextElementSibling.innerHTML"><template>${empty}</template>`;
}
function areaText(a) {
  return [a.sidoName, a.gugunName].filter(Boolean).join(' ');
}
/** 관광지 카드 */
function attractionCard(a) {
  return `
    <a class="a-card" href="/attractions/${a.no}" data-type="${a.contentTypeId}" data-no="${a.no}">
      <div class="thumb">
        ${thumbHtml(a)}
        <span class="badge"><span class="dot"></span>${esc(typeName(a.contentTypeId))}</span>
      </div>
      <div>
        <div class="meta-line">${esc([a.sidoName, a.gugunName].filter(Boolean).join(' · ') || a.addr1 || '')}</div>
        <h3>${esc(a.title)}</h3>
      </div>
    </a>`;
}
function skeletonCards(n) {
  return Array.from({ length: n }, () => `
    <div class="a-card skeleton"><div class="thumb"></div>
      <div style="display:grid;gap:8px"><div class="line short"></div><div class="line"></div></div></div>`).join('');
}

/** 토스트 */
function toast(message, type = '') {
  let box = $('.toast-box');
  if (!box) { box = document.createElement('div'); box.className = 'toast-box'; document.body.appendChild(box); }
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.textContent = message;
  box.appendChild(el);
  setTimeout(() => el.remove(), 2600);
}

/** 확인 모달 (Promise<boolean>) */
function confirmModal({ title, message, okText = '확인', danger = false }) {
  return new Promise((resolve) => {
    const wrap = document.createElement('div');
    wrap.className = 'modal-backdrop';
    wrap.innerHTML = `
      <div class="modal" role="dialog" aria-modal="true">
        <h3>${esc(title)}</h3><p>${esc(message)}</p>
        <div class="form-actions">
          <button class="btn btn-ghost" data-act="no">취소</button>
          <button class="btn ${danger ? 'btn-accent' : 'btn-primary'}" data-act="yes">${esc(okText)}</button>
        </div>
      </div>`;
    const close = (v) => { wrap.remove(); resolve(v); };
    wrap.addEventListener('click', (e) => {
      if (e.target === wrap || e.target.dataset.act === 'no') close(false);
      if (e.target.dataset.act === 'yes') close(true);
    });
    document.body.appendChild(wrap);
  });
}

/** 지도 (Leaflet + OpenStreetMap 타일, 키 불필요) */
function createMap(el, { center = [36.35, 127.8], zoom = 7 } = {}) {
  const map = L.map(el, { scrollWheelZoom: true, zoomControl: true }).setView(center, zoom);
  L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a>', maxZoom: 19,
  }).addTo(map);
  return map;
}
function pinIcon(type, active = false) {
  return L.divIcon({
    className: '', iconSize: [28, 28], iconAnchor: [14, 28], popupAnchor: [0, -26],
    html: `<div class="pin ${active ? 'is-active' : ''}" data-type="${type}"></div>`,
  });
}

/** 헤더 : 스크롤 시 구분선 */
window.addEventListener('scroll', () => {
  const h = document.querySelector('.site-header');
  if (h) h.classList.toggle('scrolled', window.scrollY > 4);
}, { passive: true });

/** 헤더 : 로그아웃 */
document.addEventListener('click', async (e) => {
  const btn = e.target.closest('[data-logout]');
  if (!btn) return;
  e.preventDefault();
  try {
    await api('/api/auth/logout', { method: 'POST' });
  } finally {
    location.href = '/';
  }
});
