<script setup>
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { hotplacesApi } from '@/api/hotplaces';
import { useEngagedView } from '@/composables/useEngagedView';
import { useAuthStore } from '@/stores/auth';
import { useBookmarksStore } from '@/stores/bookmarks';
import { usePlanPickerStore } from '@/stores/planPicker';
import { useConfirmStore } from '@/stores/confirm';
import { useToastStore } from '@/stores/toast';
import { handleApiError, requireLogin } from '@/utils/apiError';
import { fmtDate } from '@/utils/format';
import { typeName } from '@/utils/constants';
import MiniMap from '@/components/attraction/MiniMap.vue';
import PostcardCard from '@/components/common/PostcardCard.vue';
import SkeletonCards from '@/components/common/SkeletonCards.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import { usePopIn } from '@/composables/usePopIn';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const bookmarks = useBookmarksStore();
const picker = usePlanPickerStore();
const confirm = useConfirmStore();
const toast = useToastStore();

const h = ref(null);
const root = ref(null);
usePopIn(root); // 근처 관광지 엽서 카드(data-pop) 등장
const error = ref(null);
const near = ref(null);
const nearError = ref('');
const imgBroken = ref(false);
const id = computed(() => Number(route.params.id));
const mine = computed(() => auth.isLoggedIn && h.value && auth.user.userId === h.value.userId);
const bookmarked = computed(() => (h.value ? bookmarks.isBookmarked({ hotplaceId: h.value.hotplaceId }) : false));
function openBookmark() {
  if (!h.value) return;
  bookmarks.openPicker({ targetType: 'HOTPLACE', hotplaceId: h.value.hotplaceId, title: h.value.title });
}
const meta = computed(() => [
  `✍ ${h.value.userName}`, `📅 ${fmtDate(h.value.visitDate)} 다녀옴`, h.value.sidoName ? `📍 ${h.value.sidoName}` : null, h.value.address || null,
].filter(Boolean).join(' · '));

async function load() {
  h.value = null; error.value = null; near.value = null; nearError.value = ''; imgBroken.value = false;
  try {
    h.value = await hotplacesApi.get(id.value);
    document.title = `${h.value.title} · EnjoyTrip`;
  } catch (e) {
    error.value = { title: e.status === 404 ? '핫플레이스를 찾을 수 없어요' : '불러오지 못했어요', desc: e.message };
    return;
  }
  try {
    near.value = await hotplacesApi.nearby(id.value, 3);
  } catch (e) {
    nearError.value = e.message;
  }
}
watch(id, () => { if (route.name === 'hotplace-detail') load(); }, { immediate: true });
watch(() => auth.isLoggedIn, (v) => { if (v) bookmarks.load(); }, { immediate: true });
useEngagedView('hotplaces', id, computed(() => h.value?.hotplaceId === id.value));

async function toggleLike() {
  if (!requireLogin('좋아요를 누르려면 로그인이 필요해요. 로그인 화면으로 이동할게요.')) return;
  try {
    const r = await (h.value.liked ? hotplacesApi.unlike(id.value) : hotplacesApi.like(id.value));
    h.value.liked = r.liked;
    h.value.likeCount = r.likeCount;
  } catch (e) {
    handleApiError(e);
  }
}
async function remove() {
  const ok = await confirm.ask({ title: '핫플을 삭제할까요?', message: '사진도 함께 사라지고 되돌릴 수 없어요.', okText: '삭제', danger: true });
  if (!ok) return;
  try {
    await hotplacesApi.remove(id.value);
    toast.show('삭제했어요', 'ok');
    router.replace('/hotplaces');
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="hot-detail" ref="root" class="wrap">
    <EmptyBox v-if="error" em="🧭" :title="error.title" :desc="error.desc">
      <RouterLink class="btn btn-coral" to="/hotplaces">핫플레이스로</RouterLink>
    </EmptyBox>
    <template v-else-if="h">
      <div style="padding-top:32px"><RouterLink class="link-arrow" to="/hotplaces">← 핫플레이스로</RouterLink></div>
      <div class="detail-top" style="padding-top:18px">
        <figure class="polaroid" style="rotate:-1.5deg;max-width:520px;width:100%">
          <span class="tape"></span>
          <img :src="h.imagePath" :alt="h.title" :style="imgBroken ? 'min-height:240px' : ''" @error="imgBroken = true">
          <figcaption>{{ h.title }}</figcaption>
        </figure>
        <div>
          <span class="tag" :data-type="h.contentTypeId">{{ h.contentTypeName || typeName(h.contentTypeId) }}</span>
          <h1 class="page-title" style="margin:10px 0 4px">{{ h.title }}</h1>
          <p class="muted">{{ meta }}</p>
          <p style="white-space:pre-wrap;margin:16px 0;line-height:1.8">{{ h.description || '' }}</p>
          <div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center">
            <button class="heart" :class="{ on: h.liked }" type="button" @click="toggleLike">♥ {{ h.likeCount }}</button>
            <button class="btn btn-sm btn-coral" type="button" @click="picker.showHotplace(h)">🧳 여행 계획에 담기</button>
            <button class="btn btn-sm" :class="{ 'btn-yellow': bookmarked }" type="button" @click="openBookmark">
              {{ bookmarked ? '🔖 찜 폴더에 담김' : '🔖 찜 폴더에 담기' }}
            </button>
            <span class="muted" title="조회수">👀 {{ (h.hit ?? 0).toLocaleString() }}</span>
            <span style="display:flex;gap:8px">
              <RouterLink v-if="mine" class="btn btn-sm" :to="`/hotplaces/${id}/edit`">수정</RouterLink>
              <button v-if="mine" class="btn btn-sm btn-danger" type="button" @click="remove">삭제</button>
            </span>
          </div>
          <MiniMap :key="h.hotplaceId" :lat="h.latitude" :lng="h.longitude" :type="h.contentTypeId" />
        </div>
      </div>

      <section style="margin-top:40px">
        <div class="section-head"><h2 class="title"><span class="hand">걸어서 닿는 거리</span>근처 관광지</h2></div>
        <div class="pc-grid">
          <SkeletonCards v-if="!near && !nearError" :count="3" />
          <EmptyBox v-else-if="nearError" em="😢" title="근처 관광지를 불러오지 못했어요" :desc="nearError" />
          <EmptyBox v-else-if="!near.length" em="🧭" title="가까운 관광지가 없어요" desc="반경 5km 안에 등록된 관광지가 없어요." />
          <PostcardCard v-for="a in near || []" v-else :key="a.no" :a="a" addable />
        </div>
      </section>
    </template>
  </main>
</template>
