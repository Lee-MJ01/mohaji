<script setup>
/* 찜: 장소를 검색해서 방에 담고, 👍로 의견을 모은다. 찜은 방 멤버 누구나 뺄 수 있다 */
import { computed, inject, ref } from 'vue';
import { roomsApi } from '@/api/rooms';
import { attractionsApi } from '@/api/attractions';
import { useRoomStore } from '@/stores/room';
import { useToastStore } from '@/stores/toast';
import { useConfirmStore } from '@/stores/confirm';

const room = useRoomStore();
const toast = useToastStore();
const confirm = useConfirmStore();
const { flashes } = inject('roomFlash', { flashes: {} });

const roomId = computed(() => room.snapshot.room.roomId);
const wishes = computed(() => room.snapshot.wishes);
const wished = computed(() => new Set(wishes.value.map((w) => w.attractionNo)));

// ---------- 장소 검색 ----------
const keyword = ref('');
const results = ref([]);
const brokenImages = ref(new Set());
const searched = ref(false);
const searching = ref(false);
const memoFor = ref(null); // 메모를 쓰는 중인 장소 번호
const memo = ref('');
const adding = ref(false);

async function search() {
  const q = keyword.value.trim();
  if (!q) return;
  searching.value = true;
  try {
    const res = await attractionsApi.list({ keyword: q, size: 10 });
    results.value = res.items ?? [];
    searched.value = true;
    memoFor.value = null;
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    searching.value = false;
  }
}

function startAdd(a) {
  memoFor.value = a.no;
  memo.value = '';
}

async function add(a) {
  if (adding.value) return;
  adding.value = true;
  try {
    const wish = await roomsApi.addWish(roomId.value, a.no, memo.value.trim() || undefined);
    room.applyEvent({ type: 'WISH_ADDED', roomId: roomId.value, payload: { wish: { ...wish, likedByMe: false } } });
    toast.show('찜에 담았어요', 'ok');
    memoFor.value = null;
  } catch (e) {
    toast.show(e.message, 'err');
  } finally {
    adding.value = false;
  }
}

// ---------- 찜 카드 ----------
async function toggleLike(w) {
  try {
    const res = await (w.likedByMe ? roomsApi.unlike(roomId.value, w.wishId) : roomsApi.like(roomId.value, w.wishId));
    room.applyEvent({
      type: 'WISH_LIKED', roomId: roomId.value,
      payload: { wishId: w.wishId, likeCount: res.likeCount, userId: room.myId, liked: res.likedByMe },
    });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}

async function remove(w) {
  const ok = await confirm.ask({
    title: '찜에서 뺄까요?', message: `“${w.title}”을(를) 이 방의 찜에서 빼요. 다른 멤버 화면에서도 사라져요.`, okText: '빼기', danger: true,
  });
  if (!ok) return;
  try {
    await roomsApi.removeWish(roomId.value, w.wishId);
    room.applyEvent({ type: 'WISH_REMOVED', roomId: roomId.value, payload: { wishId: w.wishId } });
  } catch (e) {
    toast.show(e.message, 'err');
  }
}
</script>

<template>
  <div class="wb">
    <section class="box">
      <h3>장소 찾기</h3>
      <form class="searchbar" @submit.prevent="search">
        <input v-model="keyword" type="search" placeholder="가고 싶은 장소 이름으로 검색해요" maxlength="50" aria-label="장소 이름">
        <button class="btn btn-sm btn-coral" type="submit" :disabled="searching || !keyword.trim()">{{ searching ? '찾는 중…' : '검색' }}</button>
      </form>
      <p v-if="searched && !results.length" class="muted">검색 결과가 없어요. 다른 이름으로 찾아보세요.</p>
      <ul v-if="results.length" class="results">
        <li v-for="a in results" :key="a.no">
          <img v-if="a.firstImage1 && !brokenImages.has(a.firstImage1)" :src="a.firstImage1" alt=""
               loading="lazy" width="56" height="56" @error="brokenImages.add(a.firstImage1)">
          <span v-else-if="a.firstImage1" class="ph noimg" style="font-size:11px">NO IMAGE</span>
          <span v-else class="ph" aria-hidden="true">🏞️</span>
          <div class="info">
            <b>{{ a.title }}</b>
            <span class="muted">{{ a.addr1 }}</span>
            <form v-if="memoFor === a.no" class="memo-row" @submit.prevent="add(a)">
              <input v-model="memo" class="input" maxlength="100" placeholder="메모 (선택)" aria-label="메모" autofocus>
              <button class="btn btn-sm btn-coral" type="submit" :disabled="adding">담기</button>
              <button class="btn btn-sm btn-ghost" type="button" @click="memoFor = null">취소</button>
            </form>
          </div>
          <button v-if="wished.has(a.no)" class="btn btn-sm" type="button" disabled>담았어요</button>
          <button v-else-if="memoFor !== a.no" class="btn btn-sm btn-yellow" type="button" @click="startAdd(a)">찜</button>
        </li>
      </ul>
    </section>

    <section class="box">
      <div class="head">
        <h3>우리가 찜한 곳 <span class="muted">{{ wishes.length }}곳</span></h3>
        <span v-if="flashes.wishes" class="rm-who">{{ flashes.wishes }}</span>
      </div>
      <p v-if="!wishes.length" class="muted">아직 찜한 곳이 없어요. 위에서 장소를 찾아 담아 보세요.</p>
      <div class="cards">
        <article v-for="w in wishes" :key="w.wishId" class="wish" :class="{ 'rm-flash': flashes['wish:' + w.wishId] }">
          <div class="pic">
            <img v-if="w.firstImage1 && !brokenImages.has(w.firstImage1)" :src="w.firstImage1" alt=""
                 loading="lazy" width="84" height="84" @error="brokenImages.add(w.firstImage1)">
            <span v-else-if="w.firstImage1" class="noimg" style="font-size:12px">NO IMAGE</span>
            <span v-else aria-hidden="true">🏞️</span>
          </div>
          <div class="body">
            <b class="ttl"><RouterLink :to="`/attractions/${w.attractionNo}`">{{ w.title }}</RouterLink></b>
            <span class="muted addr">{{ w.addr1 }}</span>
            <p v-if="w.memo" class="memo">“{{ w.memo }}”</p>
            <p class="by muted">{{ w.addedByName || '탈퇴한 회원' }}님이 담았어요</p>
            <span v-if="flashes['wish:' + w.wishId]" class="rm-who">{{ flashes['wish:' + w.wishId] }}</span>
          </div>
          <div class="acts">
            <button
              class="like" :class="{ on: w.likedByMe }" type="button" :aria-pressed="w.likedByMe"
              :aria-label="`좋아요 ${w.likeCount}개`" @click="toggleLike(w)"
            >👍 {{ w.likeCount }}</button>
            <button class="btn btn-sm btn-ghost" type="button" @click="remove(w)">빼기</button>
          </div>
        </article>
      </div>
    </section>
  </div>
</template>

<style scoped>
.wb { display: grid; gap: 16px; }
.box { background: var(--white); border: var(--bd); border-radius: var(--r-lg); padding: 14px 16px; display: grid; gap: 10px; box-shadow: var(--sh-sm); }
.box h3 { font-size: 16px; }
.head { display: flex; align-items: center; gap: 10px; }
.searchbar { box-shadow: none; padding: 4px; }
.results { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
.results li { display: flex; gap: 10px; align-items: center; padding: 8px; border: 1.5px solid var(--line); border-radius: 12px; }
.results img, .results .ph { width: 56px; height: 56px; border-radius: 10px; object-fit: cover; flex: none; background: var(--cream); display: grid; place-items: center; font-size: 24px; }
.info { flex: 1; min-width: 0; display: grid; gap: 2px; }
.info b, .info .muted { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 14px; }
.memo-row { display: flex; gap: 6px; margin-top: 4px; flex-wrap: wrap; }
.memo-row .input { height: 34px; flex: 1; min-width: 140px; }
.cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(270px, 1fr)); gap: 14px; }
.wish { display: grid; grid-template-columns: 84px 1fr; grid-template-areas: 'pic body' 'acts acts'; gap: 10px; border: var(--bd); border-radius: var(--r); padding: 10px; background: var(--paper); }
.pic { grid-area: pic; width: 84px; height: 84px; border-radius: 10px; overflow: hidden; background: var(--cream); display: grid; place-items: center; font-size: 30px; }
.pic img { width: 100%; height: 100%; object-fit: cover; }
.body { grid-area: body; display: grid; gap: 2px; align-content: start; min-width: 0; }
.ttl { overflow-wrap: anywhere; }
.ttl a:hover { text-decoration: underline; }
.addr { font-size: 12px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.memo { font-size: 13px; color: var(--text); overflow-wrap: anywhere; }
.by { font-size: 12px; }
.acts { grid-area: acts; display: flex; justify-content: space-between; align-items: center; }
.like { border: var(--bd); border-radius: 999px; background: var(--white); padding: 3px 14px; font-weight: 800; cursor: pointer; }
.like.on { background: var(--mustard); }
</style>
