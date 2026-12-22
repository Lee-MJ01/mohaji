<script setup>
</script>

<template>
  <main class="wrap legal-page">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">서비스 안내</span>개인정보 처리방침</h1>
        <p>뭐하지가 어떤 정보를 다루고 어떻게 지우는지 안내해요.</p>
      </div>
    </div>

    <div class="legal-banner" role="note">
      포트폴리오 시연 서비스예요. 실제 집 주소나 민감한 정보는 넣지 마세요.
    </div>

    <div class="legal-body">
      <section class="panel">
        <h2>1. 수집하는 정보</h2>
        <ul>
          <li><b>회원 정보</b>: 아이디, 이름, 이메일, 관심 지역(선택). 비밀번호는 원래 값을 알아낼 수 없는 형태로 바꿔 저장해요.</li>
          <li><b>여행 계획과 기록</b>: 사용자가 입력한 여행 계획, 일정·메모·경비, 출발지·귀가지, 핫플레이스, 게시판·QnA 글과 댓글, 찜 목록, 여행 취향 결과.</li>
          <li><b>여행방</b>: 여행방 대화, 찜, 투표, 할 일, 정산 내역과 영수증 사진.</li>
          <li><b>AI 도우미</b>: 사용자가 입력한 질문과 AI 대화 내용.</li>
          <li><b>접속 정보</b>: 접속 IP는 요청 횟수를 제한하려고 서버 메모리에 잠시만 보관해요.</li>
        </ul>
      </section>

      <section class="panel">
        <h2>2. 이용 목적</h2>
        <ul>
          <li>로그인 유지, 회원 식별, 계정 관리에 써요.</li>
          <li>여행 계획 저장, 이동 시간·경로 계산, 여행방 공동 편집과 정산, AI 추천 답변을 제공하는 데 써요.</li>
          <li>과도한 요청을 막고 서비스가 안정적으로 동작하도록 보호하는 데 써요.</li>
        </ul>
      </section>

      <section class="panel">
        <h2>3. 보관과 삭제</h2>
        <ul>
          <li>회원 탈퇴 시 계정 정보, 여행 계획, 핫플레이스, 게시판·QnA 글 등 내 데이터를 삭제해요.</li>
          <li>여행방에 남긴 대화나 정산 기록은 다른 참여자의 기록을 유지하려고 이름 없이 남을 수 있어요.</li>
          <li>여행방 지출에서 영수증을 빼거나 지출·여행방을 지우면 영수증 사진도 함께 지워요.</li>
          <li>접속 IP의 호출 제한 기록은 일정 시간이 지나면 메모리에서 사라져요.</li>
        </ul>
      </section>

      <section class="panel">
        <h2>4. 외부 서비스 전송</h2>
        <ul>
          <li><b>AI 제공자</b>: AI 답변을 만들거나 영수증 금액을 읽으려고 AI 대화 내용과 영수증 사진을 외부 AI 제공자에게 보내요.</li>
          <li><b>카카오</b>: 장소 검색과 길찾기를 계산하려고 검색어와 좌표를 카카오 API에 보내요.</li>
          <li><b>OpenWeatherMap</b>: 날씨 예보를 받으려고 여행지 좌표를 보내요.</li>
          <li><b>OpenStreetMap</b>: 지도를 화면에 그리려고 브라우저가 OpenStreetMap에서 지도 타일을 불러와요.</li>
        </ul>
      </section>

      <section class="panel">
        <h2>5. 쿠키와 브라우저 저장소</h2>
        <ul>
          <li>로그인 상태를 유지하려고 서버 쿠키를 사용해요.</li>
          <li>아이디 저장, 비회원 임시 계획, 최근 고른 출발지, 화면 설정, 오프라인 보기 캐시 등을 브라우저 저장소(localStorage, sessionStorage, 캐시)에 보관해요.</li>
          <li>브라우저 설정에서 쿠키와 저장 데이터를 언제든 지울 수 있어요.</li>
        </ul>
      </section>

      <section class="panel">
        <h2>6. 문의</h2>
        <p>
          개인정보나 데이터 삭제 문의는
          <a class="legal-link" href="https://github.com/Lee-MJ01/mohaji/issues" target="_blank" rel="noopener noreferrer">
            GitHub 저장소 이슈(https://github.com/Lee-MJ01/mohaji/issues)
          </a>에 남겨 주세요.
          이슈는 누구나 볼 수 있으니 이름, 이메일, 주소는 적지 말고 아이디 앞 두 글자와 요청 내용만 남겨 주세요.
        </p>
      </section>

      <div class="legal-foot">
        <RouterLink class="btn btn-sm" to="/terms">이용약관 보기</RouterLink>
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
