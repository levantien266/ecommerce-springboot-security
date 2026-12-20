import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import path from 'path';

export default defineConfig({
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  plugins: [react()],
  server: {
    proxy: {
      '/thietbi247/api': {
        target: process.env.API_PROXY_TARGET || 'http://127.0.0.1:8081',
      },
    },
  },
});
