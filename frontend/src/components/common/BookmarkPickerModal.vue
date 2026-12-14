<script setup>
/* 개인 찜 폴더 선택 모달 (F7) — 관광지·핫플·카카오 장소를 원하는 폴더에 담는다 */
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import { useBookmarksStore } from '@/stores/bookmarks';
import { useRouter } from 'vue-router';
import { useToastStore } from '@/stores/toast';
import { handleApiError } from '@/utils/apiError';

const store = useBookmarksStore();
const toast = useToastStore();
const router = useRouter();

const selectedFolderId = ref(null);
const memo = ref('');
const newFolderName = ref('');
const creatingFolder = ref(false);
const saving = ref(false);

const existingByFolder = computed(() => {
  const map = new Map();
  if (!store.pickerTarget) return map;
  for (const it of store.findMatching(store.pickerTarget)) {
    map.set(it.folderId, it);
  }
  return map;
});

watch(() => store.pickerOpen, (open) => {
  if (open) {
    selectedFolderId.value = store.defaultFolder?.folderId ?? null;
    memo.value = '';
    newFolderName.value = '';
    window.addEventListener('keydown', onKey);
  } else {
    window.removeEventListener('keydown', onKey);
  }
});

onBeforeUnmount(() => window.removeEventListener('keydown', onKey));

function onKey(e) {
  if (e.key === 'Escape') store.closePicker();
}

async function addFolder() {
  const name = newFolderName.value.trim();
  if (!name || creatingFolder.value) return;
  creatingFolder.value = true;
  try {
    const f = await store.createFolder(name);
    selectedFolderId.value = f.folderId;
    newFolderName.value = '';
    toast.show(`'${f.name}' 폴더를 만들었어요.`, 'ok');
  } catch (e) {
    handleApiError(e);
  } finally {
    creatingFolder.value = false;
  }
}

async function save() {
  if (!store.pickerTarget || saving.value) return;
  const folderId = selectedFolderId.value;
  if (folderId && existingByFolder.value.has(folderId)) {
    toast.show('이미 이 폴더에 담아 둔 장소예요.');
    return;
  }
  saving.value = true;
  try {
    await store.addBookmark({
      ...store.pickerTarget,
      folderId,
      memo: memo.value.trim() || null,
    });
    const folder = store.folders.find((f) => f.folderId === folderId) ?? store.defaultFolder;
    toast.show(folder ? `'${folder.name}' 폴더에 담았어요.` : '찜 폴더에 담았어요.', 'ok',
      { label: '폴더 열기', run: () => router.push({ path: '/bookmarks', query: folder ? { folder: String(folder.folderId) } : {} }) });
    store.closePicker();
  } catch (e) {
    handleApiError(e);
  } finally {
    saving.value = false;
  }
}

async function removeFromFolder(folderId) {
  const item = existingByFolder.value.get(folderId);
  if (!item) return;
  try {
    await store.removeBookmark(item.bookmarkId);
    toast.show('이 폴더에서 찜을 뺐어요.');
  } catch (e) {
    handleApiError(e);
  }
}
</script>

<template>
  <div v-if="store.pickerOpen && store.pickerTarget" class="modal-backdrop" @click.self="store.closePicker()">
    <div class="modal bm-modal" role="dialog" aria-modal="true" aria-labelledby="bm-picker-title">
      <h3 id="bm-picker-title">어느 찜 폴더에 담을까요?</h3>
      <p class="muted bm-sub">{{ store.pickerTarget.title || store.pickerTarget.placeName }}</p>

      <div class="bm-folders" role="radiogroup" aria-label="찜 폴더 선택">
        <div v-for="f in store.folders" :key="f.folderId" class="bm-frow">
          <label class="bm-radio">
            <input :id="`bm-folder-${f.folderId}`" name="bm-folder" type="radio"
                   :value="f.folderId" v-model="selectedFolderId">
            <span>{{ f.name }} <small class="muted">({{ f.itemCount ?? 0 }})</small></span>
          </label>
          <button v-if="existingByFolder.has(f.folderId)" type="button" class="btn btn-sm btn-ghost"
                  @click="removeFromFolder(f.folderId)">담김 · 빼기</button>
        </div>
      </div>

      <form class="bm-new-folder" @submit.prevent="addFolder">
        <input id="bm-new-folder-name" name="bm-new-folder-name" v-model="newFolderName" class="input"
               maxlength="40" placeholder="새 폴더 이름 (예: 부산 맛집)" aria-label="새 폴더 이름">
        <button class="btn btn-sm" type="submit" :disabled="creatingFolder || !newFolderName.trim()">+ 만들기</button>
      </form>

      <div class="bm-memo-field">
        <label for="bm-picker-memo">메모 (선택)</label>
        <input id="bm-picker-memo" name="bm-picker-memo" v-model="memo" class="input" maxlength="100" placeholder="기억해 둘 한 줄 메모">
      </div>

      <div class="form-actions">
        <RouterLink class="linkish" to="/bookmarks" style="margin-right:auto" @click="store.closePicker()">내 찜 폴더 보기</RouterLink>
        <button type="button" class="btn btn-ghost" @click="store.closePicker()">닫기</button>
        <button type="button" class="btn btn-coral" :disabled="saving" @click="save">
          {{ saving ? '담는 중…' : '폴더에 담기' }}
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.bm-modal { max-width: 440px; width: 100%; display: grid; gap: 12px; }
.bm-sub { font-size: 14px; margin-top: -6px; }
.bm-folders { display: grid; gap: 6px; max-height: 200px; overflow: auto; }
.bm-frow { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 6px 10px; border: 1.5px solid var(--line); border-radius: var(--r); background: var(--paper); }
.bm-radio { display: flex; align-items: center; gap: 8px; cursor: pointer; font-weight: 700; flex: 1; }
.bm-new-folder { display: flex; gap: 6px; }
.bm-new-folder .input { flex: 1; height: 36px; }
.bm-memo-field { display: grid; gap: 4px; }
.bm-memo-field label { font-size: 13px; font-weight: 700; }
</style>
