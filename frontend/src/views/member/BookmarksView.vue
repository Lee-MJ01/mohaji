<script setup>
/* 개인 찜 폴더 관리 페이지 (/bookmarks, F7·D8) */
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useBookmarksStore } from '@/stores/bookmarks';
import { usePlanPickerStore } from '@/stores/planPicker';
import { useToastStore } from '@/stores/toast';
import { useConfirmStore } from '@/stores/confirm';
import { handleApiError } from '@/utils/apiError';
import EmptyBox from '@/components/common/EmptyBox.vue';
import MascotStroll from '@/components/common/MascotStroll.vue';

const router = useRouter();
const route = useRoute();
const store = useBookmarksStore();
const picker = usePlanPickerStore();
const toast = useToastStore();
const confirm = useConfirmStore();

// 저장 안내의 '폴더 열기'로 오면 ?folder= 폴더를 먼저 보여 준다
const activeFolderId = ref(Number(route.query.folder) > 0 ? Number(route.query.folder) : 'ALL');
const activeType = ref('ALL');
const keyword = ref('');
const newFolderName = ref('');
const creating = ref(false);
const renamingId = ref(null);
const renameDraft = ref('');
const editingMemoId = ref(null);
const memoDraft = ref('');

onMounted(() => { store.load(true); });

const filtered = computed(() => {
  const q = keyword.value.trim().toLowerCase();
  return store.items.filter((it) => {
    if (activeFolderId.value !== 'ALL' && it.folderId !== activeFolderId.value) return false;
    if (activeType.value !== 'ALL' && it.targetType !== activeType.value) return false;
    if (q) {
      const hay = `${it.title || ''} ${it.addr || ''} ${it.memo || ''}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });
});

const typeLabel = (t) => (t === 'ATTRACTION' ? '관광지' : t === 'HOTPLACE' ? '핫플' : '카카오');

async function createFolder() {
  const name = newFolderName.value.trim();
  if (!name || creating.value) return;
  creating.value = true;
  try {
    const created = await store.createFolder(name);
    newFolderName.value = '';
    activeFolderId.value = created.folderId;
    toast.show(`'${created.name}' 폴더를 만들었어요.`, 'ok');
  } catch (e) {
    handleApiError(e);
  } finally {
    creating.value = false;
  }
}

function startRename(f) {
  renamingId.value = f.folderId;
  renameDraft.value = f.name;
}

async function saveRename(f) {
  const name = renameDraft.value.trim();
  if (!name) return;
  try {
    await store.renameFolder(f.folderId, name);
    renamingId.value = null;
    toast.show('폴더 이름을 바꿨어요.', 'ok');
  } catch (e) {
    handleApiError(e);
  }
}

async function removeFolder(f) {
  const ok = await confirm.ask({
    title: `'${f.name}' 폴더를 지울까요?`,
    message: '이 폴더 안에 담긴 찜 장소도 함께 지워져요.',
    okText: '삭제',
    danger: true,
  });
  if (!ok) return;
  try {
    await store.deleteFolder(f.folderId);
    if (activeFolderId.value === f.folderId) activeFolderId.value = 'ALL';
    toast.show('폴더를 지웠어요.');
  } catch (e) {
    handleApiError(e);
  }
}

function startMemo(it) {
  editingMemoId.value = it.bookmarkId;
  memoDraft.value = it.memo || '';
}

async function saveMemo(it) {
  try {
    await store.updateBookmark(it.bookmarkId, { memo: memoDraft.value.trim() });
    editingMemoId.value = null;
    toast.show('메모를 저장했어요.', 'ok');
  } catch (e) {
    handleApiError(e);
  }
}

async function moveFolder(it, folderId) {
  const target = Number(folderId);
  if (!target || target === it.folderId) return;
  try {
    await store.updateBookmark(it.bookmarkId, { folderId: target });
    toast.show('다른 폴더로 옮겼어요.', 'ok');
  } catch (e) {
    handleApiError(e);
  }
}

async function removeItem(it) {
  const ok = await confirm.ask({
    title: '찜에서 뺄까요?',
    message: `“${it.title}”을(를) 내 찜에서 빼요.`,
    okText: '빼기',
    danger: true,
  });
  if (!ok) return;
  try {
    await store.removeBookmark(it.bookmarkId);
    toast.show('찜을 뺐어요.');
  } catch (e) {
    handleApiError(e);
  }
}

function addToPlan(it) {
  if (it.targetType === 'ATTRACTION' && it.attractionNo) {
    picker.show(it.attractionNo);
  } else if (it.targetType === 'HOTPLACE' && it.hotplaceId) {
    picker.showHotplace({ hotplaceId: it.hotplaceId, title: it.title });
  } else {
    router.push('/plans/new');
    toast.show('계획 편집기 검색의 [🔖 내 찜] 탭에서 바로 담을 수 있어요.');
  }
}
</script>

<template>
  <main id="bookmarks" class="wrap bm-page">
    <div class="page-head">
      <div>
        <h1 class="title"><span class="hand">가고 싶은 곳 모아 두기</span>내 찜 폴더</h1>
      </div>
      <MascotStroll page="bookmarks" :lines="['찜한 곳 언제 가?', '멍! 내가 지키고 있어', '여기부터 가 볼까?']" />
      <RouterLink class="btn btn-coral" to="/plans/new">🧳 새 계획 짜기</RouterLink>
    </div>

    <div class="bm-layout">
      <aside class="bm-side panel" aria-label="찜 폴더 목록">
        <div class="panel-head"><h3>폴더</h3><span class="muted">{{ store.folders.length }}개</span></div>
        <ul class="folder-list">
          <li>
            <button type="button" class="fbtn" :class="{ on: activeFolderId === 'ALL' }" @click="activeFolderId = 'ALL'">
              <span>전체 찜</span><small>{{ store.items.length }}</small>
            </button>
          </li>
          <li v-for="f in store.folders" :key="f.folderId" class="fitem">
            <form v-if="renamingId === f.folderId" class="rename-row" @submit.prevent="saveRename(f)">
              <input :id="`rename-f-${f.folderId}`" :name="`rename-f-${f.folderId}`" v-model="renameDraft" class="input" maxlength="40" aria-label="폴더 이름">
              <button class="btn btn-sm btn-coral" type="submit">저장</button>
              <button class="btn btn-sm btn-ghost" type="button" @click="renamingId = null">취소</button>
            </form>
            <template v-else>
              <button type="button" class="fbtn" :class="{ on: activeFolderId === f.folderId }" @click="activeFolderId = f.folderId">
                <span>{{ f.isDefault ? '⭐ ' : '📁 ' }}{{ f.name }}</span>
                <small>{{ f.itemCount ?? 0 }}</small>
              </button>
              <div class="f-acts">
                <button type="button" class="icon-btn" title="이름 바꾸기" aria-label="폴더 이름 바꾸기" @click="startRename(f)">✏️</button>
                <button v-if="!f.isDefault" type="button" class="icon-btn" title="폴더 삭제" aria-label="폴더 삭제" @click="removeFolder(f)">🗑️</button>
              </div>
            </template>
          </li>
        </ul>

        <form class="add-folder" @submit.prevent="createFolder">
          <input id="new-bookmark-folder" name="new-bookmark-folder" v-model="newFolderName" class="input" maxlength="40"
                 placeholder="새 폴더 이름" aria-label="새 찜 폴더 이름">
          <button class="btn btn-sm btn-yellow" type="submit" :disabled="creating || !newFolderName.trim()">추가</button>
        </form>
      </aside>

      <section class="bm-main">
        <div class="bm-tools">
          <div class="stickers" role="group" aria-label="장소 유형 필터">
            <button type="button" class="sticker" :class="{ on: activeType === 'ALL' }" @click="activeType = 'ALL'">전체</button>
            <button type="button" class="sticker" :class="{ on: activeType === 'ATTRACTION' }" @click="activeType = 'ATTRACTION'">관광지</button>
            <button type="button" class="sticker" :class="{ on: activeType === 'HOTPLACE' }" @click="activeType = 'HOTPLACE'">핫플</button>
            <button type="button" class="sticker" :class="{ on: activeType === 'KAKAO' }" @click="activeType = 'KAKAO'">카카오</button>
          </div>
          <input id="bm-filter-q" name="bm-filter-q" v-model="keyword" type="search" class="input bm-search"
                 placeholder="찜한 장소·주소·메모 검색" aria-label="찜한 장소 검색">
        </div>

        <p v-if="store.loading && !store.loaded" class="muted">불러오는 중…</p>
        <EmptyBox v-else-if="!filtered.length" em="🔖" title="아직 담아 둔 장소가 없어요"
                  desc="관광지나 핫플레이스에서 찜 버튼을 눌러 폴더에 모아 두면, 계획 편집기에서 바로 불러올 수 있어요.">
          <RouterLink class="btn btn-coral" to="/attractions">여행지 둘러보기</RouterLink>
        </EmptyBox>
        <div v-else class="bm-grid">
          <article v-for="it in filtered" :key="it.bookmarkId" class="bm-card">
            <div class="bm-pic">
              <img v-if="it.image" :src="it.image" :alt="it.title" loading="lazy" width="96" height="96">
              <span v-else aria-hidden="true">{{ it.targetType === 'HOTPLACE' ? '📷' : it.placeKind === 'HOTEL' ? '🏨' : '🏞️' }}</span>
            </div>
            <div class="bm-body">
              <div class="bm-tags">
                <span class="badge-type">{{ typeLabel(it.targetType) }}</span>
                <span class="badge-folder">{{ it.folderName }}</span>
              </div>
              <b class="bm-ttl">
                <RouterLink v-if="it.targetType === 'ATTRACTION' && it.attractionNo" :to="`/attractions/${it.attractionNo}`">{{ it.title }}</RouterLink>
                <RouterLink v-else-if="it.targetType === 'HOTPLACE' && it.hotplaceId" :to="`/hotplaces/${it.hotplaceId}`">{{ it.title }}</RouterLink>
                <a v-else-if="it.lat && it.lng" :href="`https://map.kakao.com/link/map/${encodeURIComponent(it.title)},${it.lat},${it.lng}`" target="_blank" rel="noopener noreferrer">{{ it.title }} ↗</a>
                <template v-else>{{ it.title }}</template>
              </b>
              <p v-if="it.addr" class="muted bm-addr">{{ it.addr }}</p>
              <form v-if="editingMemoId === it.bookmarkId" class="memo-form" @submit.prevent="saveMemo(it)">
                <input :name="`bm-memo-${it.bookmarkId}`" v-model="memoDraft" class="input" maxlength="100" placeholder="메모 입력 (비우면 삭제)" aria-label="찜 메모">
                <button class="btn btn-sm btn-coral" type="submit">저장</button>
                <button class="btn btn-sm btn-ghost" type="button" @click="editingMemoId = null">취소</button>
              </form>
              <p v-else-if="it.memo" class="bm-memo">“{{ it.memo }}”</p>
            </div>
            <div class="bm-acts">
              <button class="btn btn-sm btn-yellow" type="button" @click="addToPlan(it)">🧳 계획에 담기</button>
              <select v-if="store.folders.length > 1" :aria-label="`${it.title} 폴더 옮기기`" class="select bm-move"
                      :value="it.folderId" @change="moveFolder(it, $event.target.value)">
                <option v-for="f in store.folders" :key="f.folderId" :value="f.folderId">{{ f.name }}</option>
              </select>
              <button class="btn btn-sm btn-ghost" type="button" @click="startMemo(it)">{{ it.memo ? '메모 수정' : '+ 메모' }}</button>
              <button class="btn btn-sm btn-ghost" type="button" @click="removeItem(it)">빼기</button>
            </div>
          </article>
        </div>
      </section>
    </div>
  </main>
</template>

<style scoped>
.bm-page { padding-bottom: 60px; }
.bm-layout { display: grid; grid-template-columns: 260px minmax(0, 1fr); gap: 20px; align-items: start; }
.bm-side { display: grid; gap: 12px; }
.folder-list { list-style: none; margin: 0; padding: 0; display: grid; gap: 6px; }
.fitem { display: flex; align-items: center; gap: 4px; }
.fbtn { flex: 1; min-width: 0; display: flex; justify-content: space-between; align-items: center; gap: 6px; padding: 8px 10px; border: 1.5px solid var(--line); border-radius: var(--r); background: var(--paper); cursor: pointer; font-weight: 700; text-align: left; }
.fbtn span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.fbtn.on { background: var(--mustard-s); border-color: var(--ink); }
.f-acts { display: inline-flex; gap: 2px; flex: none; }
.icon-btn { border: 0; background: none; cursor: pointer; padding: 4px; font-size: 13px; border-radius: 6px; }
.icon-btn:hover { background: var(--cream); }
.rename-row { display: flex; gap: 4px; width: 100%; }
.rename-row .input { height: 34px; flex: 1; min-width: 0; }
.add-folder { display: flex; gap: 6px; }
.add-folder .input { height: 36px; flex: 1; min-width: 0; }
.bm-main { display: grid; gap: 14px; }
.bm-tools { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.bm-search { width: 240px; max-width: 100%; height: 38px; }
.bm-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 14px; }
.bm-card { display: grid; grid-template-columns: 88px minmax(0, 1fr); grid-template-areas: 'pic body' 'acts acts'; gap: 10px; background: var(--white); border: var(--bd); border-radius: var(--r-lg); padding: 12px; box-shadow: var(--sh-sm); }
.bm-pic { grid-area: pic; width: 88px; height: 88px; border-radius: 10px; overflow: hidden; background: var(--cream); display: grid; place-items: center; font-size: 30px; }
.bm-pic img { width: 100%; height: 100%; object-fit: cover; }
.bm-body { grid-area: body; display: grid; gap: 3px; align-content: start; min-width: 0; }
.bm-tags { display: flex; gap: 4px; flex-wrap: wrap; }
.badge-type, .badge-folder { font-size: 11px; font-weight: 700; padding: 1px 7px; border-radius: 999px; border: 1px solid var(--line); background: var(--cream); }
.badge-folder { background: var(--mustard-s); }
.bm-ttl { font-size: 15px; overflow-wrap: anywhere; }
.bm-ttl a:hover { text-decoration: underline; }
.bm-addr { font-size: 12.5px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bm-memo { font-size: 13px; color: var(--text); }
.memo-form { display: flex; gap: 4px; flex-wrap: wrap; margin-top: 4px; }
.memo-form .input { flex: 1; height: 32px; min-width: 120px; }
.bm-acts { grid-area: acts; display: flex; gap: 6px; flex-wrap: wrap; align-items: center; padding-top: 6px; border-top: 1px dashed var(--line); }
.bm-move { height: 30px; width: auto; max-width: 120px; padding: 0 6px; }
@media (max-width: 820px) {
  .bm-layout { grid-template-columns: 1fr; }
}
</style>
