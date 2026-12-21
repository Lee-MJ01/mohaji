import { createApp } from 'vue';
import { createPinia } from 'pinia';
import App from './App.vue';
import router, { safeRedirect } from './router';
import { installAdminAuthSync } from './stores/adminAuth';

import 'leaflet/dist/leaflet.css';
import '@/assets/css/tokens.css';
import '@/assets/css/app.css';
import './assets/admin.css';

const pinia = createPinia();
createApp(App).use(pinia).use(router).mount('#app');
installAdminAuthSync(pinia, router, { safeRedirect });
