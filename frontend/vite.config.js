import { fileURLToPath, URL } from 'node:url';
import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';

/**
 * 개발 서버 전용 : /admin, /admin/... 요청을 admin.html 로 돌린다 (관리자 SPA 의 새로고침·직접 진입).
 * /admin.html 자체, 소스(/src)·Vite 내부(/@)·node_modules, 확장자가 있는 파일은 건드리지 않는다.
 * 운영에서는 Spring SpaForwardController 가 같은 일을 한다.
 */
function adminHtmlFallback() {
  return {
    name: 'admin-html-fallback',
    apply: 'serve',
    configureServer(server) {
      server.middlewares.use((req, _res, next) => {
        const path = (req.url || '').split('?')[0];
        const isAdminPath = path === '/admin' || path.startsWith('/admin/');
        const skip = path.startsWith('/src') || path.startsWith('/@') || path.startsWith('/node_modules') || /\.[a-z0-9]+$/i.test(path);
        if (isAdminPath && !skip) req.url = '/admin.html';
        next();
      });
    },
  };
}

export default defineConfig({
  plugins: [vue(), adminHtmlFallback()],
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/uploads': 'http://localhost:8080',
      '/sample': 'http://localhost:8080',
      '/ws': { target: 'ws://localhost:8080', ws: true },
    },
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    rollupOptions: {
      input: {
        index: fileURLToPath(new URL('./index.html', import.meta.url)),
        admin: fileURLToPath(new URL('./admin.html', import.meta.url)),
      },
    },
  },
  test: { environment: 'jsdom' },
});
