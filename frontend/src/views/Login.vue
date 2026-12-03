<template>
  <div class="auth-page">
    <aside class="auth-cover jk-card--grain">
      <div class="auth-cover__inner">
        <p class="jk-eyebrow motion-fade-rise" style="--i:0">TextRank · news summary</p>
        <h1 class="motion-fade-rise" style="--i:1">基于 TextRank 的<br>新闻摘要自动生成系统</h1>
        <p class="auth-cover__lead motion-fade-rise" style="--i:2">把一篇长新闻读成三句话：分词、建图、迭代排序，再按原文顺序还原。</p>
        <ul class="auth-cover__facts motion-fade-rise" style="--i:3">
          <li><span class="jk-eyebrow">θ</span>相似度阈值 0.10</li>
          <li><span class="jk-eyebrow">d</span>阻尼系数 0.85</li>
          <li><span class="jk-eyebrow">w</span>标题 ×1.5 · 首段 ×1.3 · 末段 ×1.1</li>
        </ul>
      </div>
    </aside>

    <main class="auth-main">
      <section class="auth-card jk-card motion-fade-rise" style="--i:1">
        <p class="jk-eyebrow">sign in</p>
        <h2>登录</h2>
        <p class="auth-card__sub">管理员与普通用户使用同一入口，登录后按账号角色进入对应页面。</p>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="handleLogin">
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" placeholder="3-20 位" autocomplete="username" size="large" />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input v-model="form.password" type="password" placeholder="6-32 位" autocomplete="current-password"
                      show-password size="large" @keyup.enter="handleLogin" />
          </el-form-item>
          <el-form-item label="验证" prop="captcha">
            <div class="captcha-row">
              <el-input v-model="form.captcha" placeholder="计算结果" size="large" inputmode="numeric" @keyup.enter="handleLogin" />
              <button type="button" class="captcha-expr" title="换一题" @click="refreshCaptcha">{{ captchaExpr }} = ?</button>
            </div>
          </el-form-item>

          <div class="auth-row">
            <el-checkbox v-model="rememberName">记住用户名</el-checkbox>
            <router-link class="auth-link" to="/register">注册账号 / 申请管理员</router-link>
          </div>

          <el-button type="primary" size="large" class="auth-submit" :loading="loading" native-type="submit">登 录</el-button>
        </el-form>
      </section>
      <p class="auth-foot jk-eyebrow">毕业设计 · 新闻摘要系统</p>
    </main>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../utils/request'
import { saveSession, safeRedirect } from '../utils/auth'

const router = useRouter()
const route = useRoute()
const formRef = ref(null)
const loading = ref(false)
const rememberName = ref(false)

const form = reactive({ username: '', password: '', captcha: '' })

// 加减法小验证：只是防误触的人机提示，不是安全措施（真正的校验在后端）
const captchaExpr = ref('')
const captchaAnswer = ref(0)
const refreshCaptcha = () => {
  const a = Math.floor(Math.random() * 20) + 1
  const b = Math.floor(Math.random() * 20) + 1
  if (Math.random() > 0.5) { captchaAnswer.value = a + b; captchaExpr.value = `${a} + ${b}` }
  else { captchaAnswer.value = Math.abs(a - b); captchaExpr.value = `${Math.max(a, b)} - ${Math.min(a, b)}` }
  form.captcha = ''
}
refreshCaptcha()

onMounted(() => {
  // 只记住用户名，不再保存密码
  const saved = localStorage.getItem('remembered_username')
  if (saved) { form.username = saved; rememberName.value = true }
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' },
             { min: 3, max: 20, message: '长度为 3-20 个字符', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' },
             { min: 6, max: 32, message: '长度为 6-32 个字符', trigger: 'blur' }],
  captcha: [{ required: true, trigger: 'blur', validator: (_, v, cb) => {
    if (v === '' || v === null) cb(new Error('请输入计算结果'))
    else if (Number(v) !== captchaAnswer.value) cb(new Error('计算结果不对，再试一次'))
    else cb()
  } }]
}

const handleLogin = async () => {
  if (!formRef.value || loading.value) return
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) { refreshCaptcha(); return }
  loading.value = true
  try {
    const res = await request.post('/auth/login', { username: form.username, password: form.password })
    const body = res.data
    if (body.code !== 200 || !body.data?.token) {
      ElMessage.error(body.message || '登录失败')
      refreshCaptcha()
      return
    }
    saveSession(body.data)
    if (rememberName.value) localStorage.setItem('remembered_username', form.username)
    else localStorage.removeItem('remembered_username')
    ElMessage.success('登录成功')
    const fallback = body.data.role === 'admin' ? '/admin' : '/welcome'
    router.replace(safeRedirect(route.query.redirect, fallback))
  } catch (err) {
    if (!err.response) ElMessage.error('无法连接后端服务，请确认 Spring Boot 已启动')
    else ElMessage.error(err.response.data?.message || '登录失败')
    refreshCaptcha()
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
@import '../styles/auth.css';
</style>
