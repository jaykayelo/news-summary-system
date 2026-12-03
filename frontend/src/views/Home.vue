<template>
  <AppShell eyebrow="generate" title="生成摘要">
    <div class="home-grid">
      <section class="jk-card input-card motion-fade-rise" style="--i:1">
        <el-tabs v-model="activeTab">
          <el-tab-pane label="手动输入" name="manual" />
          <el-tab-pane label="上传文件" name="upload" />
          <el-tab-pane label="网址抓取" name="url" />
        </el-tabs>

        <div v-if="activeTab === 'upload'" class="source-box">
          <el-upload drag action="#" :auto-upload="false" :show-file-list="false" :on-change="handleFileChange" accept=".txt,.docx">
            <div class="upload-inner">
              <p class="jk-eyebrow">.txt · .docx · ≤ 5MB</p>
              <p>把文件拖到这里，或<em>点击选择</em></p>
            </div>
          </el-upload>
          <p v-if="uploading" class="source-hint">正在解析文件…</p>
        </div>

        <div v-if="activeTab === 'url'" class="source-box">
          <div class="url-row">
            <el-input v-model="urlInput" placeholder="https://www.xinhuanet.com/…" clearable size="large" @keyup.enter="fetchUrl" />
            <el-button type="primary" size="large" :loading="urlLoading" @click="fetchUrl">抓取正文</el-button>
          </div>
          <p class="source-hint">支持新华网、人民网、央视网、澎湃、网易、腾讯、新浪等。出于安全考虑，不抓取内网地址，HTTPS 证书无效的网站会被拒绝。</p>
        </div>

        <el-form label-position="top" class="text-form">
          <el-form-item label="标题">
            <el-input v-model="title" maxlength="300" placeholder="可选；留空时用正文第一句" />
          </el-form-item>
          <el-form-item label="正文">
            <el-input v-model="text" type="textarea" :rows="14" resize="vertical" placeholder="在这里粘贴新闻正文（50-10000 字）" />
          </el-form-item>
        </el-form>
        <div class="text-meta">
          <span class="jk-tag" :class="{ 'jk-tag--warm': lengthState === 'short' || lengthState === 'long' }">
            {{ text.length }} / {{ MAX_LEN }} 字
          </span>
          <span v-if="category" class="jk-tag jk-tag--ok">类别 · {{ category }}</span>
          <span v-if="sourceNote" class="text-source">{{ sourceNote }}</span>
        </div>
      </section>

      <aside class="side motion-fade-rise" style="--i:2">
        <section class="jk-card">
          <p class="jk-eyebrow">parameters</p>
          <h3 class="side-title">算法参数</h3>
          <div class="param">
            <div class="param-head">
              <span class="param-name">摘要句数
                <ParamTip label="摘要句数说明" text="按得分从高到低取出这么多句，再按原文顺序拼成摘要。句数越大，摘要越长。" />
              </span>
              <span class="mono">{{ params.sentenceCount }}</span>
            </div>
            <el-slider v-model="params.sentenceCount" :min="1" :max="10" :step="1" show-stops />
          </div>
          <div class="param">
            <div class="param-head">
              <span class="param-name">相似度阈值 θ
                <ParamTip label="相似度阈值说明" text="两句按 TF-IDF 余弦相似度比较。只有不低于 θ 的一对才会在句图里连边，并互相传递得分。θ 越高，连上的句子越少。" />
              </span>
              <span class="mono">{{ params.similarityThreshold.toFixed(2) }}</span>
            </div>
            <el-slider v-model="params.similarityThreshold" :min="0" :max="0.5" :step="0.01" />
          </div>
          <div class="param">
            <div class="param-head">
              <span class="param-name">阻尼系数 d
                <ParamTip label="阻尼系数说明" text="迭代时，一句的得分有 d 的比例来自相邻句子，剩下的 1−d 是均匀基础分。d 越大，越看重图里的邻居。默认 0.85。" />
              </span>
              <span class="mono">{{ params.dampingFactor.toFixed(2) }}</span>
            </div>
            <el-slider v-model="params.dampingFactor" :min="0.5" :max="0.99" :step="0.01" />
          </div>
          <div class="param">
            <div class="param-head">
              <span class="param-name">标题句权重
                <ParamTip label="标题句权重说明" text="算法把正文第一句当作标题句。权重大于 1 时，会给这句加上位置分，排序时更占优。默认 ×1.5。" />
              </span>
              <span class="mono">×{{ params.titleWeight.toFixed(1) }}</span>
            </div>
            <el-slider v-model="params.titleWeight" :min="1" :max="3" :step="0.1" />
          </div>
          <div class="param">
            <div class="param-head">
              <span class="param-name">首段 / 末段权重
                <ParamTip label="首段与末段权重说明" text="上面的滑块是首段（第一句除外），下面的滑块是末段。权重大于 1 时，这些位置的句子会加上位置分。默认首段 ×1.3、末段 ×1.1。" />
              </span>
              <span class="mono">×{{ params.firstParaWeight.toFixed(1) }} / ×{{ params.lastParaWeight.toFixed(1) }}</span>
            </div>
            <el-slider v-model="params.firstParaWeight" :min="1" :max="3" :step="0.1" />
            <el-slider v-model="params.lastParaWeight" :min="1" :max="3" :step="0.1" />
          </div>
          <button type="button" class="jk-btn jk-btn--ghost reset" @click="resetParams">恢复论文默认值</button>
        </section>

        <div class="actions">
          <button type="button" class="jk-btn jk-btn--secondary" @click="clearAll">清空</button>
          <button type="button" class="jk-btn jk-btn--primary" :disabled="generating" @click="generate">
            {{ generating ? '生成中…' : '生成摘要' }}
          </button>
        </div>
        <p v-if="generating" class="source-hint">首次生成需要加载分词词典，可能要十几秒。</p>
      </aside>
    </div>
  </AppShell>
</template>

<script setup>
import { ref, reactive, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppShell from '../components/AppShell.vue'
import ParamTip from '../components/ParamTip.vue'
import request from '../utils/request'
import { detectCategory } from '../utils/category'

const MIN_LEN = 50
const MAX_LEN = 10000
const DEFAULTS = { sentenceCount: 3, similarityThreshold: 0.1, dampingFactor: 0.85, titleWeight: 1.5, firstParaWeight: 1.3, lastParaWeight: 1.1 }

const router = useRouter()
const activeTab = ref('manual')
const title = ref('')
const text = ref('')
const sourceNote = ref('')
const params = reactive({ ...DEFAULTS })
const generating = ref(false)
const uploading = ref(false)
const urlInput = ref('')
const urlLoading = ref(false)

const category = computed(() => detectCategory(text.value))
const lengthState = computed(() => text.value.length < MIN_LEN ? 'short' : text.value.length > MAX_LEN ? 'long' : 'ok')
const resetParams = () => Object.assign(params, DEFAULTS)

const fill = (data, note) => {
  text.value = data.content || ''
  if (data.title) title.value = data.title
  sourceNote.value = note
  activeTab.value = 'manual'
}

const handleFileChange = async file => {
  const name = file.name.toLowerCase()
  if (!name.endsWith('.txt') && !name.endsWith('.docx')) { ElMessage.warning('只支持 .txt 和 .docx'); return }
  if (file.size > 5 * 1024 * 1024) { ElMessage.warning('文件不能超过 5MB'); return }
  const fd = new FormData()
  fd.append('file', file.raw)
  uploading.value = true
  try {
    const { data } = await request.post('/fetch/file', fd)
    if (data.code !== 200) { ElMessage.error(data.message || '解析失败'); return }
    fill(data.data, `来自文件 ${file.name}` + (data.data.truncated ? '（超过 10000 字，已截取前 10000 字）' : ''))
    ElMessage.success('文件已解析，请确认正文后生成')
  } catch (e) {
    ElMessage.error(e.response?.data?.message || '文件上传失败')
  } finally {
    uploading.value = false
  }
}

const fetchUrl = async () => {
  const url = urlInput.value.trim()
  if (!url) { ElMessage.warning('请输入网址'); return }
  urlLoading.value = true
  try {
    const { data } = await request.post('/fetch/url', { url }, { timeout: 30000 })
    if (data.code !== 200) { ElMessage.error(data.message || '抓取失败'); return }
    const content = data.data.content || ''
    fill({ title: data.data.title, content: content.slice(0, MAX_LEN) },
         `来自 ${new URL(data.data.url).hostname}` + (content.length > MAX_LEN ? '（已截取前 10000 字）' : ''))
    ElMessage.success(`已抓取 ${content.length} 字`)
  } catch (e) {
    ElMessage.error(e.response?.data?.message || '抓取失败，请手动复制正文')
  } finally {
    urlLoading.value = false
  }
}

const clearAll = () => {
  if (!text.value && !title.value) return
  ElMessageBox.confirm('清空标题和正文？', '清空', { confirmButtonText: '清空', cancelButtonText: '取消', type: 'warning' })
    .then(() => { text.value = ''; title.value = ''; sourceNote.value = ''; urlInput.value = '' })
    .catch(() => {})
}

const generate = async () => {
  if (lengthState.value === 'short') { ElMessage.warning(`正文至少 ${MIN_LEN} 字`); return }
  if (lengthState.value === 'long') { ElMessage.warning(`正文最多 ${MAX_LEN} 字`); return }
  generating.value = true
  try {
    try {
      const chk = await request.post('/banned-word/check', { text: text.value })
      const words = chk.data.code === 200 ? chk.data.data || [] : []
      if (words.length) {
        await ElMessageBox.alert(`正文包含 ${words.length} 个违禁词：${words.join('、')}。请修改后再提交。`, '发现违禁词',
          { confirmButtonText: '知道了', type: 'warning' }).catch(() => {})
        return
      }
    } catch { /* 检测接口不可用时不阻断生成 */ }

    const { data } = await request.post('/summary/generate', {
      title: title.value.trim(),
      text: text.value,
      ...params,
      category: category.value || '时政'
    }, { timeout: 90000 })
    if (data.code !== 200) { ElMessage.error(data.message || '生成失败'); return }
    ElMessage.success('摘要已生成')
    router.push({ path: '/summary', query: { id: data.data.recordId } })
  } catch (e) {
    ElMessage.error(e.response?.data?.message || '生成失败，请稍后重试')
  } finally {
    generating.value = false
  }
}
</script>

<style scoped>
.home-grid { display: grid; grid-template-columns: minmax(0, 1fr) 20rem; gap: var(--space-5); align-items: start; }
.input-card { padding: var(--space-5) var(--space-5) var(--space-4); }
.source-box { margin-bottom: var(--space-4); }
.upload-inner { padding: var(--space-5) 0; color: var(--text-muted); }
.upload-inner p { margin: var(--space-1) 0; }
.upload-inner em { color: var(--accent-text); font-style: normal; }
.url-row { display: flex; gap: var(--space-3); }
.url-row :deep(.el-input) { flex: 1; }
.source-hint { font-size: var(--text-xs); color: var(--text-muted); margin: var(--space-2) 0 0; }
.text-form :deep(.el-textarea__inner) { font-size: var(--text-base); line-height: var(--leading-body); }
.text-meta { display: flex; gap: var(--space-2); align-items: center; flex-wrap: wrap; }
.text-source { font-size: var(--text-xs); color: var(--text-muted); }
.side { display: grid; gap: var(--space-4); position: sticky; top: calc(var(--nav-h) + var(--space-4)); }
.side-title { font-size: var(--text-xl); margin: var(--space-1) 0 var(--space-4); }
.param { margin-bottom: var(--space-3); }
.param-head { display: flex; justify-content: space-between; align-items: center; gap: var(--space-2);
              font-size: var(--text-sm); color: var(--text-muted); }
.param-name { display: inline-flex; align-items: center; min-width: 0; }
.mono { font-family: var(--font-mono); color: var(--text); }
.reset { width: 100%; }
.actions { display: grid; grid-template-columns: 1fr 2fr; gap: var(--space-3); }
@media (max-width: 960px) {
  .home-grid { grid-template-columns: 1fr; }
  .side { position: static; }
}
</style>
