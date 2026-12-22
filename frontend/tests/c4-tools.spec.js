import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import fs from 'node:fs';
import path from 'node:path';

import { buildDirectionLinks, googleDirectionsUrl, kakaoDirectionsUrl, naverDirectionsUrl } from '@/utils/externalMap';
import { buildPlanIcs, safeFileName } from '@/utils/planExport';
import { buildTemplateItems, detectSeason, detectTransport } from '@/utils/checklistTemplates';
import { KAKAO_SDK, loadKakaoSdk, resetKakaoSdkForTest, sharePlanKakao } from '@/utils/kakaoShare';
import { configApi } from '@/api/config';
import PlanExportMenu from '@/components/plan/PlanExportMenu.vue';
import ChecklistTemplatePicker from '@/components/common/ChecklistTemplatePicker.vue';
import ExternalMapLinks from '@/components/common/ExternalMapLinks.vue';
import PlanDaySection from '@/components/plan/PlanDaySection.vue';

it('공개 계획은 두 장소 사이에만 지도 서비스 경로 링크를 표시한다', async () => {
  const items = [
    { uid: 'a', itemId: 1, attractionNo: 1, title: '출발지', lat: 35.1, lng: 129.1 },
    { uid: 'b', itemId: 2, attractionNo: 2, title: '도착지', lat: 35.2, lng: 129.2 },
  ];
  const w = mount(PlanDaySection, { props: {
    d: 0, plan: { defaultMode: 'WALK' }, blocks: [{ uid: 'blk', name: '부산', items }],
    legRes: { inner: { b: { mode: 'WALK', minutes: 30 } }, access: {} },
  }, global: { stubs: { RouterLink: true } } });
  const menu = w.get('details');
  expect(menu.get('summary').text()).toBe('이전 장소에서 길찾기');
  expect(menu.findAll('a')).toHaveLength(3);
  expect(w.findAll('.stop-card .ext-map-links')).toHaveLength(0);
  w.unmount();
});
import PlanChecklistPanel from '@/components/plan/PlanChecklistPanel.vue';
import { plansApi } from '@/api/plans';

const samplePlan = {
  planId: 7,
  title: '부산 바다 1박 2일',
  startDate: '2026-12-20',
  endDate: '2026-12-21',
  budget: 200000,
  isPublic: true,
  defaultMode: 'CAR',
};

const sampleDays = [
  [{
    uid: 'b1',
    name: '부산',
    items: [
      { itemId: 1, uid: 'u1', title: '해운대해수욕장', latitude: 35.1587, longitude: 129.1604, sidoName: '부산', cost: 0, memo: '아침 산책' },
      { itemId: 2, uid: 'u2', title: '광안리해수욕장', latitude: 35.1532, longitude: 129.1189, sidoName: '부산', cost: 15000, memo: '' },
    ],
  }],
  [],
];

const sampleSchedule = {
  items: {
    u1: { arrive: 540, depart: 630, stay: 90, night: false },
    u2: { arrive: 660, depart: 750, stay: 90, night: false },
  },
};

describe('F5 외부 길안내 웹 링크', () => {
  it('출발지·도착지 좌표가 있으면 카카오·네이버·구글 길찾기 URL을 정확히 만든다', () => {
    const from = { title: '해운대', latitude: 35.1587, longitude: 129.1604 };
    const to = { title: '광안리', latitude: 35.1532, longitude: 129.1189 };

    expect(kakaoDirectionsUrl(to, from)).toContain('https://map.kakao.com/link/from/');
    expect(kakaoDirectionsUrl(to, from)).toContain('/to/');
    expect(naverDirectionsUrl(to, from)).toContain('https://map.naver.com/index.nhn?');
    expect(naverDirectionsUrl(to, from)).toContain('menu=route');
    expect(googleDirectionsUrl(to, from, 'CAR')).toContain('travelmode=driving');

    const links = buildDirectionLinks(to, from, 'WALK');
    expect(links.map((l) => l.id)).toEqual(['kakao', 'naver', 'google']);
    expect(links[2].href).toContain('travelmode=walking');
  });

  it('좌표가 없으면 검색 기반 URL로 안전하게 내려간다', () => {
    const to = { title: '감천문화마을', sidoName: '부산' };
    expect(kakaoDirectionsUrl(to)).toContain('map.kakao.com/?q=');
    expect(naverDirectionsUrl(to)).toContain('map.naver.com/p/search/');
    expect(googleDirectionsUrl(to)).toContain('google.com/maps/dir/?api=1');
  });

  it('ExternalMapLinks 컴포넌트가 3개 외부 지도 링크를 새 탭으로 렌더링한다', () => {
    const w = mount(ExternalMapLinks, {
      props: { to: sampleDays[0][0].items[0], label: '길찾기' },
    });
    const anchors = w.findAll('a');
    expect(anchors).toHaveLength(3);
    anchors.forEach((a) => {
      expect(a.attributes('target')).toBe('_blank');
      expect(a.attributes('rel')).toContain('noopener');
    });
  });
});

describe('F1 일정 내보내기 (.ics · 카카오톡 조건부 노출)', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    configApi.resetCache();
    resetKakaoSdkForTest();
    delete window.Kakao;
    document.querySelectorAll('script[src*="kakaocdn"]').forEach((s) => s.remove());
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('표준 캘린더(.ics) 문자열에 날짜·시각·장소·메모가 담긴다', () => {
    const ics = buildPlanIcs({ plan: samplePlan, days: sampleDays, schedule: sampleSchedule, url: 'http://localhost:8090/plans/7' });
    expect(ics).toContain('BEGIN:VCALENDAR');
    expect(ics).toContain('SUMMARY:[Day 1] 해운대해수욕장');
    expect(ics).toContain('DTSTART;TZID=Asia/Seoul:20261220T090000');
    expect(ics).toContain('DTEND;TZID=Asia/Seoul:20261220T103000');
    expect(ics).toContain('아침 산책');
    expect(ics).toContain('END:VCALENDAR');
    expect(safeFileName('부산/바다:여행?')).toBe('부산바다여행');
  });

  it('서버에 kakaoJsKey가 없으면 카카오톡 공유 버튼을 숨기고, 키가 있으면 보인다', async () => {
    vi.spyOn(configApi, 'publicConfig').mockResolvedValueOnce({ kakaoJsKey: null });
    const wNoKey = mount(PlanExportMenu, {
      props: { plan: samplePlan, days: sampleDays, schedule: sampleSchedule, spent: 15000, totalItems: 2 },
    });
    await flushPromises();
    await wNoKey.find('button').trigger('click');
    expect(wNoKey.text()).not.toContain('카카오톡으로 공유');
    expect(wNoKey.text()).toContain('캘린더 파일 저장 (.ics)');
    expect(wNoKey.text()).toContain('일정 이미지 저장 (PNG)');
    expect(wNoKey.text()).toContain('인쇄 / PDF 저장');

    vi.spyOn(configApi, 'publicConfig').mockResolvedValueOnce({ kakaoJsKey: 'demo-js-key' });
    const wWithKey = mount(PlanExportMenu, {
      props: { plan: samplePlan, days: sampleDays, schedule: sampleSchedule, spent: 15000, totalItems: 2 },
    });
    await flushPromises();
    await wWithKey.find('button').trigger('click');
    expect(wWithKey.text()).toContain('카카오톡으로 공유');
  });

  it('loadKakaoSdk는 키가 있을 때만 공식 CDN과 integrity 속성으로 스크립트를 삽입한다', async () => {
    expect(await loadKakaoSdk('')).toBeNull();
    expect(document.querySelector(`script[src="${KAKAO_SDK.url}"]`)).toBeNull();

    const p = loadKakaoSdk('demo-key');
    const script = document.querySelector(`script[src="${KAKAO_SDK.url}"]`);
    expect(script).not.toBeNull();
    expect(script.getAttribute('integrity')).toBe(KAKAO_SDK.integrity);
    expect(script.getAttribute('crossorigin')).toBe('anonymous');

    const sendDefault = vi.fn();
    window.Kakao = { isInitialized: () => false, init: vi.fn(), Share: { sendDefault } };
    script.dispatchEvent(new Event('load'));
    await p;
    expect(window.Kakao.init).toHaveBeenCalledWith('demo-key');

    await sharePlanKakao('demo-key', { title: '부산 여행', description: '1박 2일', url: 'http://localhost:8090/plans/7' });
    expect(sendDefault).toHaveBeenCalledTimes(1);
  });
});

describe('F6 준비물 체크리스트 템플릿 및 개인 체크리스트', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('계절·교통·동행별 템플릿이 중복 없이 생성되고 날짜에서 계절을 추측한다', () => {
    expect(detectSeason('2026-12-20')).toBe('winter');
    expect(detectSeason('2026-07-15')).toBe('summer');
    expect(detectTransport('CAR')).toBe('car');

    const winterCar = buildTemplateItems({ season: 'winter', transport: 'car', companion: 'kids', includeBase: true });
    const titles = winterCar.map((it) => it.title);
    expect(new Set(titles).size).toBe(titles.length);
    expect(titles).toContain('핫팩');
    expect(titles).toContain('운전면허증');
    expect(titles).toContain('물티슈·손수건');
  });

  it('ChecklistTemplatePicker는 이미 있는 항목을 제외하고 선택한 항목만 apply로 전달한다', async () => {
    const w = mount(ChecklistTemplatePicker, {
      props: { existingTitles: ['신분증 챙기기', '핫팩'], startDate: '2026-12-20', defaultMode: 'CAR' },
    });
    expect(w.text()).toContain('이미 있음');
    await w.find('button.btn-coral').trigger('click');
    const emitted = w.emitted('apply')?.[0]?.[0] || [];
    expect(emitted.length).toBeGreaterThan(0);
    expect(emitted.some((it) => it.title === '신분증 챙기기')).toBe(false);
    expect(emitted.some((it) => it.title === '핫팩')).toBe(false);
  });

  it('PlanChecklistPanel이 준비물 조회·추가·체크 토글을 처리한다', async () => {
    vi.spyOn(plansApi, 'checklist').mockResolvedValue([
      { itemId: 1, planId: 7, title: '우산', category: '계절', checked: false },
    ]);
    vi.spyOn(plansApi, 'addChecklistItem').mockResolvedValue({ itemId: 2, planId: 7, title: '보조배터리', category: null, checked: false });
    vi.spyOn(plansApi, 'updateChecklistItem').mockResolvedValue({ itemId: 1, planId: 7, title: '우산', category: '계절', checked: true });

    const w = mount(PlanChecklistPanel, { props: { planId: 7, startDate: '2026-12-20' } });
    await flushPromises();
    expect(w.text()).toContain('0 / 1개 챙겼어요');

    await w.find('input[name="plan-checklist-title"]').setValue('보조배터리');
    await w.find('form.pc-add').trigger('submit');
    await flushPromises();
    expect(w.text()).toContain('보조배터리');

    const chk = w.find('input.pc-chk');
    await chk.setValue(true);
    await flushPromises();
    expect(w.text()).toContain('1 / 2개 챙겼어요');
  });
});

describe('F9 PWA 매니페스트 · 서비스 워커 캐시 규칙', () => {
  it('manifest.webmanifest와 아이콘, sw.js가 존재하고 로그인·기타 API를 캐시하지 않는다', () => {
    const pubDir = path.resolve(process.cwd(), 'public');
    const manifest = JSON.parse(fs.readFileSync(path.join(pubDir, 'manifest.webmanifest'), 'utf8'));
    expect(manifest.short_name).toBe('뭐하지');
    expect(manifest.display).toBe('standalone');
    expect(manifest.icons.length).toBeGreaterThanOrEqual(2);
    expect(fs.existsSync(path.join(pubDir, 'icons', 'icon-192.png'))).toBe(true);
    expect(fs.existsSync(path.join(pubDir, 'icons', 'icon-512.png'))).toBe(true);

    const sw = fs.readFileSync(path.join(pubDir, 'sw.js'), 'utf8');
    expect(sw).toContain('enjoytrip-plan-api-v2');
    expect(sw).toContain('data.mine === true');
    expect(sw).toContain('CLEAR_PLAN_CACHE');
    // 내 계획 보기 API 정규식 검증: 계획 상세·체크리스트만 허용하고 로그인·목록·기타 API는 제외
    const detailRe = new RegExp(sw.match(/PLAN_DETAIL_API_RE\s*=\s*\/(.+)\/;/)[1]);
    const checklistRe = new RegExp(sw.match(/PLAN_CHECKLIST_API_RE\s*=\s*\/(.+)\/;/)[1]);
    const allowedApi = (p) => detailRe.test(p) || checklistRe.test(p);
    expect(allowedApi('/api/plans/7')).toBe(true);
    expect(allowedApi('/api/plans/7/checklist')).toBe(true);
    expect(allowedApi('/api/auth/login')).toBe(false);
    expect(allowedApi('/api/auth/session')).toBe(false);
    expect(allowedApi('/api/plans/me')).toBe(false);
    expect(allowedApi('/api/plans/public')).toBe(false);
    expect(allowedApi('/api/rooms/abc')).toBe(false);
  });
});
