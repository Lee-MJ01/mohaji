<script setup>
import { computed, onBeforeUnmount, ref, useId } from 'vue';
import { attractionsApi } from '@/api/attractions';
import StarRating from '@/components/common/StarRating.vue';

// 글쓰기의 "장소 태그" : 관광지를 검색해 칩으로 붙이고(최대 5곳), 붙였으면 별점(선택)을 남길 수 있다
const MAX = 5;
const places = defineModel('places', { type: Array, default: () => [] }); // [{ no, title }]
const rating = defineModel('rating', { type: Number, default: null });
const emit = defineEmits(['change']);

const uid = useId();
const keyword = ref('');
const results = ref([]);
const searching = ref(false);
const searched = ref(false);
const open = ref(false);
let timer = null;
let seq = 0;

const full = computed(() => places.value.length >= MAX);
const chosen = computed(() => new Set(places.value.map((p) => p.no)));

function onInput() {
  clearTimeout(timer);
  const q = keyword.value.trim();
  if (q.length < 1) { results.value = []; searched.value = false; open.value = false; return; }
  timer = setTimeout(() => search(q), 300);
}

async function search(q) {
  const my = ++seq;
  searching.value = true;
  try {
    const res = await attractionsApi.list({ keyword: q, size: 6, sort: 'popular' });
    if (my !== seq) return;
    results.value = (res?.items || []).filter((a) => !chosen.value.has(a.no));
    searched.value = true;
    open.value = true;
  } catch {
    if (my === seq) { results.value = []; searched.value = true; open.value = true; }
  } finally {
    if (my === seq) searching.value = false;
  }
}

function add(a) {
  if (full.value || chosen.value.has(a.no)) return;
  places.value = [...places.value, { no: a.no, title: a.title }];
  keyword.value = '';
  results.value = [];
  open.value = false;
  searched.value = false;
  emit('change');
}

function remove(no) {
  const next = places.value.filter((p) => p.no !== no);
  places.value = next;
  if (!next.length) rating.value = null;
  emit('change');
}

function setRating(v) {
  rating.value = v;
  emit('change');
}

onBeforeUnmount(() => clearTimeout(timer));
</script>

<template>
  <div class="field place-tag">
    <label :for="`${uid}-pt`">장소 태그 <span class="muted">(다녀온 곳을 붙이면 그 장소의 후기가 돼요 · 최대 {{ MAX }}곳)</span></label>
    <ul v-if="places.length" class="pt-chips" aria-label="붙인 장소">
      <li v-for="p in places" :key="p.no" class="pt-chip">
        <span>📍 {{ p.title }}</span>
        <button type="button" :aria-label="`${p.title} 빼기`" @click="remove(p.no)">×</button>
      </li>
    </ul>
    <div class="pt-search">
      <input :id="`${uid}-pt`" v-model="keyword" class="input" type="text" maxlength="50" autocomplete="off"
             :disabled="full" :placeholder="full ? `장소는 ${MAX}곳까지 붙일 수 있어요` : '장소 이름을 검색해 보세요'"
             role="combobox" aria-autocomplete="list" :aria-expanded="open" :aria-controls="`${uid}-list`"
             @input="onInput" @keydown.escape="open = false">
      <ul v-if="open" :id="`${uid}-list`" class="pt-list" role="listbox" aria-label="장소 검색 결과">
        <li v-for="a in results" :key="a.no" role="option" :aria-selected="false">
          <button type="button" @click="add(a)">
            <b>{{ a.title }}</b>
            <small>{{ a.sidoName }}<template v-if="a.gugunName"> {{ a.gugunName }}</template></small>
          </button>
        </li>
        <li v-if="searched && !results.length" class="pt-none" role="presentation">{{ searching ? '찾는 중이에요…' : '찾는 장소가 없어요' }}</li>
      </ul>
    </div>
    <div v-if="places.length" class="pt-rating">
      <span class="pt-rating-lbl">별점 <span class="muted">(안 남겨도 돼요)</span></span>
      <StarRating :model-value="rating" label="별점" @update:model-value="setRating" />
      <span v-if="rating" class="muted">{{ rating }}점</span>
    </div>
  </div>
</template>

<style scoped>
.place-tag { position: relative; }
.pt-chips { list-style: none; margin: 0 0 8px; padding: 0; display: flex; flex-wrap: wrap; gap: 6px; }
.pt-chip { display: inline-flex; align-items: center; gap: 4px; padding: 4px 6px 4px 10px; background: var(--mustard-s); border: var(--bd); border-radius: 999px; font-size: 13px; font-weight: 700; }
.pt-chip button { border: 0; background: none; cursor: pointer; font-size: 16px; line-height: 1; padding: 0 4px; color: var(--ink); }
.pt-search { position: relative; }
.pt-list { position: absolute; z-index: 20; left: 0; right: 0; top: calc(100% + 4px); margin: 0; padding: 4px; list-style: none; background: var(--white); border: var(--bd); border-radius: 12px; box-shadow: var(--sh); max-height: 260px; overflow-y: auto; }
.pt-list li button { width: 100%; text-align: left; border: 0; background: none; padding: 8px 10px; border-radius: 8px; cursor: pointer; display: grid; gap: 1px; font: inherit; color: inherit; }
.pt-list li button:hover, .pt-list li button:focus-visible { background: var(--mustard-s); outline: none; }
.pt-list small { color: var(--muted); font-size: 12px; }
.pt-none { padding: 8px 10px; font-size: 13px; color: var(--muted); }
.pt-rating { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 10px; }
.pt-rating-lbl { font-size: 14px; font-weight: 700; }
</style>
