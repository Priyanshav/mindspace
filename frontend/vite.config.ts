import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'node:path';

/**
 * Vite configuration.
 *
 * The only non-obvious part is the dev proxy. In development the app runs on
 * port 5173 and the API on 8080, which are different origins, so a browser
 * would treat every API call as cross-origin: preflight requests, CORS headers
 * to maintain, and cookies that behave differently from production.
 *
 * Proxying /api through the dev server instead means the browser only ever
 * sees one origin, in development and in production alike. That removes CORS
 * from the picture rather than configuring it.
 */
export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: { '@': path.resolve(__dirname, './src') },
  },
  server: {
    host: true,
    port: 5173,
    proxy: {
      '/api': {
        target: process.env.VITE_API_TARGET ?? 'http://localhost:8080',
        changeOrigin: true,
      },
      // The backend serves locally-stored uploads from here when object
      // storage is not configured. Same reasoning as above.
      '/health': { target: process.env.VITE_API_TARGET ?? 'http://localhost:8080' },
    },
  },
  build: {
    outDir: 'dist',
    sourcemap: true,
  },
});
