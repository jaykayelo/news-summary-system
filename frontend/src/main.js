import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import ElementPlus from 'element-plus'          // 🌟 新增：引入 Element Plus 组件逻辑
import 'element-plus/dist/index.css'

const app = createApp(App)
app.use(router)
app.use(ElementPlus)                           // 🌟 新增：告诉 Vue 全局使用 Element Plus
app.mount('#app')
