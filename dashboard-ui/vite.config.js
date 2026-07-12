import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Dev mode: `npm run dev` here + dashboard jar on :8080
    proxy: { '/api': 'http://localhost:8080' },
  },
  build: {
    // Production build lands inside the Spring Boot dashboard's static
    // resources, so `mvn package` bundles the UI into the jar.
    outDir: '../dashboard/src/main/resources/static',
    emptyOutDir: true,
  },
});
