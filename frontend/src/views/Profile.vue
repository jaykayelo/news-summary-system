<template>
  <AppShell eyebrow="profile" title="个人中心">
    <div class="profile-grid">
      <aside class="jk-card side motion-fade-rise" style="--i:1">
        <div class="avatar" :style="avatarStyle">
          <img v-if="profile.avatarUrl" :src="profile.avatarUrl" alt="" />
          <span v-else>{{ initial }}</span>
        </div>
        <h3>{{ profile.nickname || profile.username || '…' }}</h3>
        <p class="muted mono">@{{ profile.username }}</p>
        <span class="jk-tag" :class="{ 'jk-tag--warm': profile.role === 'admin' }">{{ profile.role === 'admin' ? '管理员' : '普通用户' }}</span>
        <dl class="facts">
          <div><dt class="jk-eyebrow">summaries</dt><dd class="mono">{{ profile.summaryCount ?? '—' }}</dd></div>
          <div><dt class="jk-eyebrow">joined</dt><dd class="mono">{{ (profile.createTime || '').slice(0, 10) || '—' }}</dd></div>
        </dl>
        <nav class="side-nav">
          <button v-for="t in tabs" :key="t.key" type="button" class="side-link" :aria-current="tab === t.key ? 'page' : undefined"
                  @click="selectTab(t.key)">
            {{ t.label }}<span v-if="t.key === 'notice' && unread" class="dot">{{ unread }}</span>
          </button>
        </nav>
      </aside>

      <section class="jk-card content motion-fade-rise" style="--i:2">
        <template v-if="tab === 'info'">
          <h3>基本资料</h3>
          <el-form ref="infoRef" :model="form" :rules="infoRules" label-position="top" class="form" v-loading="loadingProfile">
            <el-form-item label="昵称" prop="nickname">
              <el-input v-model="form.nickname" maxlength="30" show-word-limit placeholder="显示在导航栏" />
            </el-form-item>
            <el-form-item label="姓名" prop="realName">
              <el-input v-model="form.realName" maxlength="50" />
            </el-form-item>
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="form.email" placeholder="you@example.com" />
            </el-form-item>
            <el-form-item label="手机号" prop="phone">
              <el-input v-model="form.phone" placeholder="可不填" maxlength="11" />
            </el-form-item>
            <el-form-item label="头像">
              <div class="avatar-row">
                <el-upload action="#" :auto-upload="false" :show-file-list="false" accept="image/png,image/jpeg,image/webp" :on-change="pickAvatar">
                  <button type="button" class="jk-btn jk-btn--secondary">选择图片</button>
                </el-upload>
                <button v-if="form.avatarUrl" type="button" class="jk-btn jk-btn--ghost" @click="form.avatarUrl = ''">使用首字母头像</button>
              </div>
              <p class="hint">图片会在浏览器里缩到 128×128 再上传。</p>
            </el-form-item>
            <button type="button" class="jk-btn jk-btn--primary" :disabled="saving" @click="saveProfile">{{ saving ? '保存中…' : '保存' }}</button>
          </el-form>
        </template>

        <template v-else-if="tab === 'notice'">
          <h3>系统公告</h3>
          <p v-if="!notices.length" class="muted">暂时没有公告。</p>
          <el-collapse v-else accordion>
            <el-collapse-item v-for="n in notices" :key="n.id" :name="n.id">
              <template #title>
                <span class="notice-title">{{ n.title }}</span>
                <span class="mono muted notice-time">{{ (n.createTime || '').slice(0, 10) }}</span>
              </template>
              <p class="notice-body">{{ stripHtml(n.content) }}</p>
              <p class="muted mono">— {{ n.publisherName || '管理员' }}</p>
            </el-collapse-item>
          </el-collapse>
        </template>

        <template v-else>
          <h3>修改密码</h3>
          <el-form ref="pwdRef" :model="pwd" :rules="pwdRules" label-position="top" class="form">
            <el-form-item label="原密码" prop="old"><el-input v-model="pwd.old" type="password" show-password autocomplete="current-password" /></el-form-item>
            <el-form-item label="新密码" prop="next"><el-input v-model="pwd.next" type="password" show-password autocomplete="new-password" placeholder="6-32 位，且不能与原密码相同" /></el-form-item>
            <el-form-item label="确认新密码" prop="confirm"><el-input v-model="pwd.confirm" type="password" show-password autocomplete="new-password" /></el-form-item>
            <button type="button" class="jk-btn jk-btn--primary" :disabled="savingPwd" @click="changePwd">{{ savingPwd ? '提交中…' : '修改密码' }}</button>
          </el-form>
        </template>
      </section>
    </div>
  </AppShell>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppShell from '../components/AppShell.vue'
import request from '../utils/request'
import { clearSession } from '../utils/auth'

const router = useRouter()
const tabs = [{ key: 'info', label: '基本资料' }, { key: 'notice', label: '系统公告' }, { key: 'security', label: '安全设置' }]
const tab = ref('info')
const profile = ref({})
const form = reactive({ nickname: '', realName: '', email: '', phone: '', avatarUrl: '' })
const loadingProfile = ref(false)
const saving = ref(false)
const infoRef = ref(null)
const notices = ref([])
const unread = ref(0)

const initial = computed(() => (profile.value.nickname || profile.value.username || '?').slice(0, 1).toUpperCase())
const avatarStyle = computed(() => ({ background: profile.value.avatarUrl ? 'var(--surface)' : 'var(--accent-soft)' }))

const infoRules = {
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ pattern: /^$|^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
}

const applyProfile = p => {
  profile.value = p
  Object.assign(form, { nickname: p.nickname || '', realName: p.realName || '', email: p.email || '', phone: p.phone || '', avatarUrl: p.avatarUrl || '' })
  localStorage.setItem('user_nickname', p.nickname || p.username || '')
}

const loadProfile = async () => {
  loadingProfile.value = true
  try {
    const { data } = await request.get('/user/profile')
    if (data.code === 200) applyProfile(data.data)
    else ElMessage.error(data.message || '读取资料失败')
  } catch { ElMessage.error('读取资料失败') }
  finally { loadingProfile.value = false }
}

const saveProfile = async () => {
  const ok = await infoRef.value.validate().catch(() => false)
  if (!ok) return
  saving.value = true
  try {
    const { data } = await request.put('/user/profile', { ...form })
    if (data.code === 200) { applyProfile(data.data); ElMessage.success('资料已保存') }
    else ElMessage.error(data.message || '保存失败')
  } catch (e) { ElMessage.error(e.response?.data?.message || '保存失败') }
  finally { saving.value = false }
}

// 头像在本地缩放成 128px JPEG，避免把原图塞进数据库
const pickAvatar = file => {
  if (!/^image\/(png|jpeg|webp)$/.test(file.raw.type)) { ElMessage.warning('请选择 PNG / JPEG / WebP 图片'); return }
  const img = new Image()
  img.onload = () => {
    const c = document.createElement('canvas')
    c.width = c.height = 128
    const s = Math.min(img.width, img.height)
    c.getContext('2d').drawImage(img, (img.width - s) / 2, (img.height - s) / 2, s, s, 0, 0, 128, 128)
    form.avatarUrl = c.toDataURL('image/jpeg', 0.85)
    URL.revokeObjectURL(img.src)
  }
  img.onerror = () => ElMessage.error('图片读取失败')
  img.src = URL.createObjectURL(file.raw)
}

// 公告：只读公开接口 /announcement/list（已发布的）
const READ_KEY = 'readNoticeIds'
const loadNotices = async () => {
  try {
    const { data } = await request.get('/announcement/list')
    notices.value = data.code === 200 ? data.data || [] : []
  } catch { notices.value = [] }
  const read = JSON.parse(localStorage.getItem(READ_KEY) || '[]')
  unread.value = notices.value.filter(n => !read.includes(n.id)).length
}
const stripHtml = s => (s ? String(s).replace(/<[^>]+>/g, '') : '')
const selectTab = key => {
  tab.value = key
  if (key === 'notice') {
    const read = new Set(JSON.parse(localStorage.getItem(READ_KEY) || '[]'))
    notices.value.forEach(n => read.add(n.id))
    localStorage.setItem(READ_KEY, JSON.stringify([...read]))
    unread.value = 0
  }
}

const pwdRef = ref(null)
const savingPwd = ref(false)
const pwd = reactive({ old: '', next: '', confirm: '' })
const pwdRules = {
  old: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  next: [{ required: true, message: '请输入新密码', trigger: 'blur' }, { min: 6, max: 32, message: '6-32 位', trigger: 'blur' },
         { validator: (_, v, cb) => (v && v === pwd.old ? cb(new Error('不能与原密码相同')) : cb()), trigger: 'blur' }],
  confirm: [{ validator: (_, v, cb) => (v === pwd.next ? cb() : cb(new Error('两次输入不一致'))), trigger: 'blur' }]
}
const changePwd = async () => {
  const ok = await pwdRef.value.validate().catch(() => false)
  if (!ok) return
  savingPwd.value = true
  try {
    const { data } = await request.put('/auth/password', { oldPassword: pwd.old, newPassword: pwd.next })
    if (data.code !== 200) { ElMessage.error(data.message || '修改失败'); return }
    ElMessage.success('密码已修改，请重新登录')
    clearSession()
    router.replace('/login')
  } catch (e) { ElMessage.error(e.response?.data?.message || '修改失败') }
  finally { savingPwd.value = false }
}

onMounted(() => { loadProfile(); loadNotices() })
</script>

<style scoped>
.profile-grid { display: grid; grid-template-columns: 17rem minmax(0, 1fr); gap: var(--space-5); align-items: start; }
.side { display: grid; justify-items: center; text-align: center; gap: var(--space-2); }
.avatar { width: 6rem; height: 6rem; border-radius: var(--radius-full); display: grid; place-items: center; overflow: hidden;
          font: var(--weight-semibold) var(--text-3xl)/1 var(--font-heading); color: var(--accent-text); border: 1px solid var(--border); }
.avatar img { width: 100%; height: 100%; object-fit: cover; }
.side h3 { font-size: var(--text-xl); margin-top: var(--space-2); }
.facts { display: grid; grid-template-columns: 1fr 1fr; gap: var(--space-3); width: 100%; margin: var(--space-3) 0; padding: var(--space-3) 0;
         border-block: 1px solid var(--border); }
.facts dd { margin: 0; color: var(--text); }
.side-nav { display: grid; width: 100%; gap: var(--space-1); }
.side-link { display: flex; justify-content: space-between; align-items: center; text-align: left; border: 0; background: transparent;
             padding: var(--space-2) var(--space-3); border-radius: var(--radius-sm); font: inherit; font-size: var(--text-sm);
             color: var(--text-muted); cursor: pointer; }
.side-link:hover { background: var(--surface); color: var(--text); }
.side-link[aria-current="page"] { background: var(--accent-soft); color: var(--accent-text); }
.dot { min-width: 1.25rem; padding: 0 6px; border-radius: var(--radius-full); background: var(--danger); color: #fff; font: var(--text-xs)/1.25rem var(--font-mono); }
.content h3 { font-size: var(--text-xl); margin-bottom: var(--space-4); }
.form { max-width: 28rem; }
.avatar-row { display: flex; gap: var(--space-2); }
.hint { font-size: var(--text-xs); color: var(--text-muted); margin: var(--space-1) 0 0; }
.muted { color: var(--text-muted); }
.mono { font-family: var(--font-mono); font-size: var(--text-xs); }
.notice-title { font-weight: var(--weight-medium); }
.notice-time { margin-left: auto; padding-right: var(--space-3); }
.notice-body { white-space: pre-wrap; margin: 0 0 var(--space-2); color: var(--text); }
@media (max-width: 860px) { .profile-grid { grid-template-columns: 1fr; } }
</style>
