import { defineStore } from 'pinia';

let seq = 0;

export const useToastStore = defineStore('toast', {
  state: () => ({ items: [] }),
  actions: {
    /**
     * type : '' | 'ok' | 'err' — 2.6초 뒤 자동으로 사라진다.
     * action : { label, run } 을 주면 버튼이 붙고 6초 동안 남는다 (예 : 되돌리기)
     */
    show(message, type = '', action = null) {
      const id = ++seq;
      this.items.push({ id, message, type, action });
      setTimeout(() => this.dismiss(id), action?.ms ?? (action ? 6000 : 2600));
    },
    dismiss(id) { this.items = this.items.filter((t) => t.id !== id); },
    run(t) { this.dismiss(t.id); t.action?.run(); },
  },
});
