<script setup>
import { usePlanPickerStore } from '@/stores/planPicker';
import { fmtShort } from '@/utils/format';

const picker = usePlanPickerStore();
</script>

<template>
  <div v-if="picker.open" class="modal-backdrop" @click.self="picker.close()">
    <div class="modal" role="dialog" aria-modal="true" aria-labelledby="picker-title">
      <h3 id="picker-title">어느 계획에 담을까요?</h3>
      <p>마지막 날 끝에 추가돼요.</p>
      <div class="list-pick">
        <button v-for="p in picker.plans" :key="p.planId" type="button" @click="picker.pick(p.planId)">
          {{ p.title }} · {{ fmtShort(p.startDate) }}
        </button>
        <p v-if="!picker.plans.length" class="muted">아직 계획이 없어요.</p>
      </div>
      <div class="form-actions">
        <button type="button" class="btn btn-ghost" @click="picker.close()">취소</button>
        <RouterLink class="btn btn-coral"
                    :to="picker.hotplace ? { path: '/plans/new', query: { addHotplace: picker.hotplace.hotplaceId } } : { path: '/plans/new', query: { add: picker.attractionNo } }"
                    @click="picker.close()">+ 새 계획 만들기</RouterLink>
      </div>
    </div>
  </div>
</template>
