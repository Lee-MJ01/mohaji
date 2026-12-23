import { createApp } from 'vue';
import { createPinia } from 'pinia';
import App from './App.vue';
import router, { safeRedirect } from './router';

import 'leaflet/dist/leaflet.css';
import './assets/css/tokens.css';
import './assets/css/app.css';
import './assets/css/home.css';
import { installStaleChunkReload } from './router/staleChunk';
import { useToastStore } from './stores/toast';
import { registerServiceWorker } from './utils/pwa';
import { installAuthSync } from './stores/auth';
import { applyMascotRest } from './composables/useMascotMotion';

applyMascotRest();
const pinia = createPinia();
installStaleChunkReload(router, { notify: (message) => useToastStore(pinia).show(message, 'err') });
createApp(App).use(pinia).use(router).mount('#app');
installAuthSync(pinia, router, { safeRedirect });
registerServiceWorker();
