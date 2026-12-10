<script setup>
import { computed, ref } from 'vue';
import { usePlanPickerStore } from '@/stores/planPicker';
import { useBookmarksStore } from '@/stores/bookmarks';
import { areaText } from '@/utils/format';
import { typeName } from '@/utils/constants';
import { reviewLabel } from '@/utils/reviewSummary';

// 관광지 엽서 카드 (.pc) — 목록·메인·근처 관광지 공통. addable 이면 ＋(계획에 담기) 버튼
const props = defineProps({
  a: { type: Object, required: true },
  addable: { type: Boolean, default: false },
  active: { type: Boolean, default: false },
  reason: { type: String, default: '' },
  /** 장소 후기 요약 { count, avg } (없으면 표시 안 함) */
  review: { type: Object, default: null },
});
const emit = defineEmits(['hover']);

const picker = usePlanPickerStore();
const bookmarks = useBookmarksStore();
const broken = ref(false);
const bookmarked = computed(() => bookmarks.isBookmarked({ attractionNo: props.a.no }));
</script>

<template>
  <RouterLink class="pc" :class="{ 'is-active': active }" :to="`/attractions/${a.no}`" :data-no="a.no" data-pop
              @mouseover="emit('hover', a.no, true)" @mouseout="emit('hover', a.no, false)">
    <span class="tag" :data-type="a.contentTypeId">{{ typeName(a.contentTypeId) }}</span>
    <button v-if="addable" class="bm-btn" :class="{ on: bookmarked }" type="button"
            :title="bookmarked ? '내 찜에서 빼기' : '내 찜에 담기'"
            :aria-label="bookmarked ? '내 찜에서 빼기' : '내 찜에 담기'"
            :aria-pressed="bookmarked"
            @click.prevent.stop="bookmarks.quickToggle({ targetType: 'ATTRACTION', attractionNo: a.no, title: a.title })">🔖</button>
    <button v-if="addable" class="add" type="button" title="여행 계획에 담기" aria-label="여행 계획에 담기"
            @click.prevent.stop="picker.show(a.no)">＋</button>
    <div class="ph">
      <img v-if="a.firstImage1 && !broken" :src="a.firstImage1" :alt="a.title" loading="lazy"
           width="320" height="220" @error="broken = true">
      <div v-else class="noimg">사진 준비 중</div>
    </div>
    <div class="bd">
      <div>
        <b>{{ a.title }}</b>
        <small>📍 {{ areaText(a) || a.addr1 || '' }}</small>
        <small v-if="review?.count" class="pc-review">{{ reviewLabel(review) }}</small>
        <p v-if="reason" class="pc-reason">{{ reason }}</p>
      </div>
    </div>
  </RouterLink>
</template>

<style scoped>
.pc .bd .pc-review { display: block; margin-top: 2px; color: #b86e00; font-weight: 700; }
</style>
