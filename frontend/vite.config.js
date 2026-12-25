import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 8089,
    // 开发时把 /api 转发给 Spring Boot（context-path 就是 /api，不要 rewrite）
    proxy: {
      '/api': {
        target: process.env.API_TARGET || 'http://localhost:8080',
        changeOrigin: true
      }
    }
  },
  build: {
    chunkSizeWarningLimit: 1200
  },
  test: {
    environment: 'jsdom',
    include: ['tests/**/*.test.js']
  }
})
