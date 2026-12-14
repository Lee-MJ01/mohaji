<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { boardsApi } from '@/api/community';
import { useEngagedView } from '@/composables/useEngagedView';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { lastListUrl } from '@/composables/useListQuery';
import { handleApiError } from '@/utils/apiError';
import { fmtDate } from '@/utils/format';
import CommentList from '@/components/board/CommentList.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import StarRating from '@/components/common/StarRating.vue';

const route = useRoute();
const listUrl = lastListUrl('/boards');
const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const b = ref(null);
const error = ref(null);
const id = computed(() => Number(route.params.id));
const mine = computed(() => auth.isLoggedIn && b.value && auth.user.userId === b.value.userId);

async function load() {
  b.value = null;
  error.value = null;
  try {
    b.value = await boardsApi.get(id.value);
    document.title = `${b.value.title} · 뭐하지`;
  } catch (e) {
    error.value = { title: e.status === 404 ? '글을 찾을 수 없어요' : '글을 불러오지 못했어요', desc: e.message };
  }
}
watch(id, () => { if (route.name === 'board-detail') load(); }, { immediate: true });
useEngagedView('boards', id, computed(() => b.value?.boardId === id.value));

async function remove() {
  const ok = await confirm.ask({ title: '글을 삭제할까요?', message: '삭제하면 댓글도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await boardsApi.remove(id.value);
    toast.show('삭제했어요', 'ok');
    router.replace('/boards');
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="article" class="wrap">
    <EmptyBox v-if="error" em="🧭" :title="error.title" :desc="error.desc">
      <RouterLink class="btn btn-coral" :to="listUrl">목록으로</RouterLink>
    </EmptyBox>
    <template v-else-if="b">
      <div style="padding-top:32px"><RouterLink class="link-arrow" :to="listUrl">← 목록으로</RouterLink></div>
      <article class="article" style="margin-top:14px">
        <div class="article-head">
          <span class="tag">자유게시판</span>
          <h1>{{ b.title }}</h1>
          <div class="article-meta">
            <span>✍ {{ b.userName }}</span><span>🕑 {{ fmtDate(b.createdAt) }} {{ String(b.createdAt).slice(11, 16) }}</span><span>👀 {{ b.hit }}</span>
          </div>
          <div v-if="b.places?.length" class="article-places">
            <RouterLink v-for="p in b.places" :key="p.no" class="place-chip" :to="`/attractions/${p.no}`">📍 {{ p.title }}</RouterLink>
            <span v-if="b.rating" class="place-rating"><StarRating :model-value="b.rating" readonly label="별점" /> <b>{{ b.rating }}점</b></span>
          </div>
        </div>
        <div class="article-body">{{ b.content }}</div>
        <div class="article-foot">
          <RouterLink class="btn btn-sm" :to="listUrl">목록</RouterLink>
          <div style="display:flex;gap:8px">
            <RouterLink v-if="mine" class="btn btn-sm" :to="`/boards/${id}/edit`">수정</RouterLink>
            <button v-if="mine" class="btn btn-sm btn-danger" type="button" @click="remove">삭제</button>
          </div>
        </div>
      </article>
      <CommentList :key="id" :board-id="id" />
    </template>
  </main>
</template>

<style scoped>
.article-places { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.place-chip { display: inline-flex; align-items: center; padding: 4px 12px; background: var(--mustard-s); border: var(--bd); border-radius: 999px; font-size: 13px; font-weight: 700; color: var(--ink); text-decoration: none; }
.place-chip:hover { background: var(--mustard); }
.place-rating { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; }
</style>
