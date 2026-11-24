/* 관리자 대시보드 : 통계 카드 (뉴스 수집 버튼은 Step 8 에서 추가) */
(async function () {
  try {
    const s = await api('/api/admin/stats');
    const cells = [['회원', s.members], ['여행 계획', s.plans], ['핫플레이스', s.hotplaces], ['게시글', s.boards], ['뉴스', s.news]];
    $('#stats').innerHTML = cells.map(([k, v]) => `<div class="stat" data-pop><b>${Number(v).toLocaleString()}</b><span>${k}</span></div>`).join('');
    observePop($('#stats'));
    $('#news-info').textContent = s.lastCrawledAt
      ? `마지막 수집 : ${fmtDate(s.lastCrawledAt)} ${String(s.lastCrawledAt).slice(11, 16)} · 저장된 기사 ${Number(s.news).toLocaleString()}건`
      : '아직 수집한 기사가 없어요.';
  } catch (e) {
    $('#stats').innerHTML = emptyBox({ em: '😢', title: '통계를 불러오지 못했어요', desc: e.message });
  }
})();
