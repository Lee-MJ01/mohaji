/**
 * 여행 준비물 체크리스트 템플릿 (F6: 계절 · 교통 · 동행).
 * 여행방 할 일과 개인 여행 계획 체크리스트에서 함께 사용한다.
 */

export const SEASONS = [
  { id: 'spring', label: '🌸 봄' },
  { id: 'summer', label: '☀️ 여름' },
  { id: 'autumn', label: '🍁 가을' },
  { id: 'winter', label: '❄️ 겨울' },
];

export const TRANSPORTS = [
  { id: 'car', label: '🚗 자동차·렌터카' },
  { id: 'train', label: '🚆 기차·버스' },
  { id: 'flight', label: '✈️ 비행기' },
  { id: 'transit', label: '🚌 대중교통·도보' },
];

export const COMPANIONS = [
  { id: 'solo', label: '🧳 혼자' },
  { id: 'friends', label: '💑 친구·연인' },
  { id: 'kids', label: '👨‍👩‍👧 아이와 함께' },
  { id: 'parents', label: '👵 부모님·어르신' },
];

const BASE_ITEMS = [
  '신분증 챙기기',
  '지갑·카드·소액 현금',
  '스마트폰 충전기·보조배터리',
  '개인 세면도구·칫솔',
  '상비약(소화제·두통약·밴드)',
  '숙소·교통 예약 내역 확인',
];

const SEASON_ITEMS = {
  spring: ['가벼운 겉옷·바람막이', '미세먼지 마스크', '접이식 우산'],
  summer: ['선크림·선글라스', '휴대용 선풍기·모자', '여벌 옷·작은 수건', '모기 기피제', '우산·우비'],
  autumn: ['일교차 대비 가디건·겉옷', '립밤·핸드크림', '편한 걷기 신발'],
  winter: ['두꺼운 외투·목도리·장갑', '핫팩', '보습 크림·립밤', '미끄럼 방지 신발'],
};

const TRANSPORT_ITEMS = {
  car: ['운전면허증', '차량용 충전기·거치대', '하이패스 카드·주차 확인', '멀미약'],
  train: ['기차·버스 승차권 확인', '목베개·이어폰', '이동 중 물·간단한 간식'],
  flight: ['신분증·모바일 탑승권', '기내 액체류 지퍼백', '수하물 무게·규정 확인'],
  transit: ['교통카드 잔액 충전', '편한 운동화', '가벼운 보조가방'],
};

const COMPANION_ITEMS = {
  solo: ['삼각대·셀카봉', '비상 연락처 메모'],
  friends: ['카메라·여분 배터리', '경비 정산 방법 정하기'],
  kids: ['물티슈·손수건', '아이 여벌 옷·간식', '유모차·아기띠 확인', '어린이 상비약·체온계'],
  parents: ['평소 드시는 약 챙기기', '편한 신발·무릎 보호대', '보온병·따뜻한 물'],
};

/** YYYY-MM-DD 날짜 문자열에서 계절을 추측한다 */
export function detectSeason(dateStr) {
  const m = Number(String(dateStr || '').slice(5, 7));
  if (m >= 3 && m <= 5) return 'spring';
  if (m >= 6 && m <= 8) return 'summer';
  if (m >= 9 && m <= 11) return 'autumn';
  if (m === 12 || m === 1 || m === 2) return 'winter';
  return 'spring';
}

/** 계획 기본 이동 수단(CAR/TRANSIT/WALK)을 템플릿 교통 값으로 맞춘다 */
export function detectTransport(defaultMode) {
  const up = String(defaultMode || '').toUpperCase();
  if (up === 'CAR') return 'car';
  return 'transit';
}

/** 선택한 조건으로 중복 없는 준비물 목록 생성 */
export function buildTemplateItems({ season = 'spring', transport = 'transit', companion = 'friends', includeBase = true } = {}) {
  const out = [];
  const seen = new Set();
  const push = (list, category) => {
    (list || []).forEach((title) => {
      const key = title.trim().toLowerCase();
      if (!key || seen.has(key)) return;
      seen.add(key);
      out.push({ title: title.trim(), category });
    });
  };
  if (includeBase) push(BASE_ITEMS, '기본');
  push(SEASON_ITEMS[season], '계절');
  push(TRANSPORT_ITEMS[transport], '교통');
  push(COMPANION_ITEMS[companion], '동행');
  return out;
}
