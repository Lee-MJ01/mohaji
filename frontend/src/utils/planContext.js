import { addDays, dayItems, modeOf } from './plan';

const MAX_CONTEXT_LEN = 300;

/**
 * 편집기 현재 상태를 AI 추천용 짧은 상황 요약(300자 이내)으로 만든다.
 * 예: "부산 2박 3일, 지금 2일차(12/21). 2일차에 담긴 곳: 흰여울문화마을, 태종대. 기본 이동 대중교통. 인원 정보 없음."
 */
export function buildPlanContext(state, curDay = 0) {
  const days = Array.isArray(state?.days) ? state.days : [];
  const idx = Math.max(0, Math.min(Number(curDay) || 0, Math.max(0, days.length - 1)));
  const dayBlocks = days[idx] || [];
  const activeBlock = state?.activeUid
    ? days.flat().find((b) => b.uid === state.activeUid) || null
    : null;
  const firstBlock = activeBlock || dayBlocks[0] || days.flat()[0] || null;
  const regionName = firstBlock?.name || '지역 미정';

  const dayCount = Math.max(1, days.length);
  const duration = dayCount <= 1 ? '당일' : `${dayCount - 1}박 ${dayCount}일`;

  let datePart = '';
  if (state?.startDate && /^\d{4}-\d{2}-\d{2}/.test(String(state.startDate))) {
    const isoDate = addDays(String(state.startDate).slice(0, 10), idx);
    const mm = isoDate.slice(5, 7);
    const dd = isoDate.slice(8, 10);
    datePart = `(${mm}/${dd})`;
  }

  const head = `${regionName} ${duration}, 지금 ${idx + 1}일차${datePart}.`;
  const modeName = modeOf(state?.defaultMode).name;
  const peopleText = state?.people ? `인원 ${state.people}명.` : '인원 정보 없음.';
  const tail = `기본 이동 ${modeName}. ${peopleText}`;

  const titles = dayItems(dayBlocks).map((it) => it.title).filter(Boolean);
  let placesPart;
  if (!titles.length) {
    placesPart = `${idx + 1}일차는 아직 비어 있어요.`;
  } else {
    const prefix = `${idx + 1}일차에 담긴 곳: `;
    const budget = MAX_CONTEXT_LEN - head.length - tail.length - prefix.length - 4;
    let joined = '';
    for (let i = 0; i < titles.length; i += 1) {
      const next = joined ? `${joined}, ${titles[i]}` : titles[i];
      if (next.length > budget) {
        if (!joined) joined = titles[i].slice(0, Math.max(0, budget - 1)) + '…';
        else joined += ' 외';
        break;
      }
      joined = next;
    }
    placesPart = `${prefix}${joined}.`;
  }

  const summary = `${head} ${placesPart} ${tail}`;
  return summary.length > MAX_CONTEXT_LEN ? summary.slice(0, MAX_CONTEXT_LEN) : summary;
}

/** 추천 Pick 을 편집기·관광지 목록에서 쓰는 Attraction 모양으로 맞춘다 */
export function pickToAttraction(item, fallbackSidoCode = null) {
  return {
    no: item.attractionNo,
    title: item.name,
    contentTypeId: item.contentTypeId ?? null,
    contentTypeName: item.contentType || '',
    firstImage1: item.image || null,
    latitude: item.lat ?? null,
    longitude: item.lng ?? null,
    addr1: item.addr || '',
    areaCode: item.areaCode ?? fallbackSidoCode ?? null,
    siGunGuCode: item.siGunGuCode ?? null,
    sidoName: item.sidoName || '',
    gugunName: item.gugunName || '',
  };
}
