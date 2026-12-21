<script setup>
/*
 * 여행방 계획안 편집기 : 검색 패널 위 "💛 방 찜" 줄. 누르면 지금 보는 Day 에 담는다(담는 규칙은 검색 ＋ 와 같다).
 * wishes = 방 찜 목록(RoomWish), addedNos = 이 계획안에 이미 담긴 관광지 번호
 */
import { computed, ref } from 'vue';

const props = defineProps({
  wishes: { type: Array, default: () => [] },
  addedNos: { type: Object, default: () => new Set() },
  addedKakaoIds: { type: Object, default: () => new Set() },
  day: { type: Number, default: 1 },
});
const emit = defineEmits(['add', 'focus']);
const open = ref(true);
const isAdded = (w) => Boolean(
  (w.attractionNo != null && props.addedNos.has(w.attractionNo))
  || (w.kakaoPlaceId && props.addedKakaoIds.has(w.kakaoPlaceId)),
);
// 좋아요 많은 순 → 아직 안 담은 곳 먼저
const sorted = computed(() => [...props.wishes].sort((a, b) =>
  (Number(isAdded(a)) - Number(isAdded(b))) || (b.likeCount - a.likeCount)));
const left = computed(() => props.wishes.filter((w) => !isAdded(w)).length);
</script>

<template>
  <div class="wish-strip">
    <button type="button" class="ws-head" :aria-expanded="open" @click="open = !open">
      💛 방 찜 <b>{{ wishes.length }}</b>곳<span v-if="wishes.length" class="muted"> · 안 담은 곳 {{ left }}</span>
      <span class="ws-arrow" aria-hidden="true">{{ open ? '▴' : '▾' }}</span>
    </button>
    <template v-if="open">
      <p v-if="!wishes.length" class="muted ws-none">찜 탭에서 가고 싶은 곳을 찜하면 여기서 바로 담을 수 있어요.</p>
      <ul v-else class="ws-list">
        <li v-for="w in sorted" :key="w.wishId" :class="{ added: isAdded(w) }">
          <button type="button" class="ws-name" :title="w.addr1 || w.title" @click="emit('focus', w)">
            <img v-if="w.firstImage1" :src="w.firstImage1" alt="" loading="lazy"><span v-else class="ph">{{ w.kakaoPlaceId ? (w.placeKind === 'HOTEL' ? '🏨' : '📍') : '🏞️' }}</span>
            <span class="t">{{ w.title }}</span>
            <small v-if="w.likeCount" class="lk">👍{{ w.likeCount }}</small>
          </button>
          <span v-if="isAdded(w)" class="ws-done" title="이미 담았어요">✓</span>
          <button v-else type="button" class="btn btn-sm ws-add" :aria-label="`${w.title} Day ${day} 에 담기`" @click="emit('add', w)">＋</button>
        </li>
      </ul>
    </template>
  </div>
</template>

<style scoped>
.wish-strip { border-bottom: 1.5px dashed var(--line); padding: 6px 10px; background: var(--lining); }
.ws-head { width: 100%; display: flex; align-items: center; gap: 4px; background: none; border: 0; padding: 4px 0; font-size: 13px; font-weight: 700; color: var(--navy); cursor: pointer; text-align: left; }
.ws-head .muted { font-weight: 500; }
.ws-arrow { margin-left: auto; color: var(--case); }
.ws-none { font-size: 12px; padding: 2px 0 6px; }
.ws-list { list-style: none; margin: 0; padding: 0 0 4px; display: grid; gap: 4px; max-height: 168px; overflow: auto; }
.ws-list li { display: flex; align-items: center; gap: 6px; }
.ws-list li.added { opacity: .6; }
.ws-name { flex: 1; min-width: 0; display: flex; align-items: center; gap: 6px; background: none; border: 0; padding: 2px 0; cursor: pointer; text-align: left; color: var(--navy); }
.ws-name img, .ws-name .ph { width: 28px; height: 28px; border-radius: 8px; object-fit: cover; border: 1.5px solid var(--line); flex: none; display: grid; place-items: center; font-size: 13px; background: var(--case-s); }
.ws-name .t { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ws-name .lk { font-size: 11px; color: var(--case); font-weight: 700; flex: none; }
.ws-add { flex: none; min-width: 32px; padding: 0 8px; height: 28px; }
.ws-done { flex: none; width: 32px; text-align: center; font-weight: 800; color: var(--forest); }
</style>
