import { defineStore } from 'pinia';
import { plansApi } from '@/api/plans';
import { useToastStore } from '@/stores/toast';
import { handleApiError, requireLogin } from '@/utils/apiError';

/** "여행 계획에 담기" 모달 상태 (관광지 목록·상세·메인 공통) */
export const usePlanPickerStore = defineStore('planPicker', {
  state: () => ({ open: false, attractionNo: null, plans: [] }),
  actions: {
    /** 내 계획 목록을 불러와 모달을 연다. 비로그인(401)이면 로그인 화면으로 */
    async show(attractionNo) {
      if (!requireLogin('계획에 담으려면 로그인이 필요해요. 로그인 화면으로 이동할게요.')) return; // 비로그인은 서버를 부르지 않는다
      try {
        this.plans = await plansApi.mine();
        this.attractionNo = attractionNo;
        this.open = true;
      } catch (e) {
        handleApiError(e);
      }
    },
    close() { this.open = false; },
    async pick(planId) {
      try {
        await plansApi.addItem(planId, Number(this.attractionNo));
        useToastStore().show('여행 계획에 담았어요', 'ok');
        this.close();
      } catch (e) {
        handleApiError(e);
      }
    },
  },
});
