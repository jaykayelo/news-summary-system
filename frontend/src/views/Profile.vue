<template>
  <div class="profile-container">
    <div class="header-card">
      <div class="header-left">
        <el-icon class="title-icon" @click="router.push('/home')"><ArrowLeft /></el-icon>
        <span class="title-text">个人中心</span>
        <span class="subtitle-text">管理您的个人资料与系统通知</span>
      </div>
      <div class="header-right">
        <el-button round class="nav-btn" @click="router.push('/home')">
          <el-icon><HomeFilled /></el-icon> 返回首页
        </el-button>
      </div>
    </div>

    <div class="main-layout">
      <div class="side-card">
        <div class="user-avatar-wrapper">
          <el-avatar :size="100" :src="userForm.avatarUrl" />
          <h3>{{ userForm.nickname || '未设置昵称' }}</h3>
          <el-tag size="small" type="success">普通用户</el-tag>
        </div>

        <el-menu :default-active="activeTab" class="profile-menu" @select="handleMenuSelect">
          <el-menu-item index="info">
            <el-icon><User /></el-icon> <span>基本资料</span>
          </el-menu-item>
          <el-menu-item index="notice">
            <el-icon><Bell /></el-icon>
            <el-badge :value="unreadCount" :hidden="unreadCount === 0" class="notice-badge">
              <span>系统公告</span>
            </el-badge>
          </el-menu-item>
          <el-menu-item index="security">
            <el-icon><Lock /></el-icon> <span>安全设置</span>
          </el-menu-item>
        </el-menu>
      </div>

      <div class="content-card">
        <!-- 基本资料 -->
        <div v-if="activeTab === 'info'" class="tab-content">
          <h2 class="tab-title">基本资料</h2>
          <el-form :model="userForm" label-width="100px" class="custom-form">
            <el-form-item label="我的昵称">
              <el-input v-model="userForm.nickname" placeholder="请输入您的网名" />
            </el-form-item>
            <el-form-item label="选择头像">
              <div class="avatar-selector">
                <div v-for="img in avatarList" :key="img" :class="['avatar-item', { active: userForm.avatarUrl === img }]" @click="userForm.avatarUrl = img">
                  <el-avatar :size="50" :src="img" />
                </div>
                <el-upload action="#" :auto-upload="false" class="avatar-uploader" :show-file-list="false">
                  <el-icon class="uploader-icon"><Plus /></el-icon>
                </el-upload>
              </div>
            </el-form-item>
            <el-form-item label="手机号码">
              <el-input v-model="userForm.phone" disabled />
              <span class="input-tip">手机号暂不支持修改，请联系管理员</span>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="handleUpdateProfile" :loading="saving">保存修改</el-button>
            </el-form-item>
          </el-form>
        </div>

        <!-- 系统公告 -->
        <div v-if="activeTab === 'notice'" class="tab-content">
          <h2 class="tab-title">系统公告</h2>
          <div v-if="notices.length === 0" class="empty-state">
            <el-empty description="暂无新公告" />
          </div>
          <el-collapse v-else accordion class="notice-collapse">
            <el-collapse-item v-for="item in notices" :key="item.id" :name="item.id">
              <template #title>
                <div class="notice-header">
                  <span class="notice-dot"></span>
                  <span class="notice-name">{{ item.title }}</span>
                  <span class="notice-time">{{ item.time }}</span>
                </div>
              </template>
              <div class="notice-body">
                <p>{{ item.content }}</p>
                <div class="notice-footer">—— {{ item.author }}</div>
              </div>
            </el-collapse-item>
          </el-collapse>
        </div>

        <!-- 安全设置 -->
        <div v-if="activeTab === 'security'" class="tab-content">
          <h2 class="tab-title">安全设置</h2>
          <el-form :model="pwdForm" label-width="100px" class="custom-form">
            <el-form-item label="旧密码">
              <el-input v-model="pwdForm.old" type="password" show-password />
            </el-form-item>
            <el-form-item label="新密码">
              <el-input v-model="pwdForm.new" type="password" show-password />
            </el-form-item>
            <el-form-item label="确认新密码">
              <el-input v-model="pwdForm.confirm" type="password" show-password />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="handleUpdatePwd">重置密码</el-button>
            </el-form-item>
          </el-form>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, HomeFilled, User, Bell, Lock, Plus } from '@element-plus/icons-vue'
import request from '../utils/request'

const router = useRouter()
const activeTab = ref('info')
const saving = ref(false)

// ========== 用户资料 ==========
const userForm = reactive({
  nickname: localStorage.getItem('user_name') || '金凯奇',
  avatarUrl: 'https://cube.elemecdn.com/0/88/03b0d39583f48206768a7534e55bcpng.png',
  phone: '138****8001'
})

// ========== 头像预选列表 ==========
const avatarList = [
  'https://cube.elemecdn.com/0/88/03b0d39583f48206768a7534e55bcpng.png',
  'https://cube.elemecdn.com/3/7c/3ea6beec64369c2642b92c6726f1epng.png',
  'https://cube.elemecdn.com/9/c5/489e19fbd9877045012211f9d4211png.png'
]

// ========== 公告数据（从后端 API 获取） ==========
const notices = ref([])
const unreadCount = ref(0)

// 🌟 从后端获取公告列表
const fetchNotices = async () => {
  try {
    const res = await request.get('/admin/announcements')
    if (res.data.code === 200) {
      // 只取已发布的公告
      const list = (res.data.data || []).filter(a => a.status === 1)
      notices.value = list.map(item => ({
        id: item.id,
        title: item.title,
        time: item.createTime ? item.createTime.slice(0, 10) : '',
        content: stripHtml(item.content),
        author: item.author || '系统管理员'
      }))
      // 🌟 计算未读公告数（排除已读的）
      const readIds = JSON.parse(localStorage.getItem('readNoticeIds') || '[]')
      unreadCount.value = notices.value.filter(n => !readIds.includes(n.id)).length
    }
  } catch (e) {
    console.warn('获取公告失败，使用默认数据', e)
    notices.value = [
      { id: 1, title: '欢迎使用新闻摘要系统', time: '2026-04-14', content: '基于 TextRank 算法的智能新闻摘要自动生成系统已上线。', author: '系统' }
    ]
    const readIds = JSON.parse(localStorage.getItem('readNoticeIds') || '[]')
    unreadCount.value = notices.value.filter(n => !readIds.includes(n.id)).length
  }
}

const stripHtml = (html) => { if (!html) return ''; return html.replace(/<[^>]+>/g, '') }

// ========== 密码表单 ==========
const pwdForm = reactive({
  old: '',
  new: '',
  confirm: ''
})

// ========== 事件处理 ==========
// 🌟 修改：菜单切换时，如果是点击了公告，就把未读数量清零
const handleMenuSelect = (index) => {
  activeTab.value = index
  if (index === 'notice') {
    // 🌟 标记所有当前公告为已读，持久化到 localStorage
    const currentIds = notices.value.map(n => n.id)
    const readIds = JSON.parse(localStorage.getItem('readNoticeIds') || '[]')
    const merged = [...new Set([...readIds, ...currentIds])]
    localStorage.setItem('readNoticeIds', JSON.stringify(merged))
    unreadCount.value = 0
  }
}

// 🌟 页面加载时获取公告
onMounted(() => {
  fetchNotices()
})

const handleUpdateProfile = () => {
  saving.value = true
  setTimeout(() => {
    localStorage.setItem('user_name', userForm.nickname)
    ElMessage.success('资料保存成功')
    saving.value = false
  }, 800)
}

const handleUpdatePwd = () => {
  if (!pwdForm.old) {
    ElMessage.warning('请输入旧密码')
    return
  }
  if (pwdForm.new.length < 6) {
    ElMessage.warning('新密码至少6位')
    return
  }
  if (pwdForm.new !== pwdForm.confirm) {
    ElMessage.error('两次输入的新密码不一致')
    return
  }
  // 调用后端接口修改密码
  request.put('/auth/password', {
    oldPassword: pwdForm.old,
    newPassword: pwdForm.new
  }).then(res => {
    if (res.data.code === 200) {
      ElMessage.success('密码修改成功，请重新登录')
      // 🌟 完整清理所有登录状态
      localStorage.removeItem('token')
      localStorage.removeItem('user_name')
      localStorage.removeItem('userId')
      localStorage.removeItem('user_id')
      localStorage.removeItem('user_role')
      localStorage.removeItem('remembered_user')
      setTimeout(() => router.push('/login'), 1500)
    } else {
      ElMessage.error(res.data.message || '修改失败')
    }
  }).catch(() => {
    ElMessage.error('网络错误，请稍后重试')
  })
}
</script>

<style scoped>
.profile-container {
  min-height: 100vh;
  background: #6c63ff;
  padding: 24px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.header-card {
  background: #ffffff;
  border-radius: 12px;
  padding: 16px 24px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}

.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.title-icon {
  font-size: 20px;
  color: #6c63ff;
  cursor: pointer;
}

.title-text {
  font-size: 20px;
  font-weight: bold;
  color: #333;
}

.subtitle-text {
  font-size: 14px;
  color: #909399;
  border-left: 2px solid #ebeef5;
  padding-left: 12px;
}

.main-layout {
  display: flex;
  gap: 20px;
  flex: 1;
}

/* 左侧侧边栏卡片 */
.side-card {
  width: 280px;
  background: #ffffff;
  border-radius: 12px;
  padding: 30px 0;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}

.user-avatar-wrapper {
  text-align: center;
  margin-bottom: 20px;
  padding: 0 20px;
}

.user-avatar-wrapper h3 {
  margin: 15px 0 8px;
  color: #333;
}

.profile-menu {
  border-right: none;
}

.profile-menu :deep(.el-menu-item) {
  height: 56px;
  margin: 4px 0;
}

.profile-menu :deep(.el-menu-item.is-active) {
  background-color: rgba(108, 99, 255, 0.1);
  color: #6c63ff;
  border-right: 3px solid #6c63ff;
}

/* 🌟 修复小红点错位问题 */
.notice-badge {
  line-height: normal; /* 挣脱菜单项默认的 56px 行高 */
  display: inline-flex;
  align-items: center;
  padding-right: 5px; /* 给右边留点空隙，防止红点贴边 */
}

.notice-badge :deep(.el-badge__content.is-fixed) {
  top: 5px;   /* 微调红点的上下位置 */
  right: -2px; /* 微调红点的左右位置 */
}

/* 右侧内容卡片 */
.content-card {
  flex: 1;
  background: #ffffff;
  border-radius: 12px;
  padding: 40px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}

.tab-title {
  margin-bottom: 30px;
  color: #333;
  font-size: 22px;
  position: relative;
  padding-left: 15px;
}

.tab-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 4px;
  height: 20px;
  background: #6c63ff;
  border-radius: 2px;
}

.custom-form {
  max-width: 600px;
}

.avatar-selector {
  display: flex;
  gap: 15px;
  flex-wrap: wrap;
}

.avatar-item {
  padding: 4px;
  border: 2px solid transparent;
  border-radius: 50%;
  cursor: pointer;
  transition: all 0.3s;
}

.avatar-item.active {
  border-color: #6c63ff;
  transform: scale(1.1);
}

.avatar-uploader {
  width: 58px;
  height: 58px;
  border: 1px dashed #dcdfe6;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.avatar-uploader:hover {
  border-color: #6c63ff;
  color: #6c63ff;
}

.input-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 5px;
}

/* 公告样式 */
.notice-header {
  display: flex;
  align-items: center;
  width: 100%;
  padding-right: 20px;
}

.notice-dot {
  width: 8px;
  height: 8px;
  background: #6c63ff;
  border-radius: 50%;
  margin-right: 12px;
}

.notice-name {
  font-weight: bold;
  flex: 1;
}

.notice-time {
  color: #909399;
  font-size: 13px;
}

.notice-body {
  padding: 10px 20px;
  color: #606266;
  line-height: 1.8;
}

.notice-footer {
  text-align: right;
  margin-top: 10px;
  font-style: italic;
  font-size: 12px;
}

.empty-state {
  padding-top: 50px;
}
</style>
