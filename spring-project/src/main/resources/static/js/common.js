/* =========================================================
   공통 유틸 : REST 호출, 코드 상수, 카드 렌더링, 토스트, 확인 모달, 등장 애니메이션
   ========================================================= */

/** 콘텐츠 유형 (DB contenttypes 와 같은 값) */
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

/* ---------- 로그인 정보 : 서버가 head 의 meta 로 내려 준다 (별도 API 호출·401 없이 사용) ---------- */
const ME = (() => {
  const get = (n) => (document.querySelector(`meta[name="${n}"]`) || {}).content || '';
  const userId = get('login-user');
  return { userId, role: get('login-role'), loggedIn: !!userId, isAdmin: get('login-role') === 'ADMIN' };
})();

/* ---------- 날씨 아이콘 (OpenWeatherMap 아이콘 앞 두 글자 → 이모지) ---------- */
const WEATHER_EMOJI = { '01': '☀️', '02': '🌤', '03': '⛅', '04': '☁️', '09': '🌧', '10': '🌦', '11': '⛈', '13': '🌨', '50': '🌫' };
const WEEK_KR = ['일', '월', '화', '수', '목', '금', '토'];

/* ---------- Day 색 (tokens.css --day1~5 와 동일) ---------- */
const DAY_COLORS = ['#ff6f59', '#3a86ff', '#2d6a4f', '#9d4edd', '#ff9f1c'];
const dayColor = (i) => DAY_COLORS[i % DAY_COLORS.length];

/** REST API 호출. 실패하면 서버의 message 로 ApiError 를 던진다 */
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

/** 업로드용 fetch (multipart/form-data) */
async function apiForm(url, formData, method = 'POST') {
  const res = await fetch(url, { method, body: formData, headers: { Accept: 'application/json' } });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
  if (!res.ok) throw new ApiError((data && data.message) || '요청을 처리하지 못했어요.', res.status);
  return data;
}

/** 오류 공통 처리 : 401 이면 로그인 페이지로, 그 밖에는 토스트 */
function handleApiError(e) {
  if (e && e.status === 401) {
    location.href = '/members/login?redirect=' + encodeURIComponent(location.pathname + location.search);
    return;
  }
  toast((e && e.message) || '문제가 생겼어요.', 'err');
}

/** HTML 이스케이프 (사용자 입력을 HTML 에 넣을 때 반드시 사용) */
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
function areaText(a) {
  return [a.sidoName, a.gugunName].filter(Boolean).join(' ');
}

/* ---------- 이미지 / 엽서 카드 ---------- */
function imgOrBlank(src, alt = '') {
  return src
    ? `<img src="${esc(src)}" alt="${esc(alt)}" loading="lazy" onerror="this.replaceWith(Object.assign(document.createElement('div'),{className:'noimg',textContent:'NO IMAGE'}))">`
    : '<div class="noimg">NO IMAGE</div>';
}
/** 관광지 엽서 카드 (.pc) — 목록·메인·근처 관광지 공통. addable=true 면 ＋(계획에 담기) 버튼 */
function pcCard(a, { addable = false } = {}) {
  return `<a class="pc" href="/attractions/${a.no}" data-no="${a.no}" data-pop>
      <span class="tag" data-type="${a.contentTypeId}">${esc(typeName(a.contentTypeId))}</span>
      ${addable ? `<button class="add" type="button" data-add-plan="${a.no}" title="여행 계획에 담기">＋</button>` : ''}
      <div class="ph">${imgOrBlank(a.firstImage1, a.title)}</div>
      <div class="bd"><div><b>${esc(a.title)}</b><small>📍 ${esc(areaText(a) || a.addr1 || '')}</small></div></div>
    </a>`;
}
function skeletonCards(n) {
  return Array.from({ length: n }, () => '<div class="sk-card skeleton"></div>').join('');
}
function emptyBox({ em = '🧳', title, desc = '', action = '' }) {
  return `<div class="empty"><span class="em">${em}</span><b>${esc(title)}</b><p>${esc(desc)}</p>${action}</div>`;
}

/* ---------- 페이지네이션 : PageResponse → .pager ---------- */
function renderPager(el, { page, totalPages }, onMove, windowSize = 10) {
  if (!totalPages || totalPages <= 1) { el.innerHTML = ''; return; }
  const start = Math.floor((page - 1) / windowSize) * windowSize + 1;
  const end = Math.min(start + windowSize - 1, totalPages);
  let h = `<button type="button" data-p="${start - 1}" ${start === 1 ? 'disabled' : ''} aria-label="이전">‹</button>`;
  for (let p = start; p <= end; p++) h += `<button type="button" data-p="${p}" class="${p === page ? 'on' : ''}">${p}</button>`;
  h += `<button type="button" data-p="${end + 1}" ${end >= totalPages ? 'disabled' : ''} aria-label="다음">›</button>`;
  el.innerHTML = h;
  el.onclick = (e) => { const b = e.target.closest('button[data-p]'); if (b && !b.disabled) onMove(Number(b.dataset.p)); };
}

/* ---------- 날짜·금액 ---------- */
const fmtDate = (s) => (s ? String(s).slice(0, 10).replaceAll('-', '.') : '');   // 2026.11.24
const fmtShort = (s) => (s ? String(s).slice(5, 10).replace('-', '.') : '');     // 11.24
function fmtRelative(s) {
  const d = (Date.now() - new Date(s)) / 60000;
  if (d < 60) return `${Math.max(1, Math.floor(d))}분 전`;
  if (d < 1440) return `${Math.floor(d / 60)}시간 전`;
  if (d < 2880) return '어제';
  return fmtDate(s);
}
const won = (n) => '₩' + Number(n || 0).toLocaleString();

/* ---------- 토스트 / 확인 모달 ---------- */
function toast(message, type = '') {
  let box = $('.toast-box');
  if (!box) { box = document.createElement('div'); box.className = 'toast-box'; document.body.appendChild(box); }
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.textContent = message;
  box.appendChild(el);
  setTimeout(() => el.remove(), 2600);
}
function confirmModal({ title, message, okText = '확인', danger = false }) {
  return new Promise((resolve) => {
    const wrap = document.createElement('div');
    wrap.className = 'modal-backdrop';
    wrap.innerHTML = `
      <div class="modal" role="dialog" aria-modal="true">
        <h3>${esc(title)}</h3><p>${esc(message)}</p>
        <div class="form-actions">
          <button class="btn btn-ghost" data-act="no">취소</button>
          <button class="btn ${danger ? 'btn-danger' : 'btn-coral'}" data-act="yes">${esc(okText)}</button>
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

/* ---------- 지도 (Leaflet + OpenStreetMap 타일, 키 불필요) ---------- */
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
/** 번호 핀 (여행 계획) */
function numIcon(n, color) {
  return L.divIcon({ className: '', iconSize: [30, 30], iconAnchor: [15, 15],
    html: `<div class="pin-num" style="--c:${color}">${n}</div>` });
}
/** 충전소 핀 : state = 'ok' | 'use' | 'off' */
function evIcon(state) {
  return L.divIcon({ className: '', iconSize: [24, 24], iconAnchor: [12, 12],
    html: `<div class="pin-ev ${state === 'ok' ? '' : state}">⚡</div>` });
}
/** 하버사인 직선거리(km) : a, b = [lat, lng] */
function haversineKm(a, b) {
  const R = 6371, r = Math.PI / 180;
  const x = Math.sin((b[0] - a[0]) * r / 2) ** 2 +
    Math.cos(a[0] * r) * Math.cos(b[0] * r) * Math.sin((b[1] - a[1]) * r / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(x));
}

/* ---------- 등장 애니메이션 : [data-pop] ---------- */
const reduceMotion = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
const popObserver = new IntersectionObserver((entries) => entries.forEach((en, i) => {
  if (!en.isIntersecting) return;
  setTimeout(() => en.target.classList.add('in'), reduceMotion ? 0 : Math.min(i, 8) * 60);
  popObserver.unobserve(en.target);
}), { threshold: 0.12 });
/** 새로 그린 영역 안의 [data-pop] 을 관찰 (innerHTML 갱신 후 매번 호출) */
function observePop(root = document) { $$('[data-pop]:not(.in)', root).forEach((el) => popObserver.observe(el)); }
document.addEventListener('DOMContentLoaded', () => observePop());

/* ---------- 헤더 : 모바일 메뉴, 로그아웃 ---------- */
document.addEventListener('click', (e) => {
  if (e.target.closest('[data-drawer-open]')) $('[data-drawer]')?.classList.add('open');
  const d = e.target.closest('[data-drawer]');
  if (d && e.target === d) d.classList.remove('open');
});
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

/* ---------- 여행 계획에 담기 모달 (관광지 목록·상세·메인 공통) ---------- */
document.addEventListener('click', async (e) => {
  const btn = e.target.closest('[data-add-plan]');
  if (!btn) return;
  e.preventDefault();
  e.stopPropagation();
  try {
    const plans = await api('/api/plans/me');
    const wrap = document.createElement('div');
    wrap.className = 'modal-backdrop';
    wrap.innerHTML = `<div class="modal" role="dialog" aria-modal="true"><h3>어느 계획에 담을까요?</h3>
      <p>마지막 날 끝에 추가돼요.</p>
      <div class="list-pick">${plans.length
        ? plans.map((p) => `<button type="button" data-plan="${p.planId}">${esc(p.title)} · ${fmtShort(p.startDate)}</button>`).join('')
        : '<p class="muted">아직 계획이 없어요.</p>'}</div>
      <div class="form-actions"><button class="btn btn-ghost" data-act="no">취소</button>
        <a class="btn btn-coral" href="/plans/new?add=${btn.dataset.addPlan}">+ 새 계획 만들기</a></div></div>`;
    wrap.addEventListener('click', async (ev) => {
      if (ev.target === wrap || ev.target.dataset.act === 'no') return wrap.remove();
      const pick = ev.target.closest('[data-plan]');
      if (!pick) return;
      try {
        await api(`/api/plans/${pick.dataset.plan}/items`, { method: 'POST', body: { attractionNo: Number(btn.dataset.addPlan) } });
        toast('여행 계획에 담았어요', 'ok');
        wrap.remove();
      } catch (err) { handleApiError(err); }
    });
    document.body.appendChild(wrap);
  } catch (err) { handleApiError(err); }
});
