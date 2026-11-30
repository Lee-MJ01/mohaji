<script setup>
import { onMounted, ref, watch } from 'vue';
import { attractionsApi } from '@/api/attractions';
import { regionsApi } from '@/api/regions';
import { areaText } from '@/utils/format';
import { CONTENT_TYPES, typeName } from '@/utils/constants';

// 에디터 지도 위 검색 패널 : 결과를 부모에 알려 지도 핀을 그리게 하고, ＋ 로 일정에 담는다
const props = defineProps({
  /** 활성 지역 블록의 시도코드 : 바뀌면 지역 필터를 그 시도로 맞춘다 (사용자가 바꿀 수 있음) */
  preferSido: { type: Number, default: null },
  regionName: { type: String, default: '' },
});
const emit = defineEmits(['results', 'add', 'focus']);

const sidos = ref([]);
const form = ref({ sidoCode: '', contentTypeId: '', keyword: '' });
const results = ref(null); // null = 아직 검색 전
const loading = ref(false);
const error = ref('');

watch(() => props.preferSido, (v) => { if (v) form.value.sidoCode = String(v); }, { immediate: true });
onMounted(() => { regionsApi.sidos().then((s) => { sidos.value = s; }).catch(() => {}); });

async function search() {
  loading.value = true;
  error.value = '';
  try {
    const res = await attractionsApi.list({
      sidoCode: form.value.sidoCode || undefined, contentTypeId: form.value.contentTypeId || undefined,
      keyword: form.value.keyword.trim() || undefined, size: 20,
    });
    results.value = res.items;
    emit('results', res.items);
  } catch (e) {
    error.value = e.message;
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="search-panel">
    <form @submit.prevent="search">
      <select v-model="form.sidoCode" class="select" aria-label="시도">
        <option value="">전체 지역</option>
        <option v-for="s in sidos" :key="s.sidoCode" :value="String(s.sidoCode)">{{ s.sidoName }}</option>
      </select>
      <select v-model="form.contentTypeId" class="select" aria-label="유형">
        <option value="">전체 유형</option>
        <option v-for="t in CONTENT_TYPES" :key="t.id" :value="String(t.id)">{{ t.name }}</option>
      </select>
      <input v-model="form.keyword" class="input" placeholder="장소 이름으로 검색" maxlength="50" aria-label="장소 이름">
      <button class="btn btn-sm btn-yellow" type="submit">검색</button>
    </form>
    <div class="results">
      <p v-if="loading" class="muted" style="padding:10px;font-size:13px">찾는 중…</p>
      <p v-else-if="error" class="muted" style="padding:10px;font-size:13px">{{ error }}</p>
      <p v-else-if="results === null" class="muted" style="padding:10px;font-size:13px">{{ regionName ? `'${regionName}' 블록에 담겨요. ` : '' }}지역이나 이름으로 장소를 찾아 ＋ 를 눌러 담아 보세요.</p>
      <p v-else-if="!results.length" class="muted" style="padding:10px;font-size:13px">검색 결과가 없어요.</p>
      <template v-else>
        <div v-for="a in results" :key="a.no" class="result-item" @click="emit('focus', a)">
          <img v-if="a.firstImage1" :src="a.firstImage1" alt="" loading="lazy" @error="$event.target.style.visibility = 'hidden'">
          <div v-else class="noimg">·</div>
          <div><b>{{ a.title }}</b><small>{{ typeName(a.contentTypeId) }} · {{ areaText(a) }}</small></div>
          <button class="btn btn-sm btn-yellow" type="button" aria-label="담기" @click.stop="emit('add', a)">＋</button>
        </div>
      </template>
    </div>
  </div>
</template>
