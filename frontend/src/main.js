import { createApp } from 'vue';
import { createPinia } from 'pinia';
import App from './App.vue';
import router, { safeRedirect } from './router';

import 'leaflet/dist/leaflet.css';
import './assets/css/tokens.css';
import './assets/css/app.css';
import './assets/css/home.css';
import { registerServiceWorker } from './utils/pwa';
import { installAuthSync } from './stores/auth';
import { applyMascotRest } from './composables/useMascotMotion';

applyMascotRest();
const pinia = createPinia();
createApp(App).use(pinia).use(router).mount('#app');
installAuthSync(pinia, router, { safeRedirect });
registerServiceWorker();
