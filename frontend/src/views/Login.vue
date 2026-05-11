<template>
  <div class="login-container">
    <div class="login-left">
      <div class="left-content">
        <h1 class="system-title">基于TextRank的新闻摘要<br>自动生成系统</h1>
        <p class="system-subtitle">自动提取关键信息，快速生成新闻摘要</p>
        <div class="decoration-icons">
          <div class="icon-item">
            <svg viewBox="0 0 24 24">
              <path d="M4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6zm16-4H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-1 9h-4v4h-2v-4H9V9h4V5h2v4h4v2z"/>
            </svg>
          </div>
          <div class="icon-item">
            <svg viewBox="0 0 24 24">
              <path d="M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15l-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z"/>
            </svg>
          </div>
          <div class="icon-item">
            <svg viewBox="0 0 24 24">
              <path d="M19 3H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-5 14H7v-2h7v2zm3-4H7v-2h10v2zm0-4H7V7h10v2z"/>
            </svg>
          </div>
        </div>
      </div>
    </div>

    <div class="login-right">
      <div class="login-card">
        <div class="login-header">
          <h2>欢迎登录</h2>
          <p>请输入您的账号信息</p>
        </div>

        <el-form class="login-form" :model="loginForm" :rules="loginRules" ref="loginFormRef">
          <el-form-item prop="username">
            <el-input v-model="loginForm.username" placeholder="请输入用户名" :prefix-icon="User" size="large" />
          </el-form-item>

          <el-form-item prop="password">
            <el-input v-model="loginForm.password" type="password" placeholder="请输入密码" :prefix-icon="Lock" size="large" show-password @keyup.enter="handleLogin" />
          </el-form-item>

          <el-form-item prop="captcha">
            <div class="captcha-row">
              <el-input v-model="loginForm.captcha" placeholder="计算结果" :prefix-icon="Key" size="large" @keyup.enter="handleLogin" />
              <span class="captcha-expr" @click="refreshCaptcha" title="点击刷新">
                {{ captchaExpr }} = ?
              </span>
            </div>
          </el-form-item>

          <div class="form-options">
            <el-checkbox v-model="isAdmin">管理员登录</el-checkbox>
          </div>

          <div class="form-options">
            <el-checkbox v-model="rememberMe">记住密码</el-checkbox>
            <span class="register-link" @click="handleRegister">注册账号</span>
          </div>

          <el-form-item>
            <el-button type="primary" size="large" class="login-btn" @click="handleLogin" :loading="loading">
              登 录
            </el-button>
          </el-form-item>
        </el-form>
      </div>

      <div class="copyright">
        基于TextRank的新闻摘要自动生成系统的设计与实现
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { User, Lock, Key } from '@element-plus/icons-vue';
import request from '../utils/request';

const router = useRouter();

// 表单引用
const loginFormRef = ref(null);
const loading = ref(false);

// 状态变量
const isAdmin = ref(false);
const rememberMe = ref(false);

// 🌟 加减法验证码
const captchaExpr = ref('');
const captchaAnswer = ref(0);

const refreshCaptcha = () => {
  const a = Math.floor(Math.random() * 20) + 1;
  const b = Math.floor(Math.random() * 20) + 1;
  const op = Math.random() > 0.5 ? '+' : '-';
  if (op === '+') {
    captchaAnswer.value = a + b;
    captchaExpr.value = `${a} + ${b}`;
  } else {
    const big = Math.max(a, b), small = Math.min(a, b);
    captchaAnswer.value = big - small;
    captchaExpr.value = `${big} - ${small}`;
  }
};
refreshCaptcha(); // 初始化

// 🌟 记住密码：页面加载时读取本地存储的账号密码
onMounted(() => {
  const saved = localStorage.getItem('remembered_user')
  if (saved) {
    try {
      const { username, password } = JSON.parse(saved)
      loginForm.username = username || ''
      loginForm.password = password || ''
      rememberMe.value = true
    } catch (e) { /* ignore */ }
  }
})

// 表单数据
const loginForm = reactive({
  username: '',
  password: '',
  captcha: ''
});

// 验证码校验规则
const validateCaptcha = (rule, value, callback) => {
  if (!value) callback(new Error('请输入验证码'))
  else if (Number(value) !== captchaAnswer.value) {
    callback(new Error('计算错误，请重新输入'));
    refreshCaptcha();
  } else callback()
};

// 验证规则
const loginRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '长度在 3 到 20 个字符', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '长度在 6 到 20 个字符', trigger: 'blur' }
  ],
  captcha: [
    { required: true, validator: validateCaptcha, trigger: 'blur' }
  ]
};

// 登录核心逻辑 (对接 Java 后端 /api/auth/login)
const handleLogin = async () => {
  if (!loginFormRef.value) return;

  await loginFormRef.value.validate(async (valid) => {
    if (!valid) return;

    // // 验证验证码逻辑已注释，现在不需要验证码也能登录
    // if (loginForm.captcha.toUpperCase() !== captchaCode.value) {
    //   ElMessage.error('验证码错误');
    //   refreshCaptcha();
    //   return;
    // }

    loading.value = true;
    try {
      // 🌟 改为 /auth/login 对齐后端接口
      const res = await request.post('/auth/login', {
        username: loginForm.username,
        password: loginForm.password,
        role: isAdmin.value ? 'admin' : 'user'
      });

      if (res.data.code === 200) {
        // 登录成功，存储 Token 和用户信息
        localStorage.setItem('user_name', loginForm.username);

        // 🌟 正确提取 token（后端返回结构：res.data.data.token）
        const token = res.data.data?.token;
        if (!token) {
          ElMessage.error('登录失败：未获取到Token');
          return;
        }
        localStorage.setItem('token', token);

        // 保留其他用户信息
        if (res.data.data) {
          localStorage.setItem('user_id', res.data.data.userId);
          localStorage.setItem('user_role', res.data.data.role);
          localStorage.setItem('userId', res.data.data.userId); // 🌟 给 request.js 用
        }

        // 🌟 记住密码功能
        if (rememberMe.value) {
          localStorage.setItem('remembered_user', JSON.stringify({
            username: loginForm.username,
            password: loginForm.password
          }))
        } else {
          localStorage.removeItem('remembered_user')
        }

        // 校验角色与勾选是否匹配
        const returnedRole = res.data.data?.role;
        if (isAdmin.value && returnedRole !== 'admin' && returnedRole !== 1) {
          ElMessage.error('该账号不是管理员，请取消勾选或使用管理员账号');
          loading.value = false;
          return;
        }
        if (!isAdmin.value && returnedRole === 1) {
          // 管理员账号没勾选也允许登录，只是跳普通用户页
        }

        ElMessage.success('登录成功，正在跳转...');

        // 🌟 使用 Vue 路由跳转，丝滑无白屏
        setTimeout(() => {
          if (returnedRole === 'admin' || returnedRole === 1 || isAdmin.value) {
            router.push('/admin');    // 管理员 → 跳转管理后台
          } else {
            router.push('/welcome');  // 普通用户 → 跳转欢迎页
          }
        }, 800);
      } else {
        ElMessage.error(res.data.message || '登录失败');
        refreshCaptcha();
      }
    } catch (err) {
      console.error('[Login] Error:', err);
      ElMessage.error('网络异常，请检查 Java 后端是否启动');
      refreshCaptcha();
    } finally {
      loading.value = false;
    }
  });
};

// 跳转到注册页
const handleRegister = () => {
  router.push('/register');
};
</script>

<style scoped>
/* 🌟 核心修复：强制占满全屏，覆盖默认边距 */
.login-container {
  position: absolute;
  top: 0;
  left: 0;
  display: flex;
  height: 100vh;
  width: 100vw;
  box-sizing: border-box;
  font-family: 'PingFang SC', 'Microsoft YaHei', sans-serif;
  margin: 0;
  padding: 0;
}

/* 左侧区域 */
.login-left {
  width: 50%;
  background: linear-gradient(135deg, #1a237e 0%, #283593 50%, #3949ab 100%);
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  padding: 60px;
  position: relative;
  overflow: hidden;
}

.login-left::before {
  content: '';
  position: absolute;
  top: -50%;
  left: -50%;
  width: 200%;
  height: 200%;
  background: radial-gradient(circle, rgba(255,255,255,0.05) 1px, transparent 1px);
  background-size: 30px 30px;
  opacity: 0.5;
}

.left-content {
  position: relative;
  z-index: 1;
  text-align: center;
}

.system-title {
  color: #ffffff;
  font-size: 28px;
  font-weight: bold;
  margin-bottom: 20px;
  line-height: 1.4;
  text-shadow: 0 2px 10px rgba(0,0,0,0.2);
}

.system-subtitle {
  color: rgba(255,255,255,0.85);
  font-size: 16px;
  margin-bottom: 60px;
  letter-spacing: 1px;
}

.decoration-icons {
  display: flex;
  justify-content: center;
  gap: 30px;
  margin-top: 40px;
}

.icon-item {
  width: 60px;
  height: 60px;
  background: rgba(255,255,255,0.1);
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  backdrop-filter: blur(10px);
  border: 1px solid rgba(255,255,255,0.2);
  transition: all 0.3s ease;
}

.icon-item:hover {
  background: rgba(255,255,255,0.2);
  transform: translateY(-5px);
}

.icon-item svg {
  width: 28px;
  height: 28px;
  fill: rgba(255,255,255,0.9);
}

/* 右侧区域 */
.login-right {
  width: 50%;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  padding: 40px;
  position: relative;
}

.login-card {
  width: 400px;
  padding: 40px;
  border-radius: 16px;
  box-shadow: 0 8px 32px rgba(26, 35, 126, 0.1);
  background: #ffffff;
}

.login-header {
  text-align: center;
  margin-bottom: 30px;
}

.login-header h2 {
  color: #1a237e;
  font-size: 24px;
  font-weight: 600;
  margin-bottom: 8px;
}

.login-header p {
  color: #666;
  font-size: 14px;
}

.login-form {
  margin-top: 20px;
}

:deep(.el-input__inner) {
  height: 44px;
}

:deep(.el-input__wrapper) {
  border-radius: 8px;
}

.captcha-row {
  display: flex;
  gap: 12px;
  align-items: center;
}

.captcha-row .el-input {
  flex: 1;
}

.captcha-expr {
  flex-shrink: 0; padding: 0 16px; height: 44px; line-height: 42px;
  background: linear-gradient(135deg, #f5f7fa, #e4e7ed);
  border: 1px solid #dcdfe6; border-radius: 8px; font-size: 15px;
  font-weight: bold; color: #1a237e; cursor: pointer; user-select: none;
  transition: all 0.3s; min-width: 90px; text-align: center;
}
.captcha-expr:hover { background: linear-gradient(135deg, #e4e7ed, #dcdfe6); transform: scale(1.02); }

.login-btn {
  width: 100%;
  height: 44px;
  font-size: 16px;
  border-radius: 8px;
  margin-top: 10px;
}

.form-options {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 15px 0;
}

.register-link {
  color: #1a237e;
  font-size: 14px;
  cursor: pointer;
  transition: color 0.3s;
}

.register-link:hover {
  color: #3949ab;
  text-decoration: underline;
}

.copyright {
  position: absolute;
  bottom: 30px;
  color: #999;
  font-size: 12px;
  text-align: center;
}

/* 响应式设计 */
@media (max-width: 992px) {
  .login-left {
    display: none;
  }
  .login-right {
    width: 100%;
  }
  .login-card {
    width: 90%;
    max-width: 400px;
  }
}

@media (max-width: 480px) {
  .login-card {
    padding: 30px 20px;
  }
  .login-header h2 {
    font-size: 20px;
  }
}
</style>
