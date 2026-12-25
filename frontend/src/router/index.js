import { createRouter, createWebHistory } from 'vue-router'
import { getToken, getRole, resolveGuard, migrateRememberedUser } from '../utils/auth'

migrateRememberedUser()

// 页面按需加载，首屏只下载登录页
const routes = [
  { path: '/', redirect: '/welcome' },
  { path: '/login', component: () => import('../views/Login.vue') },
  { path: '/register', component: () => import('../views/Register.vue') },
  { path: '/welcome', component: () => import('../views/Welcome.vue') },
  { path: '/home', component: () => import('../views/Home.vue') },
  { path: '/summary', component: () => import('../views/SummaryCore.vue') },
  { path: '/history', component: () => import('../views/HistoryRecords.vue') },
  { path: '/profile', component: () => import('../views/Profile.vue') },
  { path: '/admin', component: () => import('../views/Admin.vue'), meta: { admin: true } },
  { path: '/:pathMatch(.*)*', redirect: '/welcome' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(to => resolveGuard(to, { token: getToken(), role: getRole() }))

export default router
