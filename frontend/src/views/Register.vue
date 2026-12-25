<template>
  <div class="auth-page">
    <aside class="auth-cover jk-card--grain">
      <div class="auth-cover__inner">
        <p class="jk-eyebrow motion-fade-rise" style="--i:0">create account</p>
        <h1 class="motion-fade-rise" style="--i:1">{{ isAdmin ? '申请成为管理员' : '创建你的账号' }}</h1>
        <p class="auth-cover__lead motion-fade-rise" style="--i:2">
          {{ isAdmin ? '提交后由现有管理员审核，通过即自动开通管理员账号，用同一套用户名和密码登录。'
                     : '注册后即可上传或粘贴新闻，生成摘要并保留历史记录。' }}
        </p>
      </div>
    </aside>

    <main class="auth-main">
      <section class="auth-card jk-card motion-fade-rise" style="--i:1">
        <div class="role-switch" role="group" aria-label="注册类型">
          <button type="button" :aria-pressed="!isAdmin" @click="isAdmin = false">普通用户</button>
          <button type="button" :aria-pressed="isAdmin" @click="isAdmin = true">申请管理员</button>
        </div>
        <p v-if="isAdmin" class="auth-note">管理员可以管理用户、违禁词、停用词与公告。申请需要审核，审核期间无法登录。</p>

        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" placeholder="3-20 位字母、数字、下划线或汉字" autocomplete="username" size="large" />
          </el-form-item>
          <el-form-item label="邮箱" prop="email">
            <el-input v-model="form.email" placeholder="you@example.com" autocomplete="email" size="large" />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input v-model="form.password" type="password" show-password placeholder="6-32 位" autocomplete="new-password" size="large" />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirm">
            <el-input v-model="form.confirm" type="password" show-password placeholder="再输入一次" autocomplete="new-password" size="large" />
          </el-form-item>
          <el-form-item v-if="isAdmin" label="申请理由" prop="reason">
            <el-input v-model="form.reason" type="textarea" :rows="3" maxlength="500" show-word-limit
                      placeholder="例如：负责内容审核与违禁词维护" />
          </el-form-item>

          <el-button type="primary" size="large" class="auth-submit" :loading="loading" native-type="submit">
            {{ isAdmin ? '提交申请' : '注 册' }}
          </el-button>
          <div class="auth-row" style="margin: var(--space-4) 0 0; justify-content: center">
            <router-link class="auth-link" to="/login">已有账号？去登录</router-link>
          </div>
        </el-form>
      </section>
    </main>
  </div>
</template>

<script setup>
import { ref, reactive, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const router = useRouter()
const route = useRoute()
const formRef = ref(null)
const loading = ref(false)
const isAdmin = ref(route.query.type === 'admin')

const form = reactive({ username: '', email: '', password: '', confirm: '', reason: '' })
watch(isAdmin, () => formRef.value?.clearValidate())

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' },
             { pattern: /^[A-Za-z0-9_\u4e00-\u9fa5]{3,20}$/, message: '3-20 位字母、数字、下划线或汉字', trigger: 'blur' }],
  email: [{ required: true, message: '请输入邮箱', trigger: 'blur' },
          { type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' },
             { min: 6, max: 32, message: '长度为 6-32 位', trigger: 'blur' }],
  confirm: [{ required: true, trigger: 'blur', validator: (_, v, cb) => v === form.password ? cb() : cb(new Error('两次输入的密码不一致')) }],
  reason: [{ trigger: 'blur', validator: (_, v, cb) => !isAdmin.value || (v && v.trim().length >= 5) ? cb() : cb(new Error('请写下申请理由（至少 5 个字）')) }]
}

const submit = async () => {
  if (loading.value) return
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  loading.value = true
  try {
    const payload = { username: form.username, password: form.password, email: form.email, realName: form.username }
    const url = isAdmin.value ? '/admin-apply/apply' : '/auth/register'
    if (isAdmin.value) payload.reason = form.reason.trim()
    const { data } = await request.post(url, payload)
    if (data.code !== 200) { ElMessage.error(data.message || '提交失败'); return }
    ElMessage.success(isAdmin.value ? '申请已提交，审核通过后即可登录' : '注册成功，请登录')
    router.push('/login')
  } catch (err) {
    ElMessage.error(err.response?.data?.message || '无法连接后端服务')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
@import '../styles/auth.css';
</style>
