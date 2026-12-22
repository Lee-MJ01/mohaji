<script setup>
import { onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { hotplacesApi } from '@/api/hotplaces';
import { regionsApi } from '@/api/regions';
import { useAuthStore } from '@/stores/auth';
import { useBookmarksStore } from '@/stores/bookmarks';
import { useToastStore } from '@/stores/toast';
import { useListQuery } from '@/composables/useListQuery';
import { usePopIn } from '@/composables/usePopIn';
import { handleApiError, requireLogin } from '@/utils/apiError';
import { fmtShort } from '@/utils/format';
import { CONTENT_TYPES } from '@/utils/constants';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const bookmarks = useBookmarksStore();
const toast = useToastStore();
const { query, apply } = useListQuery({ contentTypeId: '', sidoCode: '', sort: 'latest', mine: '', page: 1 });
const root = ref(null);
usePopIn(root);

const res = ref(null);
const error = ref('');
const sidos = ref([]);

async function load() {
  error.value = '';
  const q = query.value;
  try {
    res.value = await hotplacesApi.list({
      contentTypeId: q.contentTypeId || undefined, sidoCode: q.sidoCode || undefined,
      sort: ['popular', 'views'].includes(q.sort) ? q.sort : 'latest',
      mine: q.mine === '1' ? true : undefined,
      page: q.page, size: 12,
    });
  } catch (e) {
    error.value = e.message;
  }
}
watch(query, () => { if (route.name === 'hotplaces') load(); });
onMounted(() => {
  load();
  if (auth.isLoggedIn) bookmarks.load();
  regionsApi.sidos().then((s) => { sidos.value = s; }).catch((e) => toast.show(e.message, 'err'));
});

const place = (h) => [h.sidoName, fmtShort(h.visitDate)].filter(Boolean).join(' · ');
const move = (page) => { apply({ page }); window.scrollTo({ top: 0 }); };
function goWrite() {
  if (!requireLogin('핫플을 올리려면 로그인이 필요해요. 로그인 화면으로 이동할게요.', '/hotplaces/new')) return;
  router.push('/hotplaces/new');
}

// 좋아요 토글 (로그인 필요 : 401 이면 로그인 화면으로)
async function like(h) {
  if (!requireLogin('좋아요를 누르려면 로그인이 필요해요. 로그인 화면으로 이동할게요.')) return;
  try {
    const r = await (h.liked ? hotplacesApi.unlike(h.hotplaceId) : hotplacesApi.like(h.hotplaceId));
    h.liked = r.liked;
    h.likeCount = r.likeCount;
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <main id="hot" ref="root" class="wrap">
    <div class="page-head">
      <div><h1 class="title"><span class="hand">회원들이 붙여 둔 사진들</span>핫플레이스</h1></div>
      <MascotStroll page="hotplaces" :lines="['사진 구경하자!', '멍! 여기 가 봤어?', '나도 찍어 줘!']" />
      <button class="btn btn-coral" type="button" @click="goWrite">📷 내 핫플 붙이기</button>
    </div>
    <div class="list-tools">
      <div class="stickers">
        <button type="button" class="sticker" :class="{ on: !query.contentTypeId && query.mine !== '1' }" @click="apply({ contentTypeId: '', mine: '', page: 1 })">전체</button>
        <button v-if="auth.isLoggedIn" type="button" class="sticker" :class="{ on: query.mine === '1' }" @click="apply({ mine: query.mine === '1' ? '' : '1', page: 1 })">내 핫플만</button>
        <button v-for="t in CONTENT_TYPES" :key="t.id" type="button" class="sticker" :data-type="t.id"
                :class="{ on: query.contentTypeId === String(t.id) }" @click="apply({ contentTypeId: String(t.id), page: 1 })">
          <span class="dot"></span>{{ t.name }}
        </button>
      </div>
      <div style="display:flex;gap:8px">
        <select class="select" aria-label="지역" style="height:40px;width:auto" :value="query.sidoCode" @change="apply({ sidoCode: $event.target.value, page: 1 })">
          <option value="">전체 지역</option>
          <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
        </select>
        <select class="select" aria-label="정렬" style="height:40px;width:auto" :value="query.sort" @change="apply({ sort: $event.target.value, page: 1 })">
          <option value="latest">최신순</option><option value="popular">좋아요순</option><option value="views">많이 본 순</option>
        </select>
      </div>
    </div>

    <div class="scrap">
      <template v-if="!res && !error"><div v-for="n in 4" :key="n" class="sk-card skeleton" style="margin-bottom:26px;height:240px"></div></template>
      <EmptyBox v-else-if="error" em="😢" title="목록을 불러오지 못했어요" :desc="error" />
      <EmptyBox v-else-if="!res.items.length" em="📷" :title="query.mine === '1' ? '내가 올린 핫플이 아직 없어요' : '아직 붙여 둔 사진이 없어요'" desc="내가 다녀온 곳을 첫 번째로 붙여 보세요.">
        <button class="btn btn-coral" type="button" @click="goWrite">📷 내 핫플 붙이기</button>
      </EmptyBox>
      <template v-else>
        <div v-for="h in res.items" :key="h.hotplaceId" class="sc" data-pop>
          <RouterLink :to="`/hotplaces/${h.hotplaceId}`">
            <img :src="h.imagePath" :alt="h.title" loading="lazy" width="320" height="240" style="height:auto"
                 @error="$event.target.style.minHeight = '140px'; $event.target.alt = '사진을 불러오지 못했어요'">
          </RouterLink>
          <div class="cap">
            <div><b>{{ h.title }}</b><br><small>📍 {{ place(h) }} · 👀 {{ (h.hit ?? 0).toLocaleString() }}</small></div>
            <div style="display:flex;gap:6px;align-items:center">
              <button class="btn btn-sm" :class="{ 'btn-yellow': bookmarks.isBookmarked({ hotplaceId: h.hotplaceId }) }"
                      type="button" :aria-pressed="bookmarks.isBookmarked({ hotplaceId: h.hotplaceId })"
                      aria-label="내 찜에 담기" title="내 찜에 담기"
                      @click="bookmarks.quickToggle({ targetType: 'HOTPLACE', hotplaceId: h.hotplaceId, title: h.title })">🔖</button>
              <button class="heart" :class="{ on: h.liked }" type="button" :aria-pressed="h.liked" aria-label="좋아요" @click="like(h)">♥ <span>{{ h.likeCount }}</span></button>
            </div>
          </div>
        </div>
      </template>
    </div>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </main>
</template>
