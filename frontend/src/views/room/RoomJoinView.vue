<script setup>
import { onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { roomsApi } from '@/api/rooms';
import { handleApiError } from '@/utils/apiError';
import EmptyBox from '@/components/common/EmptyBox.vue';

const route = useRoute();
const router = useRouter();
const token = route.params.token;

const preview = ref(null);
const error = ref('');
const joining = ref(false);

onMounted(async () => {
  try {
    const p = await roomsApi.preview(token);
    // 이미 멤버면 물어보지 않고 바로 방으로
    if (p.alreadyMember && p.roomId) { router.replace(`/rooms/${p.roomId}`); return; }
    preview.value = p;
  } catch (e) {
    if (e.status === 401) { handleApiError(e); return; }
    // 틀린 링크·예전 링크는 서버가 같은 문구로 알려 준다
    error.value = e.status === 403 ? '초대 링크가 바뀌었거나 없는 방이에요.' : e.message;
  }
});

async function join() {
  joining.value = true;
  try {
    const { roomId } = await roomsApi.join(token);
    router.replace(`/rooms/${roomId}`);
  } catch (e) {
    error.value = e.message;
    preview.value = null;
  } finally {
    joining.value = false;
  }
}
</script>

<template>
  <main class="wrap join-page">
    <div v-if="!preview && !error" class="sk-card skeleton" style="height:200px"></div>
    <EmptyBox v-else-if="error" em="🔗" title="이 링크로는 들어갈 수 없어요" :desc="error">
      <RouterLink class="btn" to="/rooms">내 여행방 보기</RouterLink>
    </EmptyBox>
    <EmptyBox v-else-if="preview.full" em="🚪" title="방이 꽉 찼어요" :desc="`‘${preview.title}’ 방은 더 들어갈 자리가 없어요. 방장에게 물어봐 주세요.`">
      <RouterLink class="btn" to="/rooms">내 여행방 보기</RouterLink>
    </EmptyBox>
    <div v-else class="empty">
      <span class="em">✈️</span>
      <b>{{ preview.ownerName }}님의 ‘{{ preview.title }}’ 방에 들어갈까요?</b>
      <p>지금 {{ preview.memberCount }}명이 함께하고 있어요.</p>
      <button class="btn btn-coral" type="button" :disabled="joining" @click="join">{{ joining ? '들어가는 중…' : '들어가기' }}</button>
    </div>
  </main>
</template>

<style scoped>
.join-page { padding: 60px 0; max-width: 560px; }
</style>
