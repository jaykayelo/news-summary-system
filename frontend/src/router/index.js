import { createRouter, createWebHistory } from 'vue-router'
import Home from '../views/Home.vue'
import SummaryCore from '../views/SummaryCore.vue'
import HistoryRecords from '../views/HistoryRecords.vue' // 引入历史记录组件
import Login from '../views/Login.vue' // 引入登录组件
import Register from '../views/Register.vue' // 🌟 引入注册组件
import Profile from '../views/Profile.vue' // 🌟 引入个人中心组件
import Admin from '../views/Admin.vue' // 🌟 引入管理员页面组件
import Welcome from '../views/Welcome.vue' // 🌟 引入欢迎页面组件

const routes = [
  // 网站一打开，直接跳转到登录页
  { path: '/', redirect: '/login' }, // 🌟 核心修改：根路径重定向到登录页
  { path: '/login', component: Login },
  { path: '/register', component: Register }, // 🌟 注册路由
  { path: '/welcome', component: Welcome },   // 🌟 欢迎页路由（登录后跳转）
  { path: '/home', component: Home },         // 🌟 首页路由
  { path: '/summary', component: SummaryCore },
  { path: '/history', component: HistoryRecords },
  { path: '/profile', component: Profile },   // 🌟 个人中心路由
  { path: '/admin', component: Admin }        // 🌟 管理员后台路由
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 🌟 全局路由守卫：检查登录状态
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token')

  // 登录页、注册页、欢迎页允许未登录访问
  if (to.path === '/login' || to.path === '/register' || to.path === '/welcome') {
    next()
    return
  }

  // 其他页面需要登录才能访问
  if (!token) {
    // 未登录，跳转到登录页
    next('/login')
  } else {
    // 已登录，放行
    next()
  }
})

export default router

