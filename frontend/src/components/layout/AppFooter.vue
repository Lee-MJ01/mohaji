<template>
  <footer class="site-footer">
    <div class="wrap">
      <span class="logo"><img class="logo-mark" :src="'/icons/logo-mark.svg'" alt="" width="30" height="29">뭐하지</span>
      <nav>
        <RouterLink to="/notices">공지사항</RouterLink>
        <RouterLink to="/boards">자유게시판</RouterLink>
        <RouterLink to="/qna">QnA</RouterLink>
        <a href="https://www.data.go.kr/data/15101578/openapi.do" target="_blank" rel="noopener">데이터 출처</a>
      </nav>
      <span>© 2026 뭐하지 · SSAFY Spring PJT</span>
    </div>
  </footer>
</template>
