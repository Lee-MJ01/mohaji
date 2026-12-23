import { createApp } from 'vue';
import { createPinia } from 'pinia';
import App from './App.vue';
import router, { safeRedirect } from './router';
import { installStaleChunkReload } from '@/router/staleChunk';
import { useToastStore } from '@/stores/toast';
import { installAdminAuthSync } from './stores/adminAuth';

import 'leaflet/dist/leaflet.css';
import '@/assets/css/tokens.css';
import '@/assets/css/app.css';
import './assets/admin.css';

// 관리자 화면에는 쉬게 하기 버튼이 없어 뭉치를 움직이지 않는다
document.documentElement.dataset.mascotRest = '1';
const pinia = createPinia();
installStaleChunkReload(router, { notify: (message) => useToastStore(pinia).show(message, 'err') });
createApp(App).use(pinia).use(router).mount('#app');
installAdminAuthSync(pinia, router, { safeRedirect });
