<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { boardsApi } from '@/api/community';
import { NO_VIEW } from '@/api/views';
import { useAuthStore } from '@/stores/auth';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';
import { readSessionDraft, registerDraftCapturer, removeSessionDraft } from '@/utils/sessionDraft';
import { attractionsApi } from '@/api/attractions';
import PostForm from '@/components/common/PostForm.vue';
import PlaceTagField from '@/components/board/PlaceTagField.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const id = computed(() => (route.params.id ? Number(route.params.id) : null));
const draftScope = computed(() => (id.value ? `board:edit:${id.value}` : 'board:new'));
const initial = ref(null);
const busy = ref(false);
const form = ref(null);
// 장소 후기 : 태그한 장소 [{ no, title }] 와 선택 별점
const places = ref([]);
const rating = ref(null);
let unmounted = false;

const unregisterDraft = registerDraftCapturer(() => {
  if (!form.value?.isDirty?.()) return null;
  const base = form.value.getDraft();
  if (!base.title.trim() && !base.content.trim() && !places.value.length) return null;
  return {
    scope: draftScope.value,
    data: {
      title: base.title,
      content: base.content,
      places: places.value.map((p) => ({ no: p.no, title: p.title })),
      rating: rating.value,
    },
  };
});
onBeforeUnmount(() => {
  unmounted = true;
  unregisterDraft();
});

async function restoreDraft() {
  const scope = draftScope.value;
  const draft = readSessionDraft(scope, auth.user?.userId);
  if (!draft) return;
  const ok = await confirm.ask({
    title: '쓰던 내용을 불러올까요?',
    message: '로그인이 끝나기 전에 작성하던 글이 남아 있어요.',
    okText: '불러오기',
  });
  removeSessionDraft(scope);
  if (!ok || unmounted) return;
  form.value?.applyDraft({ title: draft.title, content: draft.content });
  places.value = Array.isArray(draft.places) ? draft.places : [];
  rating.value = places.value.length ? (draft.rating ?? null) : null;
  toast.show('쓰던 내용을 불러왔어요.', 'ok');
}

/** 장소 상세의 "후기 쓰기"에서 ?place=번호 로 넘어오면 그 장소를 미리 붙여 둔다 */
async function preloadPlace() {
  const no = Number(route.query.place);
  if (!Number.isInteger(no) || no <= 0) return;
  try {
    const a = await attractionsApi.get(no);
    if (!places.value.some((p) => p.no === a.no)) places.value = [...places.value, { no: a.no, title: a.title }];
  } catch { /* 장소를 못 찾으면 그냥 빈 태그로 쓴다 */ }
}

onMounted(async () => {
  if (!id.value) {
    await preloadPlace();
    if (!unmounted) await restoreDraft();
    return;
  }
  try {
    const b = await boardsApi.get(id.value, NO_VIEW);
    if (b.userId !== auth.user?.userId) {
      toast.show('작성자만 수정할 수 있어요.', 'err');
      router.replace(`/boards/${id.value}`);
      return;
    }
    initial.value = { title: b.title, content: b.content };
    places.value = (b.places || []).map((p) => ({ no: p.no, title: p.title }));
    rating.value = places.value.length ? (b.rating ?? null) : null;
    if (!unmounted) await restoreDraft();
  } catch (e) {
    handleApiError(e);
  }
});

async function submit(base) {
  busy.value = true;
  const body = { ...base, attractionNos: places.value.map((p) => p.no), rating: places.value.length ? rating.value : null };
  try {
    let target;
    if (id.value) { await boardsApi.update(id.value, body); target = id.value; toast.show('수정했어요', 'ok'); }
    else { target = (await boardsApi.create(body)).id; toast.show('등록했어요', 'ok'); }
    removeSessionDraft(draftScope.value);
    form.value.done();
    router.replace(`/boards/${target}`);
  } catch (e) {
    busy.value = false;
    handleApiError(e);
  }
}
</script>

<template>
  <PostForm ref="form" hand="이야기 들려주세요" :heading="id ? '글 수정' : '글쓰기'" :submit-text="id ? '저장하기' : '등록하기'"
            :cancel-to="id ? `/boards/${id}` : '/boards'" :initial="initial" :busy="busy" @submit="submit">
    <template #extra>
      <PlaceTagField v-model:places="places" v-model:rating="rating" @change="form?.touch()" />
    </template>
  </PostForm>
</template>
