<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { roomsApi } from '@/api/rooms';
import { useAuthStore } from '@/stores/auth';
import EmptyBox from '@/components/common/EmptyBox.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const token = computed(() => (typeof route.params.token === 'string' ? route.params.token : ''));

const preview = ref(null);
const error = ref('');
const joining = ref(false);
let requestSeq = 0;

const roomLabel = computed(() => (
  preview.value?.ownerName
    ? `${preview.value.ownerName}님의 ‘${preview.value.title}’`
    : `‘${preview.value?.title ?? ''}’`
));
const loginLocation = computed(() => ({ name: 'login', query: { redirect: route.fullPath } }));
const joinLocation = computed(() => ({ name: 'join', query: { redirect: route.fullPath } }));
const fallbackTo = computed(() => (auth.isLoggedIn ? '/rooms' : '/'));
const fallbackLabel = computed(() => (auth.isLoggedIn ? '내 여행방 보기' : '홈으로'));

async function loadPreview(currentToken) {
  const seq = ++requestSeq;
  preview.value = null;
  error.value = '';
  joining.value = false;
  if (!currentToken) return;
  try {
    const p = await roomsApi.preview(currentToken);
    if (seq !== requestSeq) return;
    // 이미 멤버면 물어보지 않고 바로 방으로
    if (p.alreadyMember && p.roomId) { router.replace(`/rooms/${p.roomId}`); return; }
    preview.value = p;
  } catch (e) {
    if (seq !== requestSeq) return;
    if (e.status === 401) {
      await auth.clearLocalSession();
      if (seq !== requestSeq) return;
      router.push(loginLocation.value);
      return;
    }
    // 틀린 링크·예전 링크는 서버가 같은 문구로 알려 준다
    error.value = e.status === 403 ? '초대 링크가 바뀌었거나 없는 방이에요.' : e.message;
  }
}

watch(token, (nextToken) => {
  loadPreview(nextToken);
}, { immediate: true });

onBeforeUnmount(() => {
  requestSeq += 1;
});

async function join() {
  const currentToken = token.value;
  if (joining.value || !currentToken) return;
  const seq = requestSeq;
  joining.value = true;
  try {
    const { roomId } = await roomsApi.join(currentToken);
    if (seq !== requestSeq) return;
    router.replace(`/rooms/${roomId}`);
  } catch (e) {
    if (seq !== requestSeq) return;
    if (e.status === 401) {
      await auth.clearLocalSession();
      if (seq !== requestSeq) return;
      router.push(loginLocation.value);
      return;
    }
    error.value = e.message;
    preview.value = null;
  } finally {
    if (seq === requestSeq) joining.value = false;
  }
}
</script>

<template>
  <main class="wrap join-page">
    <div v-if="!preview && !error" class="sk-card skeleton" style="height:200px"></div>
    <EmptyBox v-else-if="error" em="🔗" title="이 링크로는 들어갈 수 없어요" :desc="error">
      <RouterLink class="btn" :to="fallbackTo">{{ fallbackLabel }}</RouterLink>
    </EmptyBox>
    <EmptyBox v-else-if="preview.full" em="🚪" title="방이 꽉 찼어요" :desc="`‘${preview.title}’ 방은 더 들어갈 자리가 없어요. 방장에게 물어봐 주세요.`">
      <RouterLink class="btn" :to="fallbackTo">{{ fallbackLabel }}</RouterLink>
    </EmptyBox>
    <div v-else-if="!auth.isLoggedIn" class="empty">
      <span class="em">✈️</span>
      <b>{{ roomLabel }} 방에 초대받았어요</b>
      <p class="join-count">지금 {{ preview.memberCount }}명이 함께하고 있어요.</p>
      <p>로그인하거나 가입하면 바로 들어갈 수 있어요.</p>
      <div class="join-actions">
        <RouterLink class="btn btn-coral" :to="loginLocation">로그인하고 들어가기</RouterLink>
        <RouterLink class="btn" :to="joinLocation">회원가입</RouterLink>
      </div>
    </div>
    <div v-else class="empty">
      <span class="em">✈️</span>
      <b>{{ roomLabel }} 방에 들어갈까요?</b>
      <p>지금 {{ preview.memberCount }}명이 함께하고 있어요.</p>
      <button class="btn btn-coral" type="button" :disabled="joining" @click="join">{{ joining ? '들어가는 중…' : '들어가기' }}</button>
    </div>
  </main>
</template>

<style scoped>
.join-page { padding: 60px 0; max-width: 560px; }
.join-page :deep(.empty) { border: var(--bd); box-shadow: var(--ledge); }
.empty b { overflow-wrap: anywhere; }
.empty .join-count { margin-bottom: 4px; }
.join-actions { display: flex; gap: 10px; justify-content: center; flex-wrap: wrap; }
</style>
