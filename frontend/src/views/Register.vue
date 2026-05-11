<template>
  <div class="register-container">
    <div class="register-card">
      <!-- 头部 -->
      <div class="register-header">
        <div class="avatar-box" :class="{ 'avatar-admin': form.role === 1 }">
          <el-icon><UserFilled /></el-icon>
        </div>
        <h2>{{ form.role === 0 ? '用户注册' : '管理员注册' }}</h2>
        <p class="sub-title">{{ form.role === 0 ? '创建您的账号' : '创建管理员账号' }}</p>

        <!-- 角色切换 -->
        <div class="role-switch">
          <span :class="{ active: form.role === 0 }" @click="form.role = 0">普通用户</span>
          <span :class="{ active: form.role === 1 }" @click="form.role = 1">管理员注册</span>
        </div>
      </div>

      <!-- 注册表单 -->
      <el-form class="register-form" :model="form" :rules="rules" ref="formRef"
               label-position="top" size="large">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="请输入用户名（3-20位）"
                    :prefix-icon="User" clearable />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码（6-20位）"
                    :prefix-icon="Lock" show-password />
        </el-form-item>

        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" placeholder="请再次输入密码"
                    :prefix-icon="Lock" show-password />
        </el-form-item>

        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="请输入邮箱地址"
                    :prefix-icon="Message" clearable />
        </el-form-item>

        <!-- 🌟 简单加减法验证码 -->
        <el-form-item label="验证码" prop="captcha">
          <div class="captcha-row">
            <el-input v-model="form.captcha" placeholder="计算结果"
                      style="flex:1" @keyup.enter="handleRegister" />
            <span class="captcha-expr" @click="refreshCaptcha" title="点击刷新">
              {{ captchaExpr }} = ?
            </span>
          </div>
        </el-form-item>

        <!-- 管理员提示 -->
        <div class="admin-tip" v-if="form.role === 1">⚡ 管理员账号拥有用户管理和内容审核权限</div>

        <el-button type="primary" class="submit-btn" @click="handleRegister"
                   :loading="loading" style="width:100%;height:44px;font-size:16px;">
          {{ form.role === 0 ? '立即注册' : '立即注册' }}
        </el-button>

        <div class="back-link">
          已有账号？<span @click="goBack">返回登录</span>
        </div>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Message, UserFilled } from '@element-plus/icons-vue'
import request from '../utils/request'

const router = useRouter()
const route = useRoute()
const formRef = ref(null)
const loading = ref(false)

// 从URL参数读取模式（登录页点"管理员申请→"会带 mode=admin）
onMounted(() => {
  if (route.query.mode === 'admin') {
    form.role = 1
  }
})

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  email: '',
  role: 0,
  captcha: ''
})

// 🌟 加减法验证码
const captchaExpr = ref('')
const captchaAnswer = ref(0)

const refreshCaptcha = () => {
  const a = Math.floor(Math.random() * 20) + 1   // 1~20
  const b = Math.floor(Math.random() * 20) + 1
  const op = Math.random() > 0.5 ? '+' : '-'
  if (op === '+') {
    captchaAnswer.value = a + b
    captchaExpr.value = `${a} + ${b}`
  } else {
    // 减法保证结果为正
    const big = Math.max(a, b), small = Math.min(a, b)
    captchaAnswer.value = big - small
    captchaExpr.value = `${big} - ${small}`
  }
}
refreshCaptcha() // 初始化一道题

// 验证码校验
const validateCaptcha = (rule, value, callback) => {
  if (!value) callback(new Error('请输入验证码'))
  else if (Number(value) !== captchaAnswer.value) {
    callback(new Error('计算错误，请重新输入'))
    refreshCaptcha()
  } else callback()
}

// 二次密码校验
const validateConfirm = (rule, value, callback) => {
  if (!value) callback(new Error('请再次输入密码'))
  else if (value !== form.password) callback(new Error('两次输入的密码不一致'))
  else callback()
}

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '长度在 3 到 20 个字符', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '长度在 6 到 20 个字符', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, validator: validateConfirm, trigger: 'blur' }
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '请输入正确的邮箱格式', trigger: 'blur' }
  ],
  captcha: [
    { required: true, validator: validateCaptcha, trigger: 'blur' }
  ]
}

const handleRegister = async () => {
  if (!formRef.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    loading.value = true
    try {
      let res
      if (form.role === 1) {
        // 管理员注册 → 直接创建
        res = await request.post('/auth/register', {
          username: form.username,
          password: form.password,
          email: form.email,
          realName: form.username,
          role: 1
        })
      } else {
        // 普通用户 → 直接注册
        res = await request.post('/auth/register', {
          username: form.username,
          password: form.password,
          email: form.email,
          realName: form.username,
          role: 0
        })
      }

      if (res.data.code === 200) {
        const msg = form.role === 1
          ? '管理员注册成功！即将跳转到登录页...'
          : '注册成功！即将跳转到登录页...'
        ElMessage.success(msg)
        setTimeout(() => router.push('/login'), 1500)
      } else {
        ElMessage.error(res.data.message || '操作失败')
      }
    } catch (err) {
      console.error(err)
      ElMessage.error('网络异常，请检查后端服务是否启动')
    } finally {
      loading.value = false
    }
  })
}

const goBack = () => router.push('/login')
</script>

<style scoped>
.register-container {
  min-height: 100vh;
  display: flex; justify-content: center; align-items: center;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  padding: 20px;
}
.register-card {
  width: 420px; background: rgba(255,255,255,0.97);
  border-radius: 16px; box-shadow: 0 8px 32px rgba(0,0,0,0.15);
  padding: 40px 36px;
}
.register-header { text-align: center; margin-bottom: 28px; }

/* 角色切换 */
.role-switch {
  display: flex; justify-content: center; gap: 0; margin-bottom: 20px;
  border-radius: 8px; overflow: hidden; border: 1px solid #dcdfe6;
}
.role-switch span {
  flex: 1; padding: 8px 0; text-align: center; font-size: 14px; cursor: pointer;
  color: #606266; background: #f5f7fa; transition: all 0.3s;
}
.role-switch span.active {
  color: #fff; background: linear-gradient(135deg, #667eea, #764ba2); font-weight: 600;
}
.role-switch span:hover:not(.active) { background: #e8eaed; }

.admin-tip {
  font-size: 12px; color: #e6a23c; margin-top: 4px; line-height: 1.5;
  background: #fdf6ec; padding: 6px 10px; border-radius: 4px;
}

/* 🌟 验证码 */
.captcha-row { display: flex; align-items: center; gap: 12px; }
.captcha-expr {
  flex-shrink: 0; padding: 0 16px; height: 40px; line-height: 38px;
  background: linear-gradient(135deg, #f5f7fa, #e4e7ed);
  border: 1px solid #dcdfe6; border-radius: 8px; font-size: 15px;
  font-weight: bold; color: #303133; cursor: pointer; user-select: none;
  transition: all 0.3s; min-width: 90px; text-align: center;
}
.captcha-expr:hover { background: linear-gradient(135deg, #e4e7ed, #dcdfe6); transform: scale(1.02); }
.avatar-box {
  width: 60px; height: 60px; background: linear-gradient(135deg, #667eea, #764ba2);
  border-radius: 50%; display: flex; justify-content: center; align-items: center;
  margin: 0 auto 12px; transition: all 0.3s;
}
.avatar-box.admin-admin {
  background: linear-gradient(135deg, #e6a23c, #f56c6c);
}
.avatar-box .el-icon { font-size: 28px; color: #fff; }
.register-header h2 { font-size: 22px; color: #303133; margin: 0 0 4px; }
.sub-title { font-size: 13px; color: #909399; margin: 0; }

.register-form :deep(.el-form-item__label) { font-weight: 600; color: #606266; padding-bottom: 4px; }
.submit-btn {
  border-radius: 8px; margin-top: 8px;
  background: linear-gradient(135deg, #667eea, #764ba2); border: none;
}
.submit-btn:hover { opacity: 0.9; }

.back-link {
  text-align: center; margin-top: 18px; font-size: 14px; color: #909399;
}
.back-link span { color: #409eff; cursor: pointer; font-weight: 600; }
.back-link span:hover { text-decoration: underline; }
</style>
