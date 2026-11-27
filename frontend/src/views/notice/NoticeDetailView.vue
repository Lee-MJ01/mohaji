<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { noticesApi } from '@/api/community';
import { useEngagedView } from '@/composables/useEngagedView';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { fmtDate } from '@/utils/format';
import EmptyBox from '@/components/common/EmptyBox.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const n = ref(null);
const error = ref(null);
const id = computed(() => Number(route.params.id));

async function load() {
  n.value = null;
  error.value = null;
  try {
    n.value = await noticesApi.get(id.value);
    document.title = `${n.value.title} · EnjoyTrip`;
  } catch (e) {
    error.value = { title: e.status === 404 ? '공지를 찾을 수 없어요' : '공지를 불러오지 못했어요', desc: e.message };
  }
}
watch(id, () => { if (route.name === 'notice-detail') load(); }, { immediate: true });
useEngagedView('notices', id, computed(() => n.value?.noticeId === id.value));

async function remove() {
  const ok = await confirm.ask({ title: '공지를 삭제할까요?', message: '삭제하면 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await noticesApi.remove(id.value);
    toast.show('삭제했어요', 'ok');
    router.replace('/notices');
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="article" class="wrap">
    <EmptyBox v-if="error" em="🧭" :title="error.title" :desc="error.desc">
      <RouterLink class="btn btn-coral" to="/notices">목록으로</RouterLink>
    </EmptyBox>
    <template v-else-if="n">
      <div style="padding-top:32px"><RouterLink class="link-arrow" to="/notices">← 목록으로</RouterLink></div>
      <article class="article" style="margin-top:14px">
        <div class="article-head">
          <span class="tag coral">공지사항</span> <span v-if="n.pinned" class="tag">상단 고정</span>
          <h1>{{ n.title }}</h1>
          <div class="article-meta">
            <span>✍ {{ n.userName }}</span><span>🕑 {{ fmtDate(n.createdAt) }} {{ String(n.createdAt).slice(11, 16) }}</span><span>👀 {{ n.hit }}</span>
          </div>
        </div>
        <div class="article-body">{{ n.content }}</div>
        <div class="article-foot">
          <RouterLink class="btn btn-sm" to="/notices">목록</RouterLink>
          <div v-if="auth.isAdmin" style="display:flex;gap:8px">
            <RouterLink class="btn btn-sm" :to="`/notices/${id}/edit`">수정</RouterLink>
            <button class="btn btn-sm btn-danger" type="button" @click="remove">삭제</button>
          </div>
        </div>
      </article>
    </template>
  </main>
</template>
