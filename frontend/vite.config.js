import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 8089,
    // 🌟 核心伪装术：把所有发给 /api 的请求，悄悄转发给 8080 端口
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
        // 注意：千万不要加 rewrite！让它原汁原味地把 /api 传过去
      },
      '/auth': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      '/fetch': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
      // 注意：不要加 /admin 的代理！它由 Vue Router 处理，不是后端接口
    }
  }
})
