<template>
  <router-view />
  <button type="button" class="theme-toggle" :title="dark ? '切换到亮色' : '切换到暗色'" :aria-label="dark ? '切换到亮色' : '切换到暗色'" @click="toggle">
    {{ dark ? '☀' : '☾' }}
  </button>
</template>

<script setup>
import { ref } from 'vue'

// 主题：默认跟随系统；手动切换后记住选择，并同步 Element Plus 的 dark 类
const stored = localStorage.getItem('theme')
const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches
const dark = ref(stored ? stored === 'dark' : prefersDark)
const apply = () => {
  document.documentElement.setAttribute('data-theme', dark.value ? 'dark' : 'light')
  document.documentElement.classList.toggle('dark', dark.value)
}
apply()
const toggle = () => { dark.value = !dark.value; localStorage.setItem('theme', dark.value ? 'dark' : 'light'); apply() }
</script>
