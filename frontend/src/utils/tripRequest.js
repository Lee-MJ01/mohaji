const DAY_MS = 86_400_000;
export const TRIP_MESSAGE_MAX = 500;

const koreanDate = new Intl.DateTimeFormat('sv-SE', { dateStyle: 'short', timeZone: 'Asia/Seoul' });
export const todayInKorea = () => koreanDate.format(new Date());
export const tripNights = (start, end) => (Date.parse(end) - Date.parse(start)) / DAY_MS;
export const lastTripDate = (start) => new Date(Date.parse(start) + 9 * DAY_MS).toISOString().slice(0, 10);
export const durationText = (nights) => nights === 0 ? '당일' : `${nights}박 ${nights + 1}일`;
export const tripPlaces = (value) => (value || '').split(',').map((name) => name.trim()).filter(Boolean);

const companionChoices = /(?:^|[^가-힣])(혼자|친구|연인|가족|아이와|부모님과)(?=$|[^가-힣]|(?:랑|와|과)(?=$|[^가-힣]))/g;
const transportChoices = /(?:^|[^가-힣])(대중교통|자동차)(?=$|[^가-힣]|(?:으로|로)(?=$|[^가-힣]))/g;

function uniqueChoice(text, pattern) {
  const choices = [...new Set([...text.matchAll(pattern)].map((match) => match[1]))];
  return choices.length === 1 ? choices[0] : '';
}

function requestedPlaces(text) {
  const labeled = text.match(/(?:꼭\s*(?:넣을|가고\s*싶은)\s*곳)\s*[:：]\s*([^.!?\n]+)/)?.[1];
  // 쉼표로 나눈 조건 중 가운데점으로 나열한 장소 묶음만 인식한다.
  const compact = text.match(/,\s*([가-힣A-Za-z0-9]+(?:\s*·\s*[가-힣A-Za-z0-9]+)+)\s*(?:,\s*)?일정/)?.[1];
  const places = (labeled || compact || '').split(/[,·]/).map((name) => name.trim()).filter(Boolean);
  return places.length <= 5 ? [...new Set(places)].join(', ') : '';
}

// 대화에서 분명히 확인할 수 있는 조건만 옮긴다. 후보가 여럿이면 직접 고르게 한다.
export function tripFormPrefill(text, sidos) {
  const regions = sidos.filter(({ sidoName }) => {
    const alias = sidoName
      .replace(/특별자치도$|특별자치시$|특별시$|광역시$/, '')
      .replace(/^(충청|전라|경상)(남|북)도$/, (_, area, direction) => area[0] + direction);
    return [sidoName, alias].some((name) => name && new RegExp(
      `(?:^|[^가-힣])${name}(?=$|[^가-힣]|(?:에서|으로|로|에|은|는|이랑|과|와)(?:$|[^가-힣]))`,
    ).test(text));
  });
  const stays = [...text.matchAll(/(\d+)\s*박(?:\s*(\d+)\s*일)?/g)];
  const days = [...text.matchAll(/(\d+)\s*일\s*(?:간|일정)/g)];
  const nights = stays.length === 1 && (!stays[0][2] || Number(stays[0][2]) === Number(stays[0][1]) + 1)
    ? Number(stays[0][1]) : stays.length === 0 && days.length === 1 ? Number(days[0][1]) - 1 : '';
  const parties = [...new Set([...text.matchAll(/(\d+)\s*명(?:이서|과|으로|이)?(?=$|[^가-힣])/g)].map((match) => Number(match[1])))];
  const people = parties.length === 1 ? parties[0] : '';
  const dates = text.match(/(\d{4}-\d{2}-\d{2})\s*(?:~|–|부터)\s*(\d{4}-\d{2}-\d{2})/);
  const hasDates = dates && dates[1] >= todayInKorea() && tripNights(dates[1], dates[2]) >= 0 && tripNights(dates[1], dates[2]) <= 9;
  return {
    sido: regions.length === 1 ? regions[0].sidoCode : '',
    nights: Number.isInteger(nights) && nights >= 0 && nights <= 9 ? nights : /(?:^|\s)당일(?:$|\s)/.test(text) ? 0 : '',
    people: people >= 1 && people <= 20 ? people : '',
    companion: uniqueChoice(text, companionChoices),
    transport: uniqueChoice(text, transportChoices),
    places: requestedPlaces(text),
    ...(hasDates ? { dateMode: 'dated', startDate: dates[1], endDate: dates[2] } : {}),
  };
}

function toward(region) {
  const tail = region.charCodeAt(region.length - 1) - 0xac00;
  const batchim = tail >= 0 && tail < 11172 ? tail % 28 : 0;
  return region + (batchim === 0 || batchim === 8 ? '로' : '으로');
}

function partyText(people, companion) {
  const companions = {
    혼자: '혼자 가요', 친구: '친구와 가요', 연인: '연인과 가요', 가족: '가족과 가요',
    아이와: '아이와 가요', 부모님과: '부모님과 가요',
  };
  return [people && `${people}명`, companions[companion]].filter(Boolean).join(', ');
}

function budgetText(budget) {
  const amount = Number(budget);
  return amount > 0 ? `1인 예산 ${(amount / 10_000).toLocaleString('ko-KR')}만 원.` : '';
}

export function buildTripMessage(form, { sidoName, gugunName } = {}) {
  const region = [sidoName, gugunName].filter(Boolean).join(' ');
  const styles = (form.styles || []).slice(0, 3).join('·');
  const party = partyText(form.people, form.companion);
  const undated = form.dateMode !== 'dated';
  const duration = durationText(undated ? Number(form.nights ?? 1) : tripNights(form.startDate, form.endDate));
  const dates = undated ? '날짜는 미정인'
    : [form.startDate, form.endDate].filter((date, i, all) => i === 0 || date !== all[0]).join('~');
  const transport = { 자동차: '자동차로 다녀요.', 대중교통: '대중교통으로 다녀요.' };
  const budget = budgetText(form.budget);
  const note = form.note?.trim().slice(0, 150);

  const sentences = form.recommend
    ? [
        `여행지는 아직 못 정했어요. ${styles ? styles + ' 좋아하는 ' : ''}${form.people ? form.people + '명에게 맞는 ' : ''}국내 여행지를 추천하고, 가장 잘 맞는 곳으로 ${undated ? '날짜 미정' : dates} ${duration} 일정을 짜 줘.`,
        form.companion ? partyText(null, form.companion) + '.' : '',
      ]
    : [
        `${toward(region)} ${dates} ${duration} 여행 일정 짜 줘.`,
        party ? party + '.' : '',
        styles ? `${styles} 좋아해요.` : '',
      ];
  if (transport[form.transport]) sentences.push(transport[form.transport]);

  const beforePlaces = sentences.filter(Boolean).join(' ');
  const availableForPlaces = TRIP_MESSAGE_MAX - beforePlaces.length - (budget ? budget.length + 1 : 0);
  const places = [];
  for (const name of tripPlaces(form.places).slice(0, 5)) {
    const sentence = ` 꼭 넣을 곳: ${[...places, name].join(', ')}.`;
    if (sentence.length <= availableForPlaces) places.push(name);
  }
  if (places.length) sentences.push(`꼭 넣을 곳: ${places.join(', ')}.`);
  if (budget) sentences.push(budget);
  const message = sentences.filter(Boolean).join(' ');
  const remaining = TRIP_MESSAGE_MAX - message.length - ' 요청: .'.length;
  if (!note || remaining <= 0) return message;
  let request = note.slice(0, remaining).trimEnd();
  // 이모지의 앞 글자만 잘려서 남지 않게 한다.
  if (/[\uD800-\uDBFF]$/.test(request)) request = request.slice(0, -1).trimEnd();
  return request ? `${message} 요청: ${request}${/[.!?]$/.test(request) ? '' : '.'}` : message;
}
