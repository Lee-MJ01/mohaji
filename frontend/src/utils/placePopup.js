import { typeName } from '@/utils/constants';

/**
 * 지도 팝업용 DOM 노드. 사용자·DB 텍스트는 textContent 로만 넣는다.
 * place : { no, title, image, contentTypeId, sub }  ·  link : { text, href, onClick }
 * 후기 한 줄(.pp-review)은 비워 두고 fillReviewLine() 으로 채운다
 */
export function buildPlacePopup(place, link) {
  const box = document.createElement('div');
  box.className = 'place-pop';
  if (place.image && /^https?:\/\//.test(place.image)) {
    const img = document.createElement('img');
    img.src = place.image;
    img.alt = place.title || '';
    img.width = 180;
    img.height = 110;
    img.loading = 'lazy';
    img.className = 'pp-img';
    img.addEventListener('error', () => img.remove());
    box.appendChild(img);
  }
  const title = document.createElement('b');
  title.textContent = place.title || '';
  box.appendChild(title);
  const sub = place.sub || (place.contentTypeId ? typeName(place.contentTypeId) : '');
  if (sub) {
    const s = document.createElement('span');
    s.className = 'pp-sub';
    s.textContent = sub;
    box.appendChild(s);
  }
  const review = document.createElement('span');
  review.className = 'pp-review';
  review.hidden = true;
  box.appendChild(review);
  if (link) {
    const a = document.createElement('a');
    a.className = 'pp-link';
    a.textContent = link.text;
    a.href = link.href;
    a.addEventListener('click', (e) => { e.preventDefault(); link.onClick?.(); });
    box.appendChild(a);
  }
  return box;
}

/** 팝업의 후기 한 줄을 채운다. summary 가 없거나 후기가 0개면 숨긴다 */
export function fillReviewLine(box, summary) {
  const el = box?.querySelector?.('.pp-review');
  if (!el) return;
  if (!summary || !summary.count) { el.hidden = true; el.textContent = ''; return; }
  const star = summary.avg != null ? `★${Number(summary.avg).toFixed(1)} · ` : '';
  el.textContent = `${star}후기 ${summary.count}개`;
  el.hidden = false;
}
