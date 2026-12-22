<script setup>
import { onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { plansApi } from '@/api/plans';
import { useListQuery } from '@/composables/useListQuery';
import { usePopIn } from '@/composables/usePopIn';
import { handleApiError } from '@/utils/apiError';
import { fmtShort, won } from '@/utils/format';
import { DAY_MS, toDate } from '@/utils/plan';
import PagerNav from '@/components/common/PagerNav.vue';
import EmptyBox from '@/components/common/EmptyBox.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';

const route = useRoute();
const { query, apply } = useListQuery({ tab: 'mine', sort: 'latest', page: 1 });
const root = ref(null);
usePopIn(root);

const items = ref(null);
const brokenImages = ref(new Set());
const res = ref(null); // 공개 탭의 PageResponse
const error = ref('');
const isMine = () => query.value.tab !== 'public';

function dday(p) {
  const today = new Date(); today.setHours(0, 0, 0, 0);
  if (toDate(p.endDate) < today) return { text: '다녀옴', muted: true };
  if (toDate(p.startDate) <= today) return { text: '여행 중' };
  return { text: `D-${Math.round((toDate(p.startDate) - today) / DAY_MS)}` };
}

async function load() {
  items.value = null;
  res.value = null;
  error.value = '';
  try {
    if (isMine()) items.value = await plansApi.mine();
    else {
      const sort = ['views', 'likes'].includes(query.value.sort) ? query.value.sort : 'latest';
      res.value = await plansApi.publicList({ page: query.value.page, size: 8, sort });
      items.value = res.value.items;
    }
  } catch (e) {
    if (e.status === 401) { handleApiError(e); return; }
    error.value = e.message;
  }
}
watch(query, () => { if (route.name === 'plans') load(); });
onMounted(load);

const setTab = (tab) => apply({ tab: tab === 'mine' ? '' : tab, page: 1 });
const move = (page) => { apply({ page }); window.scrollTo({ top: 0 }); };
</script>

<template>
  <main id="plans" ref="root" class="wrap">
    <div class="page-head">
      <div>
        <h1 class="title">
          <span class="hand">{{ isMine() ? '떠날 날을 세어 봐요' : '다른 여행자의 일정' }}</span>{{ isMine() ? '내 여행 계획' : '공개된 여행 계획' }}
        </h1>
      </div>
      <MascotStroll page="plans" :lines="['멍! 어디 갈까?', '짐은 내가 챙길게!', '다음 여행은 언제야?']" />
      <RouterLink class="btn btn-yellow" to="/plans/new">+ 새 여행 계획</RouterLink>
    </div>
    <div class="stickers" style="margin-bottom:22px">
      <button class="sticker" :class="{ on: isMine() }" type="button" @click="setTab('mine')">내 계획</button>
      <button class="sticker" :class="{ on: !isMine() }" type="button" @click="setTab('public')">공개된 계획 둘러보기</button>
      <select v-if="!isMine()" name="sort" class="select compact" aria-label="정렬" style="width:auto;margin-left:auto" :value="query.sort" @change="apply({ sort: $event.target.value, page: 1 })">
        <option value="latest">최신순</option><option value="views">많이 본 순</option><option value="likes">좋아요순</option>
      </select>
    </div>

    <div class="tickets">
      <template v-if="!items && !error"><div v-for="n in 4" :key="n" class="sk-card skeleton" style="height:150px"></div></template>
      <EmptyBox v-else-if="error" em="😢" title="목록을 불러오지 못했어요" :desc="error" />
      <EmptyBox v-else-if="!items.length && isMine()" em="🧳" title="아직 여행 계획이 없어요" desc="관광지를 담아 첫 번째 계획을 만들어 보세요.">
        <RouterLink class="btn btn-yellow" to="/plans/new">+ 첫 계획 만들기</RouterLink>
      </EmptyBox>
      <EmptyBox v-else-if="!items.length" em="🔎" title="공개된 계획이 아직 없어요" desc="내 계획을 공개로 바꿔 먼저 공유해 보세요." />
      <RouterLink v-for="p in items || []" v-else :key="p.planId" class="ticket" :to="`/plans/${p.planId}`" data-pop>
        <div class="ph">
          <img v-if="p.thumbnail && !brokenImages.has(p.thumbnail)" :src="p.thumbnail" :alt="p.title"
               loading="lazy" width="140" height="100" @error="brokenImages.add(p.thumbnail)">
          <div v-else class="noimg">사진 준비 중</div>
        </div>
        <div class="bd">
          <span class="dday" :style="dday(p).muted ? 'color:var(--muted)' : ''">{{ dday(p).text }}</span>
          <b>{{ p.title }}</b>
          <div class="meta">
            <span>📅 {{ fmtShort(p.startDate) }} – {{ fmtShort(p.endDate) }}</span><span>📍 {{ p.itemCount }}곳</span>
            <span v-if="p.totalCost > 0" title="1인 기준 예상 경비 : 장소 비용 + 도시 간 교통 + 시내 교통 + 주차(추정)">💰 1인 {{ p.parkingCost ? '약 ' : '' }}{{ won(p.totalCost) }}</span>
            <span v-if="!isMine()">👀 {{ (p.hit ?? 0).toLocaleString() }}</span>
            <span v-if="!isMine()">❤️ {{ (p.likeCount ?? 0).toLocaleString() }}</span>
          </div>
          <div>
            <span v-if="!isMine()" class="tag sky">✍ {{ p.userName }}</span>
            <span v-else-if="p.isPublic" class="tag forest">공개</span>
            <span v-else class="tag plain">비공개</span>
          </div>
        </div>
      </RouterLink>
    </div>
    <PagerNav v-if="res" :page="res.page" :total-pages="res.totalPages" @move="move" />
  </main>
</template>
