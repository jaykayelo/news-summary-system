<template>
  <AppShell>
    <section class="hero jk-card--grain motion-fade-rise">
      <div class="hero-inner">
        <p class="jk-eyebrow mono-time">{{ currentTime }}</p>
        <h1 class="motion-ink-bleed">{{ greeting }}，{{ name }}</h1>
        <p class="hero-lead">改进 TextRank：分词、TF-IDF 建图、融合标题与首末段的位置权重，迭代排序后按原文顺序取出关键句。</p>
        <div class="hero-actions">
          <router-link class="jk-btn jk-btn--primary" to="/home">开始生成摘要</router-link>
          <router-link class="jk-btn jk-btn--secondary" to="/history">查看历史记录</router-link>
        </div>
      </div>
    </section>

    <section class="stats">
      <div v-for="(s, i) in statCards" :key="s.label" class="jk-card stat motion-fade-rise" :style="{ '--i': i + 1 }">
        <p class="jk-eyebrow">{{ s.eyebrow }}</p>
        <p class="stat-value">{{ s.value }}<span class="stat-unit">{{ s.unit }}</span></p>
        <p class="stat-label">{{ s.label }}<span v-if="s.note" class="stat-note"> · {{ s.note }}</span></p>
      </div>
    </section>

    <div class="row">
      <section class="jk-card motion-fade-rise" style="--i:5">
        <p class="jk-eyebrow">announcements</p>
        <h3 class="block-title">系统公告</h3>
        <p v-if="!announcements.length" class="muted">暂时没有公告。</p>
        <ul v-else class="notice-list">
          <li v-for="a in announcements.slice(0, 4)" :key="a.id">
            <div class="notice-head"><span class="notice-title">{{ a.title }}</span>
              <span class="mono muted">{{ (a.createTime || '').slice(0, 10) }}</span></div>
            <p class="notice-body">{{ excerpt(a.content) }}</p>
          </li>
        </ul>
      </section>

      <section class="side-col">
        <div class="jk-card motion-fade-rise" style="--i:6">
          <p class="jk-eyebrow">weather</p>
          <h3 class="block-title">今日天气</h3>
          <p v-if="weather.loading" class="muted">读取中…</p>
          <p v-else-if="weather.error" class="muted">{{ weather.error }}</p>
          <div v-else class="weather">
            <p class="weather-temp">{{ weather.temp }}</p>
            <p class="muted">{{ weather.desc }} · 湿度 {{ weather.humidity }} · 体感 {{ weather.feelsLike }}</p>
          </div>
        </div>
        <div class="jk-card quote motion-fade-rise" style="--i:7">
          <p class="jk-eyebrow">daily</p>
          <p class="quote-text">「{{ tip.text }}」</p>
          <p class="muted mono">— {{ tip.author }}</p>
        </div>
      </section>
    </div>
  </AppShell>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue'
import AppShell from '../components/AppShell.vue'
import request from '../utils/request'

const now = ref(new Date())
let timer = null
const pad = n => String(n).padStart(2, '0')
const currentTime = computed(() => {
  const d = now.value
  const w = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()]
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} 周${w} ${pad(d.getHours())}:${pad(d.getMinutes())}`
})
const name = computed(() => localStorage.getItem('user_nickname') || localStorage.getItem('user_name') || '你')
const greeting = computed(() => {
  const h = now.value.getHours()
  return h < 6 ? '夜深了' : h < 9 ? '早上好' : h < 12 ? '上午好' : h < 14 ? '中午好' : h < 18 ? '下午好' : h < 22 ? '晚上好' : '夜深了'
})

const stats = ref(null)
const statCards = computed(() => {
  const s = stats.value || {}
  const n = v => (v === undefined || v === null ? '—' : Number(v).toLocaleString())
  return [
    { eyebrow: 'summaries', label: '已生成摘要', value: n(s.totalCount), unit: ' 篇', note: s.yesterdayCount != null ? `昨日 +${s.yesterdayCount}` : '' },
    { eyebrow: 'characters', label: '累计处理字数', value: n(s.totalWords), unit: ' 字' },
    { eyebrow: 'compression', label: '平均压缩率', value: s.avgRatio ?? '—', unit: '%' },
    { eyebrow: 'users', label: '注册用户', value: n(s.userCount), unit: ' 人' }
  ]
})

const announcements = ref([])
const excerpt = c => { const t = c ? String(c).replace(/<[^>]+>/g, '') : ''; return t.length > 90 ? t.slice(0, 90) + '…' : t }

const weather = reactive({ loading: true, error: '', temp: '', desc: '', humidity: '', feelsLike: '' })
const fetchWeather = async () => {
  try {
    // wttr.in：浏览器直接请求的公开天气接口，失败不影响其他功能
    const res = await fetch('https://wttr.in/?format=j1', { signal: AbortSignal.timeout(5000) })
    const c = (await res.json()).current_condition[0]
    Object.assign(weather, { temp: `${c.temp_C}°C`, desc: c.lang_zh?.[0]?.value || c.weatherDesc[0].value,
                             humidity: `${c.humidity}%`, feelsLike: `${c.FeelsLikeC}°C` })
  } catch {
    weather.error = '暂时无法获取天气'
  } finally {
    weather.loading = false
  }
}

const tips = [
  { text: '好的摘要能让读者在 30 秒内掌握文章核心。', author: 'TextRank' },
  { text: '文本摘要的本质是信息的压缩与重组。', author: 'NLP' },
  { text: '位置权重让标题和导语更容易被选中，这是新闻文体的规律。', author: '本系统' },
  { text: '关键词是文章的骨架，摘要是它的血肉。', author: '可视化' },
  { text: '好的系统不仅要能用，还要好用。', author: 'UX' }
]
const tip = tips[Math.floor(Date.now() / 86400000) % tips.length]

onMounted(async () => {
  timer = setInterval(() => (now.value = new Date()), 30000)
  fetchWeather()
  request.get('/summary/stats').then(({ data }) => { if (data.code === 200) stats.value = data.data }).catch(() => {})
  request.get('/announcement/list').then(({ data }) => { if (data.code === 200) announcements.value = data.data || [] }).catch(() => {})
})
onUnmounted(() => clearInterval(timer))
</script>

<style scoped>
.hero { position: relative; overflow: hidden; border: 1px solid var(--border); border-radius: var(--radius-xl);
        padding: var(--space-8) var(--space-7); margin-bottom: var(--space-5); }
.hero-inner { position: relative; z-index: 1; display: grid; gap: var(--space-3); max-width: 44rem; }
.hero h1 { font-size: var(--text-4xl); }
.hero-lead { color: var(--text-muted); font-size: var(--text-lg); margin: 0; }
.hero-actions { display: flex; gap: var(--space-3); flex-wrap: wrap; margin-top: var(--space-3); }
.mono-time { text-transform: none; }
.stats { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: var(--space-4); margin-bottom: var(--space-5); }
.stat-value { margin: var(--space-2) 0 0; font: var(--weight-semibold) var(--text-3xl)/1.1 var(--font-mono); color: var(--text); }
.stat-unit { font-size: var(--text-sm); color: var(--text-muted); font-family: var(--font-sans); }
.stat-label { margin: var(--space-1) 0 0; color: var(--text-muted); font-size: var(--text-sm); }
.stat-note { color: var(--success-text); }
.row { display: grid; grid-template-columns: minmax(0, 3fr) minmax(0, 2fr); gap: var(--space-4); }
.side-col { display: grid; gap: var(--space-4); align-content: start; }
.block-title { font-size: var(--text-xl); margin: var(--space-1) 0 var(--space-3); }
.notice-list { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--space-3); }
.notice-list li { padding-bottom: var(--space-3); border-bottom: 1px solid var(--border); }
.notice-list li:last-child { border-bottom: 0; padding-bottom: 0; }
.notice-head { display: flex; justify-content: space-between; gap: var(--space-3); }
.notice-title { font-weight: var(--weight-medium); }
.notice-body { margin: var(--space-1) 0 0; color: var(--text-muted); font-size: var(--text-sm); }
.weather-temp { margin: 0; font: var(--weight-semibold) var(--text-3xl)/1.1 var(--font-mono); }
.quote-text { font-size: var(--text-lg); margin: var(--space-2) 0; }
.muted { color: var(--text-muted); margin: 0; }
.mono { font-family: var(--font-mono); font-size: var(--text-xs); }
@media (max-width: 960px) {
  .stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .row { grid-template-columns: 1fr; }
  .hero { padding: var(--space-7) var(--space-5); }
}
</style>
