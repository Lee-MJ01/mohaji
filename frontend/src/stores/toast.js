import { defineStore } from 'pinia';

let seq = 0;

export const useToastStore = defineStore('toast', {
  state: () => ({ items: [] }),
  actions: {
    /** type : '' | 'ok' | 'err' — 2.6초 뒤 자동으로 사라진다 */
    show(message, type = '') {
      const id = ++seq;
      this.items.push({ id, message, type });
      setTimeout(() => { this.items = this.items.filter((t) => t.id !== id); }, 2600);
    },
  },
});
