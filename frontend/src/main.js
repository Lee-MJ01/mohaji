import { createApp } from 'vue';
import { createPinia } from 'pinia';
import App from './App.vue';
import router from './router';

import 'leaflet/dist/leaflet.css';
import './assets/css/tokens.css';
import './assets/css/app.css';
import './assets/css/home.css';
import { registerServiceWorker } from './utils/pwa';

createApp(App).use(createPinia()).use(router).mount('#app');
registerServiceWorker();
