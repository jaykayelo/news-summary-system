<template>
  <div class="shell">
    <nav class="jk-nav">
      <div class="jk-container jk-nav__inner">
        <router-link class="jk-nav__brand" to="/welcome">
          <span class="brand-mark" aria-hidden="true">摘</span>新闻摘要系统
        </router-link>
        <div class="nav-links">
          <router-link v-for="l in links" :key="l.to" class="jk-nav__link" :to="l.to"
                       :aria-current="isActive(l.to) ? 'page' : undefined">{{ l.label }}</router-link>
          <router-link v-if="isAdmin" class="jk-nav__link" to="/admin">管理后台</router-link>
          <span class="nav-sep" aria-hidden="true"></span>
          <span class="nav-user jk-eyebrow" :title="username">{{ nickname }}</span>
          <button type="button" class="jk-nav__link nav-logout" @click="logout">退出</button>
        </div>
      </div>
    </nav>
    <main class="jk-container shell-main">
      <header v-if="title" class="page-head motion-fade-rise">
        <p v-if="eyebrow" class="jk-eyebrow">{{ eyebrow }}</p>
        <h1>{{ title }}</h1>
        <p v-if="lead" class="page-lead">{{ lead }}</p>
        <div v-if="$slots.actions" class="page-actions"><slot name="actions" /></div>
      </header>
      <slot />
    </main>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox, ElMessage } from 'element-plus'
import { clearSession, getRole } from '../utils/auth'

defineProps({ title: String, eyebrow: String, lead: String })

const route = useRoute()
const router = useRouter()
const links = [
  { to: '/welcome', label: '概览' },
  { to: '/home', label: '生成摘要' },
  { to: '/history', label: '历史记录' },
  { to: '/profile', label: '个人中心' }
]
const isActive = to => route.path === to || (to === '/home' && route.path === '/summary')
const isAdmin = computed(() => getRole() === 'admin')
const username = computed(() => localStorage.getItem('user_name') || '')
const nickname = computed(() => localStorage.getItem('user_nickname') || username.value)

const logout = () => {
  ElMessageBox.confirm('确定退出登录吗？', '退出', { confirmButtonText: '退出', cancelButtonText: '取消', type: 'warning' })
    .then(() => {
      clearSession()
      router.replace('/login')
      ElMessage.success('已退出登录')
    })
    .catch(() => {})
}
</script>

<style scoped>
.shell { min-height: 100vh; background: var(--bg); }
.jk-nav__brand { display: inline-flex; align-items: center; gap: var(--space-2); }
.brand-mark { display: inline-grid; place-items: center; width: 1.75rem; height: 1.75rem; border-radius: var(--radius-sm);
              background: var(--accent); color: var(--on-accent); font-size: var(--text-sm); }
.nav-links { display: flex; align-items: center; gap: var(--space-1); flex-wrap: wrap; justify-content: flex-end; }
.nav-sep { width: 1px; height: 1.25rem; background: var(--border); margin: 0 var(--space-2); }
.nav-user { max-width: 9rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; text-transform: none; }
.nav-logout { border: 0; background: transparent; cursor: pointer; font: inherit; font-size: var(--text-sm); }
.nav-logout:hover { color: var(--danger-text); background: var(--danger-soft); }
.shell-main { padding-block: var(--space-7) var(--space-9); }
.page-head { display: grid; gap: var(--space-2); margin-bottom: var(--space-6); }
.page-head h1 { font-size: var(--text-3xl); }
.page-lead { margin: 0; color: var(--text-muted); max-width: var(--reading); }
.page-actions { display: flex; gap: var(--space-3); flex-wrap: wrap; margin-top: var(--space-2); }
@media (max-width: 720px) {
  .jk-nav { height: auto; padding-block: var(--space-2); }
  .jk-nav__inner { flex-direction: column; align-items: flex-start; gap: var(--space-2); }
  .nav-user, .nav-sep { display: none; }
}
</style>
