<script setup>
import { computed, onMounted, ref } from 'vue';
import { attractionsApi } from '@/api/attractions';

// 사진 갤러리 (F112) — 대표·근처 핫플·관광공사 사진. 메인 사진을 누르면 크게 보기
const props = defineProps({ attraction: { type: Object, required: true } });

const SOURCE_LABEL = { TOUR_API: '관광공사 사진', HOTPLACE: '회원 핫플 사진' };
const photos = ref([]);
const cur = ref(0);
const zoom = ref(false);
const brokenMain = ref(false);
const hidden = ref(new Set());

function dedupePhotos(list) {
  const seen = new Set();
  return (list || []).filter((p) => {
    const raw = p?.url?.trim();
    if (!raw) return false;
    const key = raw.replace(/^https?:\/\//i, '//').split('?')[0].replace('_image3_', '_image2_').toLowerCase();
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}

onMounted(async () => {
  try {
    photos.value = dedupePhotos(await attractionsApi.photos(props.attraction.no));
  } catch {
    const primary = props.attraction.firstImage1 || props.attraction.firstImage2;
    photos.value = primary ? [{ url: primary, source: 'TOUR_API', title: props.attraction.title }] : [];
  }
});

const photo = computed(() => photos.value[cur.value]);
const label = computed(() => !photo.value ? '' : (SOURCE_LABEL[photo.value.source] || '사진')
  + (photo.value.source === 'HOTPLACE' && photo.value.title ? ` · ${photo.value.title}` : ''));
const select = (i) => { cur.value = i; brokenMain.value = false; };
const hide = (i) => { hidden.value = new Set([...hidden.value, i]); };
</script>

<template>
  <div class="gallery">
    <div class="main">
      <img v-if="photo && !brokenMain" :src="photo.url" :alt="attraction.title" loading="lazy" width="640" height="480"
           style="cursor:zoom-in" @click="zoom = true" @error="brokenMain = true">
      <div v-else class="noimg">사진 준비 중</div>
    </div>
    <span v-if="photo" class="tag src plain">{{ label }}</span>
    <div v-if="photos.length > 1" class="thumbs">
      <button v-for="(p, i) in photos" v-show="!hidden.has(i)" :key="p.url" type="button" :class="{ on: i === cur }"
              :aria-label="`사진 ${i + 1}`" @click="select(i)">
        <img :src="p.url" alt="" loading="lazy" width="76" height="76" @error="hide(i)">
      </button>
    </div>
    <div v-if="zoom && photo" class="modal-backdrop" @click="zoom = false">
      <img :src="photo.url" :alt="attraction.title" @error="zoom = false; brokenMain = true"
           style="max-width:min(92vw,1000px);max-height:88vh;border:var(--bd);border-radius:var(--r);box-shadow:var(--sh-lg)">
    </div>
  </div>
</template>
