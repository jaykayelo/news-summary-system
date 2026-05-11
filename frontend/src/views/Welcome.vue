<template>
  <div class="welcome-container">
    <!-- 顶部欢迎区域 -->
    <div class="welcome-hero">
      <div class="hero-time">{{ currentTime }}</div>
      <h1 class="hero-title">{{ greeting }}，{{ userName }}！</h1>
      <p class="hero-subtitle">
        基于改进 TextRank 算法，为您提供高效、精准的长文本核心内容提取服务。
      </p>
      <div class="hero-actions">
        <el-button type="primary" size="large" class="start-btn" @click="goToHome">
          <el-icon><EditPen /></el-icon> 开始提取摘要
        </el-button>
        <el-button size="large" class="start-btn-outline" @click="$router.push('/history')">
          <el-icon><Clock /></el-icon> 查看历史记录
        </el-button>
      </div>
    </div>

    <!-- 第二行：天气 + 今日提示 -->
    <el-row :gutter="20" class="info-row">
      <el-col :span="12">
        <el-card shadow="hover" class="info-card weather-card">
          <template #header>
            <div class="card-header"><el-icon><Cloudy /></el-icon> 今日天气</div>
          </template>
          <div v-if="weather.loading" class="loading-text">正在获取天气信息...</div>
          <div v-else-if="weather.error" class="error-text">{{ weather.error }}</div>
          <div v-else class="weather-body">
            <div class="weather-main">
              <span class="weather-icon">{{ weather.icon }}</span>
              <span class="weather-temp">{{ weather.temp }}</span>
            </div>
            <div class="weather-desc">{{ weather.desc }}</div>
            <el-row :gutter="12" class="weather-details">
              <el-col :span="8"><div class="wd-item"><label>湿度</label><span>{{ weather.humidity }}</span></div></el-col>
              <el-col :span="8"><div class="wd-item"><label>风速</label><span>{{ weather.wind }}</span></div></el-col>
              <el-col :span="8"><div class="wd-item"><label>体感</label><span>{{ weather.feelsLike }}</span></div></el-col>
            </el-row>
          </div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="hover" class="info-card tip-card">
          <template #header>
            <div class="card-header"><el-icon><Bell /></el-icon> 每日一句</div>
          </template>
          <div class="tip-content">"{{ dailyTip }}"</div>
          <div class="tip-author">— {{ tipAuthor }}</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 系统运行概况统计 -->
    <div class="stat-section">
      <h3 class="section-title"><el-icon><DataAnalysis /></el-icon> 系统运行概况</h3>
      <el-row :gutter="24">
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-icon" style="background: linear-gradient(135deg, #667eea, #764ba2);"><el-icon><Document /></el-icon></div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.totalCount }} <span class="stat-unit">篇</span></div>
              <div class="stat-title">已生成摘要</div>
              <div class="stat-desc">昨日新增 +{{ stats.yesterdayCount || 0 }}</div>
            </div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-icon" style="background: linear-gradient(135deg, #f093fb, #f5576c);"><el-icon><Edit /></el-icon></div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.totalWords.toLocaleString() }} <span class="stat-unit">字</span></div>
              <div class="stat-title">累计处理字数</div>
              <div class="stat-desc">压缩率 {{ stats.avgRatio }}%</div>
            </div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-icon" style="background: linear-gradient(135deg, #4facfe, #00f2fe);"><el-icon><Timer /></el-icon></div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.runningDays }} <span class="stat-unit">天</span></div>
              <div class="stat-title">平稳运行</div>
              <div class="stat-desc">服务状态良好</div>
            </div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-icon" style="background: linear-gradient(135deg, #43e97b, #38f9d7);"><el-icon><User /></el-icon></div>
            <div class="stat-info">
              <div class="stat-value">{{ stats.userCount || '--' }} <span class="stat-unit">人</span></div>
              <div class="stat-title">注册用户</div>
              <div class="stat-desc">活跃使用中</div>
            </div>
          </el-card>
        </el-col>
      </el-row>
    </div>

    <!-- 底部系统公告 -->
    <div class="notice-section" v-if="announcements.length > 0">
      <h3 class="section-title"><el-icon><Notification /></el-icon> 系统公告</h3>
      <el-timeline>
        <el-timeline-item v-for="a in announcements.slice(0, 3)" :key="a.id" :timestamp="a.create_time" placement="top" type="primary">
          <div class="notice-title">{{ a.title }}</div>
          <div class="notice-content">{{ a.content?.substring(0, 80) }}{{ a.content?.length > 80 ? '...' : '' }}</div>
        </el-timeline-item>
      </el-timeline>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, onUnmounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import request from '../utils/request'
import {
  EditPen, Clock, Cloudy, Bell, DataAnalysis, Document, Edit,
  Timer, User, Notification
} from '@element-plus/icons-vue'

const router = useRouter()

// ========== 时间 & 问候 ==========
const now = ref(new Date())
let timeTimer = null

const currentTime = computed(() => {
  const d = now.value
  const w = ['星期日', '星期一', '星期二', '星期三', '星期四', '星期五', '星期六']
  return `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')} ${w[d.getDay()]} ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}:${String(d.getSeconds()).padStart(2,'0')}`
})

const userName = computed(() => localStorage.getItem('user_name') || '用户')

const greeting = computed(() => {
  const h = now.value.getHours()
  if (h < 6) return '夜深了'
  if (h < 9) return '早上好'
  if (h < 12) return '上午好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  if (h < 22) return '晚上好'
  return '夜深了'
})

// ========== 天气（wttr.in 免费接口）==========
const weather = reactive({
  loading: true, error: '', icon: '🌤️', temp: '--', desc: '',
  humidity: '--', wind: '--', feelsLike: '--'
})

const fetchWeather = async () => {
  try {
    // wttr.in 免费 JSON 接口，无需 API key
    const res = await fetch('https://wttr.in/?format=j1', { signal: AbortSignal.timeout(5000) })
    const data = await res.json()
    const c = data.current_condition[0]
    const w = data.weather[0]
    weather.temp = `${c.temp_C}°C`
    weather.desc = c.lang_zh?.[0]?.value || c.weatherDesc[0].value
    weather.humidity = `${c.humidity}%`
    weather.wind = `${c.windspeedKmph} km/h`
    weather.feelsLike = `${c.FeelsLikeC}°C`
    // 简单天气图标映射
    const code = parseInt(c.weatherCode)
    if ([113,116].includes(code)) weather.icon = '☀️'
    else if ([119,122,143,176].includes(code)) weather.icon = '⛅'
    else if ([200,227,230,248,260,263,266,293,296,299,302,305,308,311,314,317,320,323,326,329,332,335,338,350,353,356,359,362,365,368,371,374,377,386,389,392,395].includes(code)) weather.icon = '🌧️'
    else if ([389,392,395].includes(code)) weather.icon = '⛈️'
    else weather.icon = '🌤️'
  } catch (e) {
    // 网络失败时显示默认值
    weather.loading = false
    weather.error = ''
    weather.icon = '🌤️'
    weather.temp = '--°C'
    weather.desc = '暂无法获取天气信息'
    weather.humidity = '--'
    weather.wind = '--'
    weather.feelsLike = '--'
  } finally {
    weather.loading = false
  }
}

// ========== 每日一句 ==========
const tips = [
  { text: '好的摘要能让读者在30秒内掌握文章核心。', author: 'TextRank算法' },
  { text: '文本摘要的本质是信息的压缩与重组。', author: 'NLP研究' },
  { text: '改进的TextRank通过语义相似度提升句子权重准确性。', author: '本系统' },
  { text: '算法压缩率越高，对原文理解要求越深。', author: '经验之谈' },
  { text: '关键词是文章的灵魂，词云是灵魂的可视化。', author: '可视化设计' },
  { text: '好的系统不仅要能用，还要好用。', author: 'UX设计原则' },
  { text: '每一篇新闻背后都有一个值得被快速了解的故事。', author: '新闻摘要' },
  { text: '技术让信息获取更高效，让知识传播更便捷。', author: '本系统愿景' },
]
const dailyTip = ref(tips[0].text)
const tipAuthor = ref(tips[0].author)

// ========== 统计数据 ==========
const stats = ref({
  totalCount: 0, totalWords: 0, runningDays: 1, avgRatio: '0.00', userCount: 0
})

const fetchStats = async () => {
  try {
    const res = await request.get('/summary/stats')
    if (res.data.code === 200) {
      stats.value = res.data.data
    }
  } catch (e) { console.error('获取统计失败:', e) }
}

// ========== 公告 ==========
const announcements = ref([])

const fetchAnnouncements = async () => {
  try {
    const res = await request.get('/announcement/list?status=1')
    if (res.data.code === 200 && res.data.data) {
      announcements.value = Array.isArray(res.data.data) ? res.data.data : (res.data.data.records || [])
    }
  } catch (e) { /* ignore */ }
}

// ========== 跳转 ==========
const goToHome = () => router.push('/home')

// ========== 生命周期 ==========
onMounted(() => {
  timeTimer = setInterval(() => now.value = new Date(), 1000)
  fetchWeather()
  fetchStats()
  fetchAnnouncements()
  // 每日一句：按日期取模
  const dayOffset = Math.floor(Date.now() / 86400000) % tips.length
  dailyTip.value = tips[dayOffset].text
  tipAuthor.value = tips[dayOffset].author
})

onUnmounted(() => {
  if (timeTimer) clearInterval(timeTimer)
})
</script>

<style scoped>
.welcome-container { padding: 20px; max-width: 1200px; margin: 0 auto; }

/* ====== 欢迎横幅 ====== */
.welcome-hero {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-radius: 16px; padding: 40px 40px 32px; color: white; text-align: center;
  margin-bottom: 24px; box-shadow: 0 10px 30px rgba(102,126,234,0.35);
  position: relative; overflow: hidden;
}
.welcome-hero::before {
  content: ''; position: absolute; top: -50%; left: -50%; width: 200%; height: 200%;
  background: radial-gradient(circle at 30% 50%, rgba(255,255,255,0.08) 0%, transparent 50%);
  pointer-events: none;
}
.hero-time {
  font-size: 14px; opacity: 0.85; letter-spacing: 1px; margin-bottom: 12px; font-family: 'Courier New', monospace;
}
.hero-title { font-size: 30px; margin-bottom: 10px; font-weight: 700; }
.hero-subtitle { font-size: 15px; opacity: 0.9; margin-bottom: 28px; }
.hero-actions { display: flex; gap: 16px; justify-content: center; }
.start-btn { font-size: 16px; padding: 12px 32px; border-radius: 10px; }
.start-btn:hover { transform: translateY(-2px); }
.start-btn-outline {
  font-size: 16px; padding: 12px 32px; border-radius: 10px;
  background: rgba(255,255,255,0.15); color: white; border: 1px solid rgba(255,255,255,0.3);
}
.start-btn-outline:hover { background: rgba(255,255,255,0.25); transform: translateY(-2px); }

/* ====== 信息行（天气+每日一句）===== */
.info-row { margin-bottom: 24px; }
.info-card { border-radius: 12px; height: 100%; }
.card-header { display: flex; align-items: center; gap: 6px; font-weight: 600; font-size: 15px; }

.weather-body { padding: 10px 0 4px; }
.weather-main { display: flex; align-items: center; justify-content: center; gap: 16px; margin-bottom: 10px; }
.weather-icon { font-size: 52px; line-height: 1; }
.weather-temp { font-size: 42px; font-weight: 700; color: #303133; }
.weather-desc { text-align: center; font-size: 15px; color: #606266; margin-bottom: 14px; }
.weather-details { margin-top: 8px; }
.wd-item { text-align: center; padding: 8px 0; border-top: 1px solid #f0f0f0; }
.wd-item label { display: block; font-size: 12px; color: #909399; margin-bottom: 4px; }
.wd-item span { font-size: 16px; font-weight: 600; color: #303133; }
.loading-text, .error-text { text-align: center; padding: 30px 0; color: #909399; }

.tip-content { font-size: 18px; color: #303133; line-height: 1.8; text-align: center; padding: 20px 0 8px; font-style: italic; }
.tip-author { text-align: right; font-size: 13px; color: #909399; padding: 8px 16px 0; }

/* ====== 统计区 ====== */
.stat-section { margin-bottom: 24px; }
.section-title { display: flex; align-items: center; gap: 8px; font-size: 18px; color: #333; margin-bottom: 16px; font-weight: 600; border-left: 4px solid #667eea; padding-left: 10px; }
.stat-card { border-radius: 12px; padding: 8px 16px; display: flex; align-items: center; gap: 16px; transition: transform .2s; min-height: 110px; }
.stat-card:hover { transform: translateY(-4px); box-shadow: 0 8px 20px rgba(0,0,0,0.08); }
.stat-icon { width: 56px; height: 56px; border-radius: 14px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.stat-icon .el-icon { color: white; font-size: 26px; }
.stat-info { flex: 1; }
.stat-value { font-size: 28px; font-weight: 700; color: #303133; }
.stat-unit { font-size: 14px; font-weight: normal; color: #909399; }
.stat-title { font-size: 13px; color: #606266; margin: 2px 0; }
.stat-desc { font-size: 11px; color: #67c23a; }

/* ====== 公告 ====== */
.notice-section { margin-bottom: 24px; }
.notice-title { font-weight: 600; color: #303133; font-size: 14px; }
.notice-content { color: #606266; font-size: 13px; margin-top: 4px; line-height: 1.6; }
</style>
