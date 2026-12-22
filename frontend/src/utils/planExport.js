import { dayColor } from '@/utils/constants';
import { fmtDate, fmtShort, won } from '@/utils/format';
import { ORIGIN, RETURN, WEEK, addDays, dayItems, iso, toDate } from '@/utils/plan';
import { fmtClock } from '@/utils/schedule';
import { fmtMinutes } from '@/utils/route';

/** 파일 이름에 쓸 수 없는 문자 정리 */
export function safeFileName(title, fallback = '여행계획') {
  const clean = String(title || '').replace(/[\\/:*?"<>|]/g, '').trim().slice(0, 40);
  return clean || fallback;
}

function escapeIcsText(value) {
  return String(value || '')
    .replace(/\\/g, '\\\\')
    .replace(/\r?\n/g, '\\n')
    .replace(/,/g, '\\,')
    .replace(/;/g, '\\;');
}

function pad2(n) {
  return String(Math.floor(n)).padStart(2, '0');
}

function formatIcsDateTime(dateIso, totalMinutes) {
  const dayOffset = Math.floor(totalMinutes / 1440);
  const mod = ((totalMinutes % 1440) + 1440) % 1440;
  const targetIso = dayOffset ? addDays(dateIso, dayOffset) : dateIso;
  const ymd = targetIso.replace(/-/g, '');
  const hh = pad2(Math.floor(mod / 60));
  const mm = pad2(mod % 60);
  return `${ymd}T${hh}${mm}00`;
}

function formatIcsStamp(date = new Date()) {
  const y = date.getUTCFullYear();
  const m = pad2(date.getUTCMonth() + 1);
  const d = pad2(date.getUTCDate());
  const hh = pad2(date.getUTCHours());
  const mm = pad2(date.getUTCMinutes());
  const ss = pad2(date.getUTCSeconds());
  return `${y}${m}${d}T${hh}${mm}${ss}Z`;
}

function isEndpointBlock(b) {
  return Boolean(b?.endpoint) || b?.uid === ORIGIN || b?.uid === RETURN;
}

function isEndpointItem(it) {
  return Boolean(it?.endpoint) || it?.uid === '@origin' || it?.uid === '@return' || it?.place?.kind === 'HOME';
}

/** 공유·내보내기(ics·이미지)에서는 출발지·귀가지(이름·주소·좌표)를 기본으로 뺀다 */
export function exportableDayItems(blocks) {
  return dayItems((blocks || []).filter((b) => !isEndpointBlock(b))).filter((it) => !isEndpointItem(it));
}

/**
 * 여행 계획을 RFC 5545 표준 캘린더(.ics) 문자열로 만든다.
 * 각 장소의 예상 도착·출발 시각을 일정으로 넣고, 장소가 없는 날은 하루 종일 요약으로 남긴다.
 */
export function buildPlanIcs({ plan, days, schedule, url = '' }) {
  const startIso = String(plan.startDate || '').slice(0, 10);
  const stamp = formatIcsStamp();
  const lines = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//Mohaji//Trip Plan//KO',
    'CALSCALE:GREGORIAN',
    'METHOD:PUBLISH',
    `X-WR-CALNAME:${escapeIcsText(plan.title || '뭐하지 여행 계획')}`,
    'X-WR-TIMEZONE:Asia/Seoul',
  ];

  let eventIdx = 0;
  (days || []).forEach((blocks, d) => {
    const dateIso = addDays(startIso, d);
    const items = exportableDayItems(blocks);
    if (!items.length) return;

    items.forEach((it, idx) => {
      eventIdx += 1;
      const t = schedule?.items?.[it.uid];
      const uid = `enjoytrip-${plan.planId || 'plan'}-d${d + 1}-${it.itemId || idx}-${eventIdx}@enjoytrip.local`;
      const loc = it.place?.addr || [it.sidoName, it.gugunName].filter(Boolean).join(' ') || '';
      const descParts = [
        `${plan.title} · Day ${d + 1}`,
        it.cost ? `예상 비용: ${won(it.cost)}` : '',
        it.memo ? `메모: ${it.memo}` : '',
        url ? `일정 보기: ${url}` : '',
      ].filter(Boolean);

      lines.push('BEGIN:VEVENT');
      lines.push(`UID:${uid}`);
      lines.push(`DTSTAMP:${stamp}`);
      if (t && Number.isFinite(t.arrive)) {
        const startMin = Math.max(0, Math.round(t.arrive));
        const duration = t.night ? 60 : Math.max(30, Number(t.stay) || 60);
        const endMin = Math.max(startMin + 30, Number.isFinite(t.depart) && t.depart > startMin ? Math.round(t.depart) : startMin + duration);
        lines.push(`DTSTART;TZID=Asia/Seoul:${formatIcsDateTime(dateIso, startMin)}`);
        lines.push(`DTEND;TZID=Asia/Seoul:${formatIcsDateTime(dateIso, endMin)}`);
      } else {
        const ymd = dateIso.replace(/-/g, '');
        const nextYmd = addDays(dateIso, 1).replace(/-/g, '');
        lines.push(`DTSTART;VALUE=DATE:${ymd}`);
        lines.push(`DTEND;VALUE=DATE:${nextYmd}`);
      }
      lines.push(`SUMMARY:${escapeIcsText(`[Day ${d + 1}] ${it.title}`)}`);
      if (loc) lines.push(`LOCATION:${escapeIcsText(loc)}`);
      if (descParts.length) lines.push(`DESCRIPTION:${escapeIcsText(descParts.join('\n'))}`);
      lines.push('END:VEVENT');
    });
  });

  lines.push('END:VCALENDAR');
  return `${lines.join('\r\n')}\r\n`;
}

export function triggerBlobDownload(blob, filename) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function downloadPlanIcs({ plan, days, schedule, url = '' }) {
  const ics = buildPlanIcs({ plan, days, schedule, url });
  const blob = new Blob([ics], { type: 'text/calendar;charset=utf-8' });
  triggerBlobDownload(blob, `${safeFileName(plan.title)}.ics`);
  return ics;
}

function drawRoundedRect(ctx, x, y, w, h, r) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

function clipText(ctx, text, maxWidth) {
  const s = String(text || '');
  if (ctx.measureText(s).width <= maxWidth) return s;
  let out = s;
  while (out.length > 1 && ctx.measureText(`${out}…`).width > maxWidth) {
    out = out.slice(0, -1);
  }
  return `${out}…`;
}

/**
 * 외부 라이브러리 없이 Canvas 2D로 여행 일정 카드 PNG를 그린다.
 * 반환: PNG Blob Promise
 */
export async function renderPlanCardPng({ plan, days, schedule, spent = 0, spentAbout = false }) {
  if (typeof document === 'undefined') throw new Error('이미지 저장은 브라우저에서만 할 수 있어요.');
  const W = 960;
  const PAD = 44;
  const startIso = String(plan.startDate || '').slice(0, 10);
  const dayData = (days || []).map((blocks, d) => {
    const dt = toDate(addDays(startIso, d));
    const items = exportableDayItems(blocks);
    return {
      dayNo: d + 1,
      color: dayColor(d),
      dateLabel: `${fmtShort(iso(dt))} (${WEEK[dt.getDay()]})`,
      items,
    };
  });

  // 캔버스 높이 사전 계산
  let totalH = 210;
  dayData.forEach((day) => {
    totalH += 64 + Math.max(1, day.items.length) * 56 + 22;
  });
  totalH += 72;
  const H = Math.min(Math.max(totalH, 520), 6000);

  const canvas = document.createElement('canvas');
  canvas.width = W;
  canvas.height = H;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('이미지 캔버스를 준비하지 못했어요.');

  // 배경
  ctx.fillStyle = '#fbf7ee';
  ctx.fillRect(0, 0, W, H);

  // 헤더 카드
  drawRoundedRect(ctx, PAD, 32, W - PAD * 2, 136, 20);
  ctx.fillStyle = '#ffc93c';
  ctx.fill();
  ctx.lineWidth = 3;
  ctx.strokeStyle = '#2b2118';
  ctx.stroke();

  ctx.fillStyle = '#2b2118';
  ctx.font = '700 18px Pretendard, "Malgun Gothic", sans-serif';
  ctx.fillText('뭐하지 여행 일정표', PAD + 28, 68);

  ctx.font = '800 32px Pretendard, "Malgun Gothic", sans-serif';
  ctx.fillText(clipText(ctx, plan.title || '나의 여행 계획', W - PAD * 2 - 56), PAD + 28, 112);

  const period = `${fmtDate(plan.startDate)} ~ ${fmtDate(plan.endDate)} · ${dayData.length}일`;
  const spentText = `${spentAbout ? '약 ' : ''}${won(spent)}`;
  const budgetText = plan.budget
    ? `1인 예상 경비 ${spentText} / 예산 ${won(plan.budget)}`
    : (spent > 0 ? `1인 예상 경비 ${spentText}` : '');
  ctx.font = '600 18px Pretendard, "Malgun Gothic", sans-serif';
  ctx.fillStyle = '#4a3d31';
  ctx.fillText([period, budgetText].filter(Boolean).join('   |   '), PAD + 28, 146);

  // Day별 카드
  let y = 194;
  for (const day of dayData) {
    const boxH = 54 + Math.max(1, day.items.length) * 54 + 14;
    if (y + boxH > H - 54) break;

    drawRoundedRect(ctx, PAD, y, W - PAD * 2, boxH, 16);
    ctx.fillStyle = '#ffffff';
    ctx.fill();
    ctx.lineWidth = 2;
    ctx.strokeStyle = '#2b2118';
    ctx.stroke();

    // Day 머리띠
    drawRoundedRect(ctx, PAD + 16, y + 14, 118, 30, 15);
    ctx.fillStyle = day.color;
    ctx.fill();
    ctx.fillStyle = '#ffffff';
    ctx.font = '700 15px Pretendard, "Malgun Gothic", sans-serif';
    ctx.fillText(`Day ${day.dayNo}`, PAD + 48, y + 34);

    ctx.fillStyle = '#2b2118';
    ctx.font = '700 18px Pretendard, "Malgun Gothic", sans-serif';
    ctx.fillText(`${day.dateLabel} · ${day.items.length}곳`, PAD + 148, y + 35);

    let rowY = y + 64;
    if (!day.items.length) {
      ctx.fillStyle = '#7c6f63';
      ctx.font = '500 16px Pretendard, "Malgun Gothic", sans-serif';
      ctx.fillText('담긴 장소가 없어요.', PAD + 24, rowY + 22);
    } else {
      day.items.forEach((it, idx) => {
        // 번호 뱃지
        ctx.beginPath();
        ctx.arc(PAD + 34, rowY + 18, 13, 0, Math.PI * 2);
        ctx.fillStyle = day.color;
        ctx.fill();
        ctx.fillStyle = '#ffffff';
        ctx.font = '700 13px Pretendard, "Malgun Gothic", sans-serif';
        ctx.textAlign = 'center';
        ctx.fillText(String(idx + 1), PAD + 34, rowY + 23);
        ctx.textAlign = 'left';

        // 장소 이름
        ctx.fillStyle = '#2b2118';
        ctx.font = '700 18px Pretendard, "Malgun Gothic", sans-serif';
        ctx.fillText(clipText(ctx, it.title, W - PAD * 2 - 260), PAD + 58, rowY + 17);

        // 시각 · 비용 · 메모
        const t = schedule?.items?.[it.uid];
        const timeStr = t ? `${fmtClock(t.arrive)} 도착${t.night ? ' · 숙박' : t.stay ? ` · ${fmtMinutes(t.stay)}` : ''}` : '';
        const sub = [timeStr, it.cost ? won(it.cost) : '', it.memo ? `메모: ${it.memo}` : ''].filter(Boolean).join(' · ');
        ctx.fillStyle = '#6f6256';
        ctx.font = '500 14px Pretendard, "Malgun Gothic", sans-serif';
        ctx.fillText(clipText(ctx, sub || '자유 일정', W - PAD * 2 - 90), PAD + 58, rowY + 38);

        rowY += 54;
      });
    }
    y += boxH + 18;
  }

  // 푸터
  ctx.fillStyle = '#7c6f63';
  ctx.font = '600 15px Pretendard, "Malgun Gothic", sans-serif';
  ctx.fillText('뭐하지에서 만든 여행 일정표', PAD, H - 22);

  return new Promise((resolve, reject) => {
    canvas.toBlob((blob) => {
      if (blob) resolve(blob);
      else reject(new Error('일정 이미지를 만들지 못했어요.'));
    }, 'image/png');
  });
}

export async function downloadPlanImage(args) {
  const blob = await renderPlanCardPng(args);
  triggerBlobDownload(blob, `${safeFileName(args.plan?.title)}_일정카드.png`);
  return blob;
}
