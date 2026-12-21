import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { useToastStore } from '@/stores/toast';

const ymd = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const addDays = (d, n) => {
  const c = new Date(d);
  c.setDate(c.getDate() + n);
  return c;
};

const SHORT_SIDO = {
  1: '서울', 2: '인천', 3: '대전', 4: '대구', 5: '광주', 6: '부산', 7: '울산', 8: '세종',
  31: '경기', 32: '강원', 33: '충북', 34: '충남', 35: '경북', 36: '경남', 37: '전북', 38: '전남', 39: '제주',
};

const FALLBACK_SIDO_NAMES = [
  '서울', '인천', '대전', '대구', '광주', '부산', '울산', '세종',
  '경기', '강원', '충북', '충남', '경북', '경남', '전북', '전남', '제주',
];

/** 시·도 이름을 띠(marquee)용 짧은 이름으로 줄인다 */
export function shortSidoName(s) {
  if (!s) return '';
  if (SHORT_SIDO[s.sidoCode]) return SHORT_SIDO[s.sidoCode];
  return (s.sidoName || '')
    .replace(/특별자치시|특별자치도|특별시|광역시/g, '')
    .replace(/^충청(북|남)도$/, '충$1')
    .replace(/^경상(북|남)도$/, '경$1')
    .replace(/^전라(북|남)도$/, '전$1')
    .replace(/도$/, '');
}

/** 끊김 없이 흐르는 띠를 위해 시·도 짧은 이름 목록을 2번 이어 붙인다 */
export function toMarqueeLabels(sidos) {
  const base = sidos?.length ? sidos.map(shortSidoName).filter(Boolean) : FALLBACK_SIDO_NAMES;
  return [...base, ...base];
}

/** 홈 첫 화면의 계획 시작 폼 상태·검증·이동 */
export function useStartPlan() {
  const router = useRouter();
  const toast = useToastStore();
  const today = new Date();

  const sido = ref('');
  const start = ref(ymd(addDays(today, 7)));
  const end = ref(ymd(addDays(today, 9)));

  function startPlan() {
    if (!start.value || !end.value) {
      toast.show('여행 날짜를 골라 주세요.', 'err');
      return;
    }
    if (end.value < start.value) {
      toast.show('도착일은 출발일보다 빠를 수 없어요.', 'err');
      return;
    }
    const query = {};
    if (sido.value) query.sido = sido.value;
    query.start = start.value;
    query.end = end.value;
    router.push({ name: 'plan-new', query });
  }

  return { sido, start, end, startPlan };
}
