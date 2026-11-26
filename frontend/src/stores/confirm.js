import { defineStore } from 'pinia';

let resolver = null;

/** 확인 모달 : const ok = await confirm.ask({ title, message, okText, danger }) */
export const useConfirmStore = defineStore('confirm', {
  state: () => ({ open: false, title: '', message: '', okText: '확인', danger: false }),
  actions: {
    ask({ title, message, okText = '확인', danger = false }) {
      if (resolver) resolver(false);
      Object.assign(this, { open: true, title, message, okText, danger });
      return new Promise((resolve) => { resolver = resolve; });
    },
    answer(value) {
      this.open = false;
      if (resolver) resolver(value);
      resolver = null;
    },
  },
});
