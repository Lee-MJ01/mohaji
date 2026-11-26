/** 콘텐츠 유형 (DB contenttypes 와 같은 값) */
export const CONTENT_TYPES = [
  { id: 12, name: '관광지' },
  { id: 14, name: '문화시설' },
  { id: 15, name: '축제·공연' },
  { id: 25, name: '여행코스' },
  { id: 28, name: '레포츠' },
  { id: 32, name: '숙박' },
  { id: 38, name: '쇼핑' },
  { id: 39, name: '음식점' },
];
export const typeName = (id) => (CONTENT_TYPES.find((t) => t.id === Number(id)) || {}).name || '기타';

/** 날씨 아이콘 (OpenWeatherMap 아이콘 앞 두 글자 → 이모지) */
export const WEATHER_EMOJI = { '01': '☀️', '02': '🌤', '03': '⛅', '04': '☁️', '09': '🌧', '10': '🌦', '11': '⛈', '13': '🌨', '50': '🌫' };
export const WEEK_KR = ['일', '월', '화', '수', '목', '금', '토'];

/** Day 색 (tokens.css --day1~5 와 동일) */
export const DAY_COLORS = ['#ff6f59', '#3a86ff', '#2d6a4f', '#9d4edd', '#ff9f1c'];
export const dayColor = (i) => DAY_COLORS[i % DAY_COLORS.length];
