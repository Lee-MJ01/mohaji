<script setup>
</script>

<template>
  <main class="wrap legal-page">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">서비스 안내</span>이용약관</h1>
        <p>뭐하지를 이용할 때 알아 두면 좋은 내용을 정리했어요.</p>
      </div>
    </div>

    <div class="legal-banner" role="note">
      포트폴리오 시연 서비스예요. 실제 집 주소나 민감한 정보는 넣지 마세요.
    </div>

    <div class="legal-body">
      <section class="panel">
        <h2>1. 서비스 소개</h2>
        <p>
          뭐하지는 관광지 탐색, 여행 계획 작성, 여행방 공동 계획과 정산, AI 여행 도우미 기능을 제공하는 포트폴리오 시연 서비스예요.
          시연 환경 특성상 기능이 바뀌거나 데이터가 초기화되거나 운영이 중단될 수 있어요.
        </p>
      </section>

      <section class="panel">
        <h2>2. 계정과 이용</h2>
        <ul>
          <li>회원가입할 때 아이디, 비밀번호, 이름, 이메일을 입력하고 이용약관과 개인정보 처리방침에 동의해야 해요.</li>
          <li>이메일 인증 기능이 없어 비밀번호 찾기 기능은 제공하지 않아요. 로그인 상태라면 내 정보 수정에서 비밀번호를 바꿀 수 있어요.</li>
          <li>다른 사람 정보를 도용하거나 자동화 도구로 과도한 요청을 보내면 이용이 제한될 수 있어요.</li>
        </ul>
      </section>

      <section class="panel">
        <h2>3. 공개 범위와 주의사항</h2>
        <ul>
          <li>자유게시판, 핫플레이스, QnA(비밀글 제외)에 올린 글과 공개로 켠 여행 계획은 누구나 볼 수 있어요.</li>
          <li>여행 계획을 공개해도 출발지와 귀가지는 다른 사람에게 보이지 않아요.</li>
          <li>실제 집 주소, 주민등록번호, 카드번호 같은 민감한 정보는 입력하거나 사진으로 올리지 말아 주세요.</li>
        </ul>
      </section>

      <section class="panel">
        <h2>4. 외부 정보와 참고 안내</h2>
        <p>
          관광지 정보, 날씨, 길찾기, 교통편, AI 답변과 영수증 읽기 결과는 참고용이에요.
          실제 영업시간, 요금, 경로는 방문 전에 한 번 더 확인해 주세요.
        </p>
      </section>

      <section class="panel">
        <h2>5. 탈퇴와 문의</h2>
        <ul>
          <li>내 정보(마이페이지)에서 언제든 탈퇴할 수 있어요. 탈퇴 시 삭제되는 정보는 <RouterLink class="legal-link" to="/privacy">개인정보 처리방침</RouterLink>에서 확인할 수 있어요.</li>
          <li>
            오류 제보나 이용 문의는
            <a class="legal-link" href="https://github.com/Lee-MJ01/mohaji/issues" target="_blank" rel="noopener noreferrer">
              GitHub 저장소 이슈(https://github.com/Lee-MJ01/mohaji/issues)
            </a>에 남겨 주세요. 이슈는 누구나 볼 수 있으니 개인정보는 적지 마세요.
          </li>
        </ul>
      </section>

      <div class="legal-foot">
        <RouterLink class="btn btn-sm" to="/privacy">개인정보 처리방침 보기</RouterLink>
        <RouterLink class="btn btn-sm btn-ghost" to="/">홈으로</RouterLink>
      </div>
    </div>
  </main>
</template>

<style scoped>
.legal-page { padding-bottom: 48px; }
.legal-banner {
  margin-bottom: 20px;
  padding: 14px 18px;
  border: 1.5px solid var(--go-d);
  border-radius: var(--r);
  background: var(--mustard-s);
  color: var(--navy);
  font-weight: 700;
  font-size: 14.5px;
}
.legal-body { display: grid; gap: 16px; max-width: 820px; }
.legal-body .panel + .panel { margin-top: 0; }
.legal-body h2 { font-family: var(--disp); font-weight: 400; font-size: 21px; margin-bottom: 10px; }
.legal-body p { font-size: 15px; line-height: 1.75; color: var(--navy); }
.legal-body ul { margin: 0; padding-left: 20px; display: grid; gap: 6px; font-size: 15px; line-height: 1.7; }
.legal-link { color: var(--case); font-weight: 700; text-decoration: underline; text-underline-offset: 3px; word-break: break-all; }
.legal-foot { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 4px; }
</style>
