<template>
  <AppShell eyebrow="result" :title="model ? (model.title || '摘要结果') : '摘要结果'"
            :lead="model ? leadText : ''">
    <template #actions v-if="model">
      <button type="button" class="jk-btn jk-btn--primary" @click="copySummary">复制摘要</button>
      <button type="button" class="jk-btn jk-btn--secondary" @click="exportTxt">导出 TXT</button>
      <button type="button" class="jk-btn jk-btn--secondary" @click="exportWord">导出 Word</button>
      <button type="button" class="jk-btn jk-btn--ghost" @click="router.push('/home')">再生成一篇</button>
    </template>

    <div v-if="loading" class="state jk-card"><p class="jk-eyebrow motion-breathe">loading</p><p>正在读取摘要记录…</p></div>
    <div v-else-if="error" class="state jk-card">
      <p class="jk-eyebrow">not found</p>
      <p>{{ error }}</p>
      <button type="button" class="jk-btn jk-btn--secondary" @click="router.push('/history')">去历史记录</button>
    </div>

    <template v-else-if="model">
      <section class="stats motion-fade-rise" style="--i:1">
        <div v-for="s in statItems" :key="s.label" class="stat jk-card">
          <p class="jk-eyebrow">{{ s.label }}</p>
          <p class="stat__value">{{ s.value }}</p>
        </div>
      </section>

      <div class="result-grid">
        <section class="jk-card summary-card motion-fade-rise" style="--i:2">
          <div class="card-head">
            <h3>摘要</h3>
            <span v-if="model.category" class="jk-tag">{{ model.category }}</span>
          </div>
          <ol v-if="model.summarySentences.length" class="summary-list">
            <li v-for="s in model.summarySentences" :key="s.index">
              <span>{{ s.text }}</span>
              <span class="sent-ref">S{{ s.index + 1 }}</span>
            </li>
          </ol>
          <p v-else class="summary-plain">{{ model.summaryText }}</p>

          <div v-if="model.keywords.length" class="keywords">
            <p class="jk-eyebrow">keywords</p>
            <div class="kw-list">
              <span v-for="k in model.keywords.slice(0, 12)" :key="k.word" class="jk-tag jk-tag--warm">
                {{ k.word }}<template v-if="k.weight !== null"> · {{ Math.round(k.weight * 100) }}</template>
              </span>
            </div>
          </div>

          <div class="rating">
            <p class="jk-eyebrow">your rating</p>
            <div class="rating-row">
              <el-rate v-model="score" :disabled="savingScore" @change="saveScore" />
              <span class="rating-hint">{{ score ? ['很差', '较差', '一般', '满意', '非常满意'][score - 1] : '给这次摘要打个分' }}</span>
            </div>
          </div>
        </section>

        <section class="jk-card original-card motion-fade-rise" style="--i:3">
          <div class="card-head">
            <h3>原文</h3>
            <el-switch v-model="highlight" active-text="标出入选句" :disabled="!model.hasVisualization" />
          </div>
          <div class="original-text">
            <template v-if="highlight && model.hasVisualization">
              <template v-for="(seg, i) in segments" :key="i">
                <mark v-if="seg.mark" class="hl" :data-order="seg.order">{{ seg.text }}</mark>
                <template v-else>{{ seg.text }}</template>
              </template>
            </template>
            <template v-else>{{ model.originalText }}</template>
          </div>
        </section>
      </div>

      <section class="jk-card viz-card motion-fade-rise" style="--i:4">
        <div class="card-head">
          <h3>算法过程</h3>
          <span class="jk-eyebrow">数据来自生成时保存的算法输出</span>
        </div>
        <div v-if="!model.hasVisualization" class="viz-empty">
          <p class="jk-eyebrow">no data</p>
          <p>这条记录生成于旧版本，当时没有保存句子得分和相似度矩阵，所以这里不显示图表。重新生成一次即可看到完整过程。</p>
        </div>
        <template v-else>
          <p v-if="!model.ranked" class="viz-note">正文句子数不超过目标句数，全部句子直接入选，没有经过 TextRank 排序，下面的得分不具参考意义。</p>
          <el-tabs v-model="tab">
            <el-tab-pane label="句子得分" name="weight" />
            <el-tab-pane label="相似度热力图" name="heatmap" :disabled="!model.matrix" />
            <el-tab-pane label="句子关系图" name="network" :disabled="!model.matrix" />
            <el-tab-pane label="关键词" name="wordcloud" :disabled="!model.keywords.length" />
          </el-tabs>
          <div ref="chartEl" class="chart"></div>
          <p class="chart-caption">{{ captions[tab] }}</p>
        </template>
      </section>
    </template>
  </AppShell>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import 'echarts-wordcloud'
import AppShell from '../components/AppShell.vue'
import request from '../utils/request'
import { normalizeSummary, highlightSegments } from '../utils/summary'

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const error = ref('')
const model = ref(null)
const highlight = ref(true)
const tab = ref('weight')
const chartEl = ref(null)
const score = ref(0)
const savingScore = ref(false)
let chart = null

const captions = {
  weight: '每个句子的 TextRank 最终得分（已融合位置权重）。瑠璃色为入选摘要的句子。',
  heatmap: '句子两两之间的 TF-IDF 余弦相似度，颜色越深越相似；对角线为句子自身。',
  network: '节点大小表示句子得分，连线表示相似度达到阈值 θ 的句子对，线越粗越相似。',
  wordcloud: '关键词按权重排列，字越大权重越高。'
}

const segments = computed(() => model.value ? highlightSegments(model.value.originalText, model.value.sentences) : [])
const fmt = (v, suffix = '') => (v === null || v === undefined ? '—' : `${v}${suffix}`)
const statItems = computed(() => {
  const s = model.value.stats
  return [
    { label: '原文字数', value: fmt(s.originalLength) },
    { label: '摘要字数', value: fmt(s.summaryLength) },
    { label: '压缩率', value: fmt(s.compressionRatio, '%') },
    { label: '句子总数', value: fmt(s.totalSentences) },
    { label: '迭代次数', value: fmt(s.iterations) },
    { label: '耗时', value: fmt(model.value.processTime, ' ms') }
  ]
})
const leadText = computed(() => {
  const m = model.value
  const parts = []
  if (m.createTime) parts.push(`生成于 ${String(m.createTime).replace('T', ' ').slice(0, 16)}`)
  if (m.params) parts.push(`θ=${m.params.similarity_threshold} · d=${m.params.damping_factor} · 标题×${m.params.title_weight}`)
  return parts.join(' · ')
})

const load = async () => {
  const id = route.query.id
  loading.value = true
  error.value = ''
  if (!id) { error.value = '没有指定摘要记录。'; loading.value = false; return }
  try {
    const { data } = await request.get(`/summary/${encodeURIComponent(id)}`)
    if (data.code !== 200) { error.value = data.message || '记录不存在'; return }
    model.value = normalizeSummary(data.data)
    score.value = model.value.score || 0
    tab.value = 'weight'
  } catch (e) {
    error.value = e.response?.data?.message || '读取失败'
  } finally {
    loading.value = false
  }
  await nextTick()
  render()
}

// ---------- 图表：颜色全部取自设计 token，跟随亮/暗主题 ----------
const css = name => getComputedStyle(document.documentElement).getPropertyValue(name).trim()
const palette = () => ({
  accent: css('--indigo-9'), accentSoft: css('--indigo-6'), muted: css('--sand-8'), text: css('--sand-12'),
  textMuted: css('--sand-11'), grid: css('--sand-5'), bg: css('--sand-1'), warm: css('--amber-9'),
  ramp: [css('--sand-2'), css('--indigo-4'), css('--indigo-7'), css('--indigo-9'), css('--indigo-12')],
  mono: css('--font-mono') || 'monospace'
})
const short = (t, n = 28) => (t.length > n ? t.slice(0, n) + '…' : t)

const render = () => {
  if (!model.value || !model.value.hasVisualization || !chartEl.value) return
  if (!chart) chart = echarts.init(chartEl.value, null, { renderer: 'canvas' })
  chart.clear()
  const p = palette()
  const m = model.value
  const base = { textStyle: { fontFamily: css('--font-sans'), color: p.textMuted }, animationDuration: 500 }
  const tip = { backgroundColor: p.bg, borderColor: p.grid, textStyle: { color: p.text }, extraCssText: 'max-width:360px;white-space:normal' }

  if (tab.value === 'weight') {
    chart.setOption({
      ...base,
      tooltip: { ...tip, trigger: 'axis', axisPointer: { type: 'shadow' },
        formatter: ps => { const s = m.sentences[ps[0].dataIndex]; return `S${s.index + 1} · 得分 ${s.score ?? '—'}<br>${short(s.text, 80)}` } },
      grid: { left: 48, right: 16, top: 16, bottom: 36 },
      xAxis: { type: 'category', data: m.sentences.map(s => `S${s.index + 1}`), axisLine: { lineStyle: { color: p.grid } },
               axisLabel: { fontFamily: p.mono } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: p.grid } }, axisLabel: { fontFamily: p.mono } },
      series: [{ type: 'bar', barMaxWidth: 28,
        data: m.sentences.map(s => ({ value: s.score, itemStyle: { color: s.selected ? p.accent : p.muted, borderRadius: [4, 4, 0, 0] } })) }]
    })
  } else if (tab.value === 'heatmap' && m.matrix) {
    const values = m.matrix.cells.filter(c => c[0] !== c[1]).map(c => c[2])
    chart.setOption({
      ...base,
      tooltip: { ...tip, formatter: x => `${m.matrix.labels[x.value[0]]} × ${m.matrix.labels[x.value[1]]}：${x.value[2]}` },
      grid: { left: 56, right: 24, top: 16, bottom: 72 },
      xAxis: { type: 'category', data: m.matrix.labels, axisLabel: { fontFamily: p.mono }, splitArea: { show: false } },
      yAxis: { type: 'category', data: m.matrix.labels, axisLabel: { fontFamily: p.mono } },
      visualMap: { min: 0, max: Math.max(0.01, ...values), calculable: true, orient: 'horizontal', left: 'center', bottom: 8,
                   inRange: { color: p.ramp }, textStyle: { color: p.textMuted, fontFamily: p.mono } },
      series: [{ type: 'heatmap', data: m.matrix.cells, itemStyle: { borderColor: p.bg, borderWidth: 1 } }]
    })
  } else if (tab.value === 'network' && m.matrix) {
    const theta = Number(m.params?.similarity_threshold ?? 0.1)
    const maxScore = Math.max(...m.sentences.map(s => s.score || 0), 1e-6)
    const byIndex = new Map(m.sentences.map(s => [s.index, s]))
    const nodes = m.matrix.labels.map((label, i) => {
      const s = byIndex.get(i)
      return { id: String(i), name: label, value: s?.score ?? 0, symbolSize: 14 + 30 * ((s?.score || 0) / maxScore),
               itemStyle: { color: s?.selected ? p.accent : p.muted }, label: { show: true, fontFamily: p.mono, color: p.text },
               tooltipText: s ? short(s.text, 80) : '' }
    })
    const links = m.matrix.cells.filter(([i, j, v]) => i < j && v >= theta && v > 0)
      .map(([i, j, v]) => ({ source: String(i), target: String(j), value: v, lineStyle: { width: 1 + 5 * v, color: p.accentSoft, opacity: 0.7 } }))
    chart.setOption({
      ...base,
      tooltip: { ...tip, formatter: x => x.dataType === 'edge' ? `相似度 ${x.data.value}` : `${x.data.name} · 得分 ${x.data.value}<br>${x.data.tooltipText}` },
      series: [{ type: 'graph', layout: 'force', roam: true, draggable: true, data: nodes, links,
                 force: { repulsion: 220, edgeLength: [60, 160] }, emphasis: { focus: 'adjacency' } }]
    })
  } else if (tab.value === 'wordcloud' && m.keywords.length) {
    const colors = [p.accent, css('--indigo-11'), css('--amber-11'), css('--jade-11'), p.text]
    chart.setOption({
      ...base,
      tooltip: { ...tip, formatter: x => `${x.name}${x.value != null ? ' · ' + x.value : ''}` },
      series: [{ type: 'wordCloud', shape: 'circle', gridSize: 10, sizeRange: [14, 48], rotationRange: [0, 0],
                 textStyle: { fontFamily: css('--font-sans'), fontWeight: 600, color: () => colors[Math.floor(Math.random() * colors.length)] },
                 data: m.keywords.map((k, i) => ({ name: k.word, value: k.weight ?? (m.keywords.length - i) })) }]
    })
  }
}

watch(tab, () => nextTick(render))
watch(() => route.query.id, load)
const onResize = () => chart && chart.resize()
const themeObserver = new MutationObserver(() => nextTick(render))

onMounted(() => {
  load()
  window.addEventListener('resize', onResize)
  themeObserver.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] })
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  themeObserver.disconnect()
  if (chart) { chart.dispose(); chart = null }
})

// ---------- 评分 / 复制 / 导出 ----------
const saveScore = async v => {
  if (!v || !model.value?.id) return
  savingScore.value = true
  try {
    const { data } = await request.put('/history/score', null, { params: { id: model.value.id, score: v } })
    if (data.code === 200) ElMessage.success('评分已保存')
    else ElMessage.error(data.message || '评分失败')
  } catch {
    ElMessage.error('评分失败')
  } finally {
    savingScore.value = false
  }
}

const summaryPlain = () => model.value.summarySentences.length
  ? model.value.summarySentences.map(s => s.text).join('')
  : model.value.summaryText

const copySummary = async () => {
  try { await navigator.clipboard.writeText(summaryPlain()); ElMessage.success('已复制') }
  catch { ElMessage.error('复制失败，请手动选择文字') }
}

const download = (blob, name) => {
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = name
  a.click()
  setTimeout(() => URL.revokeObjectURL(a.href), 1000)
}
const fileBase = () => (model.value.title || '新闻摘要').replace(/[\\/:*?"<>|]/g, '_').slice(0, 40)

const exportTxt = async () => {
  try {
    const { data } = await request.get(`/summary/${model.value.id}/export/txt`)
    if (data.code !== 200) { ElMessage.error(data.message || '导出失败'); return }
    download(new Blob([data.data], { type: 'text/plain;charset=utf-8' }), `${fileBase()}.txt`)
  } catch { ElMessage.error('导出失败') }
}

const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]))
const exportWord = () => {
  const m = model.value
  const html = `<html xmlns:o="urn:schemas-microsoft-com:office:office" xmlns:w="urn:schemas-microsoft-com:office:word"><head><meta charset="utf-8"><title>${esc(m.title)}</title></head>
<body style="font-family:'Microsoft YaHei',sans-serif;line-height:1.8"><h1 style="font-size:18pt">${esc(m.title || '新闻摘要')}</h1>
<p style="color:#63635e">${esc(leadText.value)}</p><h2 style="font-size:14pt">摘要</h2><p>${esc(summaryPlain())}</p>
${m.keywords.length ? `<p><b>关键词：</b>${esc(m.keywords.map(k => k.word).join('、'))}</p>` : ''}
<h2 style="font-size:14pt">原文</h2>${m.originalText.split('\n').map(l => `<p>${esc(l)}</p>`).join('')}</body></html>`
  download(new Blob(['\ufeff' + html], { type: 'application/msword' }), `${fileBase()}.doc`)
}
</script>

<style scoped>
.state { display: grid; gap: var(--space-3); justify-items: start; }
.stats { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: var(--space-3); margin-bottom: var(--space-5); }
.stat { padding: var(--space-4); }
.stat__value { margin: var(--space-1) 0 0; font: var(--weight-semibold) var(--text-2xl)/1.2 var(--font-mono); color: var(--text); }
.result-grid { display: grid; grid-template-columns: minmax(0, 6fr) minmax(0, 5fr); gap: var(--space-5); margin-bottom: var(--space-5); }
.card-head { display: flex; align-items: center; justify-content: space-between; gap: var(--space-3); margin-bottom: var(--space-4); flex-wrap: wrap; }
.card-head h3 { font-size: var(--text-xl); }
.summary-list { margin: 0; padding-left: 1.4em; display: grid; gap: var(--space-3); font-size: var(--text-lg); line-height: var(--leading-body); }
.summary-list li::marker { font-family: var(--font-mono); color: var(--accent-text); }
.sent-ref { margin-left: var(--space-2); font: var(--text-xs) var(--font-mono); color: var(--text-faint); }
.summary-plain { font-size: var(--text-lg); margin: 0; }
.keywords, .rating { margin-top: var(--space-5); padding-top: var(--space-4); border-top: 1px solid var(--border); }
.kw-list { display: flex; flex-wrap: wrap; gap: var(--space-2); margin-top: var(--space-2); }
.rating-row { display: flex; align-items: center; gap: var(--space-3); margin-top: var(--space-1); }
.rating-hint { font-size: var(--text-sm); color: var(--text-muted); }
.original-text { white-space: pre-wrap; color: var(--text-muted); max-height: 34rem; overflow: auto; font-size: var(--text-sm); line-height: var(--leading-body); }
.hl { background: var(--accent-soft); color: var(--text); border-radius: var(--radius-xs); padding: 0 2px; box-decoration-break: clone; }
.hl::before { content: attr(data-order); font: var(--text-xs) var(--font-mono); color: var(--accent-text); margin-right: 2px; vertical-align: super; }
.viz-empty, .viz-note { color: var(--text-muted); background: var(--surface); border-radius: var(--radius-md); padding: var(--space-4); margin: 0 0 var(--space-4); }
.viz-note { color: var(--warm-text); background: var(--warm-soft); font-size: var(--text-sm); }
.chart { height: 26rem; width: 100%; }
.chart-caption { font-size: var(--text-xs); color: var(--text-muted); margin: var(--space-2) 0 0; }
@media (max-width: 1000px) {
  .stats { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .result-grid { grid-template-columns: 1fr; }
}
</style>
