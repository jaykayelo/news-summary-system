<template>
  <div class="summary-page">

    <!-- 🌟 进度动画遮罩 -->
    <div v-if="loading" class="progress-overlay">
      <div class="progress-card">
        <div class="progress-icon"><el-icon :size="48" color="#409eff"><Loading /></el-icon></div>
        <h3>正在执行 TextRank 算法</h3>
        <div class="progress-steps">
          <div class="progress-step" :class="{ active: progressStep >= 1, done: progressStep > 1 }">
            <div class="step-dot">1</div><span>文本分词</span>
          </div>
          <div class="progress-line" :class="{ active: progressStep > 1 }"></div>
          <div class="progress-step" :class="{ active: progressStep >= 2, done: progressStep > 2 }">
            <div class="step-dot">2</div><span>构建相似度矩阵</span>
          </div>
          <div class="progress-line" :class="{ active: progressStep > 2 }"></div>
          <div class="progress-step" :class="{ active: progressStep >= 3, done: progressStep > 3 }">
            <div class="step-dot">3</div><span>迭代计算权重</span>
          </div>
          <div class="progress-line" :class="{ active: progressStep > 3 }"></div>
          <div class="progress-step" :class="{ active: progressStep >= 4 }">
            <div class="step-dot">4</div><span>抽取关键句</span>
          </div>
        </div>
        <p class="progress-tip">{{ progressTips[progressStep - 1] || '处理中...' }}</p>
      </div>
    </div>

    <div class="top-nav">
      <h2>摘要生成结果</h2>
      <div class="nav-buttons">
        <el-button round size="small" @click="router.push('/history')"><el-icon><Clock /></el-icon> 历史记录</el-button>
        <el-button v-if="isAdminUser" round size="small" type="warning" plain @click="router.push('/admin')"><el-icon><Setting /></el-icon> 管理后台</el-button>
        <el-button type="primary" :icon="ArrowLeft" @click="goBack" round>返回首页</el-button>
      </div>
    </div>

    <el-row :gutter="20" class="main-content">

      <el-col :span="8">
        <el-card class="box-card full-height">
          <template #header>
            <div class="card-header">
              <el-icon><Document /></el-icon><span>原文内容</span>
              <el-switch v-model="showHighlight" inactive-text="原文" active-text="高亮" size="small" style="margin-left:auto" />
            </div>
          </template>
          <!-- 🌟 高亮模式：被选中的句子用颜色标记 -->
          <div v-if="showHighlight && result?.sentences" class="text-display highlight-mode" v-html="highlightedOriginalText"></div>
          <!-- 🌟 原文模式：纯文本 -->
          <div v-else class="text-display">{{ origText || '暂无原文' }}</div>
          <div class="card-footer">
            <el-icon><EditPen /></el-icon> 总字数: {{ origText.length }} &nbsp;&nbsp;|&nbsp;&nbsp;
            <el-icon><ChatLineSquare /></el-icon> 句子数: {{ originalSentenceCount }}
            <span v-if="showHighlight && result?.sentences" class="highlight-legend">
              <span class="legend-dot selected"></span>已选入摘要
              <span class="legend-dot normal"></span>未选中
            </span>
          </div>
        </el-card>
      </el-col>

      <el-col :span="8">
        <el-card class="box-card full-height">
          <template #header>
            <div class="card-header"><el-icon><Tickets /></el-icon><span>生成摘要</span></div>
          </template>

          <div class="meta-panel" v-if="result">
            <div class="meta-row">
              <span><el-icon><DocumentCopy /></el-icon> 摘要长度: {{ summaryLength }}字</span>
              <span class="compression-text">压缩比: {{ compressionRatio }}%</span>
            </div>
            <div class="meta-row meta-time"><span><el-icon><Timer /></el-icon> 生成时间: {{ generateTime }}</span></div>
          </div>

          <!-- 🌟 关键词标签展示 -->
          <div class="keyword-panel" v-if="extractedKeywords.length > 0">
            <div class="kw-title"><el-icon><Collection /></el-icon> 关键词提取</div>
            <div class="kw-tags">
              <el-tag v-for="(kw, idx) in extractedKeywords" :key="idx"
                :type="['','success','warning','danger','info'][idx % 5]"
                effect="plain" round size="small" class="kw-tag">
                {{ typeof kw === 'string' ? kw : (kw.word || kw.name || kw[0] || String(kw)) }}
                <span v-if="kw.weight || kw.value || kw[1]" class="kw-score">
                  {{ ((kw.weight || kw.value || kw[1] || 0) * 100).toFixed(0) }}%
                </span>
              </el-tag>
            </div>
          </div>

          <div class="summary-text-area" v-if="result && result.sentences">
            <p v-for="(sent, index) in result.sentences" :key="index" class="summary-paragraph">
              {{ sent.text }}
              <sup class="sent-index">[{{ sent.index !== undefined ? sent.index + 1 : index + 1 }}]</sup>
            </p>
          </div>
          <el-empty v-else description="等待生成摘要..." />

          <div class="action-buttons" v-if="result">
            <el-row :gutter="10">
              <el-col :span="12"><el-button type="primary" class="full-btn" :icon="CopyDocument" @click="copySummary">复制摘要</el-button></el-col>
              <el-col :span="12"><el-button class="full-btn" :icon="Refresh" @click="handleSummarizeNew">重新生成</el-button></el-col>
            </el-row>
            <el-row :gutter="10" style="margin-top: 10px;">
              <el-col :span="12"><el-button class="full-btn" :icon="Download" @click="exportWord">导出 Word</el-button></el-col>
              <el-col :span="12"><el-button class="full-btn" :icon="Download" @click="exportTXT">导出 TXT</el-button></el-col>
            </el-row>
          </div>
        </el-card>
      </el-col>

      <el-col :span="8">
        <el-card class="box-card full-height">
          <el-tabs v-model="activeTab" class="custom-tabs">
            <el-tab-pane name="weight">
              <template #label>
                <span class="tab-label-with-tip">句子权重
                  <el-tooltip content="回答：为什么选这句不选那句？柱子越高=该句TextRank得分×位置权重后越重要" placement="top" :show-after="300">
                    <el-icon class="tip-icon"><InfoFilled /></el-icon>
                  </el-tooltip>
                </span>
              </template>
              <div v-if="activeTab === 'weight'" ref="weightChartRef" class="chart-container" style="height: 250px;"></div>
              <div v-if="activeTab === 'weight' && topSentences.length > 0" class="top-sentences">
                <div class="top-title"><el-icon><Trophy /></el-icon> Top 3 重要句子</div>
                <div class="top-item" v-for="(item, idx) in topSentences" :key="idx">
                  <div class="top-badge">{{ idx + 1 }}</div>
                  <div class="top-text">{{ item.text }}</div>
                  <div class="top-score">{{ item.score.toFixed(3) }}</div>
                </div>
              </div>
            </el-tab-pane>

            <el-tab-pane name="heatmap">
              <template #label>
                <span class="tab-label-with-tip">相似度热力图
                  <el-tooltip content="回答：哪两句语义相近？颜色越深=相似度越高，说明两句话表达的内容重叠越多" placement="top" :show-after="300">
                    <el-icon class="tip-icon"><InfoFilled /></el-icon>
                  </el-tooltip>
                </span>
              </template>
              <div v-if="activeTab === 'heatmap'" ref="heatmapRef" class="chart-container" style="height: 450px;"></div>
            </el-tab-pane>

            <el-tab-pane name="network">
              <template #label>
                <span class="tab-label-with-tip">句子网络
                  <el-tooltip content="回答：整体结构什么样？节点越大=该句越重要；连线越粗=两句关联越强；孤立节点=与其他句差异大" placement="top" :show-after="300">
                    <el-icon class="tip-icon"><InfoFilled /></el-icon>
                  </el-tooltip>
                </span>
              </template>
              <div v-if="activeTab === 'network'" ref="networkRef" class="chart-container" style="height: 450px;"></div>
            </el-tab-pane>

            <el-tab-pane name="wordcloud">
              <template #label>
                <span class="tab-label-with-tip">关键词词云
                  <el-tooltip content="回答：这篇新闻在讲什么？字越大=出现频率越高且权重越大，一眼看出核心话题" placement="top" :show-after="300">
                    <el-icon class="tip-icon"><InfoFilled /></el-icon>
                  </el-tooltip>
                </span>
              </template>
              <div v-if="activeTab === 'wordcloud'" ref="wordcloudRef" class="chart-container" style="height: 520px;"></div>
            </el-tab-pane>
          </el-tabs>
        </el-card>
      </el-col>

    </el-row>

    <!-- 🌟 摘要评分弹窗 -->
    <el-dialog v-model="scoreDialogVisible" title="📊 为本次摘要打分" width="450px"
      :close-on-click-modal="false" :show-close="false" :close-on-press-escape="false">
      <div style="text-align: center; padding: 20px 0;">
        <p style="font-size: 15px; color: #606266; margin-bottom: 8px;">您对本次生成的摘要质量满意吗？</p>
        <!-- 🌟 文字提示放在星星上方，避免跳动 -->
        <p v-if="selectedScore > 0" style="margin-bottom: 4px; font-size: 14px; color: #409eff; font-weight: bold; min-height: 21px;">
          {{ ['很差','较差','一般','满意','非常满意'][selectedScore - 1] }}
        </p>
        <p v-else style="min-height: 21px;">&nbsp;</p>
        <el-rate v-model="selectedScore" :colors="['#F7BA2A', '#FF9900', '#FF5900']" size="large" />
      </div>
      <template #footer>
        <el-button @click="skipScore">跳过</el-button>
        <el-button type="primary" @click="submitScore" :disabled="selectedScore === 0">提交评分</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, shallowRef, computed, onMounted, nextTick, watch } from 'vue';
import { useRouter } from 'vue-router';
import * as echarts from 'echarts';
import 'echarts-wordcloud';
import request from '../utils/request';
import { ElMessage } from 'element-plus';
import { ArrowLeft, Document, Tickets, DocumentCopy, Timer, CopyDocument, Refresh, Download, Trophy, EditPen, ChatLineSquare, InfoFilled, Loading, Collection, Clock, Setting } from '@element-plus/icons-vue';

const router = useRouter();

// 🌟 当前用户是否管理员
const isAdminUser = computed(() => {
  const role = localStorage.getItem('user_role')
  return role === 'admin' || role === '1'
})

// ====== 评分相关 ======
const scoreDialogVisible = ref(false);
const hasScored = ref(false);  // 🌟 是否已评过分
const selectedScore = ref(0);
const currentHistoryId = ref(null);
// =====================

const loading = ref(false);
const origText = ref('');
const result = ref(null);
const activeTab = ref('weight');
const generateTime = ref('');

// 🌟 高亮模式开关
const showHighlight = ref(true);

// 🌟 进度动画状态
const progressStep = ref(0);
const progressTips = [
  '正在对文本进行分词处理...',
  '正在构建句子相似度矩阵...',
  '正在迭代计算 TextRank 权重...',
  '正在按权重抽取关键句子...'
];

// 🌟 关键词提取列表
const extractedKeywords = computed(() => {
  if (!result.value?.keywords) return [];
  return result.value.keywords;
});

// 🌟 高亮原文：将摘要中选中的句子在原文中标记颜色
const highlightedOriginalText = computed(() => {
  if (!origText.value || !result.value?.sentences) return origText.value;
  const summarySentences = result.value.sentences.map(s => s.text.trim());
  let text = origText.value;
  // 对每个摘要句子，在原文中找到并包裹高亮标记
  summarySentences.forEach((sent, idx) => {
    if (sent.length < 6) return; // 太短的句子跳过，避免误匹配
    const escaped = sent.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    try {
      text = text.replace(new RegExp(escaped, 'g'), `<mark class="hl-sentence" data-idx="${idx + 1}">$&</mark>`);
    } catch (e) { /* ignore regex errors */ }
  });
  return text;
});

const weightChartRef = shallowRef(null);
const heatmapRef = shallowRef(null);
const networkRef = shallowRef(null);
const wordcloudRef = shallowRef(null);

const originalSentenceCount = computed(() => origText.value ? origText.value.split(/[。！？.!?]+/).filter(s => s.trim().length > 0).length : 0);
const summaryLength = computed(() => result.value?.sentences ? result.value.sentences.reduce((acc, cur) => acc + cur.text.length, 0) : 0);
const compressionRatio = computed(() => (origText.value.length === 0 || summaryLength.value === 0) ? 0 : ((summaryLength.value / origText.value.length) * 100).toFixed(1));
const topSentences = computed(() => result.value?.sentences ? [...result.value.sentences].sort((a, b) => b.score - a.score).slice(0, 3) : []);

// 🌟 重新生成：清除缓存，回到首页重新生成
const handleSummarizeNew = () => {
  localStorage.removeItem('latestSummary')
  ElMessage.info('已重置，请返回首页重新输入内容生成')
  router.push('/home')
}

const handleSummarize = async () => {
  // 🌟 优先从 localStorage 读取 Home.vue 存好的结果（避免重复请求）
  const savedSummary = localStorage.getItem('latestSummary');

  if (savedSummary) {
    try {
      const data = JSON.parse(savedSummary);
      origText.value = data.originalText || data.text || '';
      result.value = data;

      const now = new Date();
      generateTime.value = `${now.getFullYear()}-${String(now.getMonth()+1).padStart(2,'0')}-${String(now.getDate()).padStart(2,'0')} ${String(now.getHours()).padStart(2,'0')}:${String(now.getMinutes()).padStart(2,'0')}:${String(now.getSeconds()).padStart(2,'0')}`;

      activeTab.value = 'weight';
      nextTick(() => renderCurrentChart());
      return;
    } catch (e) {
      console.warn('解析缓存摘要失败:', e);
    }
  }

  // 无缓存时降级：尝试从 sessionStorage 读取原文并重新请求
  const text = sessionStorage.getItem('sourceText');
  if (!text) { ElMessage.warning('未能找到原文，请返回首页重新生成'); return router.push('/home'); }

  origText.value = text;
  loading.value = true;
  progressStep.value = 0;

  // 🌟 模拟进度步骤
  const progressTimer = setInterval(() => {
    if (progressStep.value < 4) progressStep.value++;
  }, 800);

  try {
    const savedParamsStr = sessionStorage.getItem('algoParams');
    const algoParams = savedParamsStr ? JSON.parse(savedParamsStr) : {};

    const res = await request.post('/core/summarize', {
      text: text,
      sentenceCount: algoParams.sentenceCount || 3,
      similarityThreshold: algoParams.similarityThreshold || 0.10,
      dampingFactor: algoParams.dampingFactor || 0.85,
      titleWeight: algoParams.titleWeight || 1.5
    });

    result.value = res.data.code === 200 ? res.data.data : res.data;

    const now = new Date();
    generateTime.value = `${now.getFullYear()}-${String(now.getMonth()+1).padStart(2,'0')}-${String(now.getDate()).padStart(2,'0')} ${String(now.getHours()).padStart(2,'0')}:${String(now.getMinutes()).padStart(2,'0')}:${String(now.getSeconds()).padStart(2,'0')}`;

    activeTab.value = 'weight';
    renderCurrentChart();
  } catch (err) {
    console.error(err); ElMessage.error('算法执行失败');
  } finally {
    clearInterval(progressTimer);
    progressStep.value = 4; // 确保最后一步完成
    setTimeout(() => { loading.value = false; }, 500); // 延迟关闭让用户看到完成状态
  }
};

const renderCurrentChart = async () => {
  if (!result.value) return;
  
  await nextTick();
  
  setTimeout(() => {
    const sentences = result.value.sentences || [];
    const size = sentences.length;
    const matrix = result.value.similarity_matrix?.data || Array.from({length: size}, () => Array.from({length: size}, () => (Math.random()*0.4+0.1).toFixed(2)));

    if (activeTab.value === 'weight' && weightChartRef.value) {
      let chart = echarts.getInstanceByDom(weightChartRef.value);
      if (!chart) chart = echarts.init(weightChartRef.value);
      const sortedScores = [...sentences].map(s => s.score).sort((a, b) => b - a);
      const thresholdScore = sortedScores.length > 2 ? sortedScores[2] : 0;
      chart.setOption({
        grid: { top: '15%', left: '10%', right: '5%', bottom: '15%' },
        xAxis: { type: 'category', data: sentences.map((_, i) => `句子${i+1}`), axisLabel: { color: '#909399' } },
        yAxis: { type: 'value', axisLine: { show: false }, splitLine: { lineStyle: { type: 'dashed', color: '#ebeef5' } } },
        series: [{ 
          data: sentences.map(s => s.score), type: 'bar', barWidth: '40%',
          itemStyle: { color: (params) => params.value >= thresholdScore ? '#f56c6c' : '#409eff', borderRadius: [4, 4, 0, 0] },
          label: { show: true, position: 'top', formatter: (p) => p.value.toFixed(3), color: '#606266', fontSize: 10 }
        }]
      });
    }

    if (activeTab.value === 'heatmap' && heatmapRef.value) {
      let chart = echarts.getInstanceByDom(heatmapRef.value);
      if (!chart) chart = echarts.init(heatmapRef.value);
      chart.setOption({
        tooltip: { position: 'top' }, grid: { top: '5%', bottom: '15%', left: '15%', right: '5%' },
        xAxis: { type: 'category', data: sentences.map((_, i) => `S${i+1}`) }, yAxis: { type: 'category', data: sentences.map((_, i) => `S${i+1}`) },
        visualMap: { min: 0, max: 1, show: false, inRange: { color: ['#f0f9eb', '#409eff'] } },
        series: [{ type: 'heatmap', data: matrix.flatMap((row, i) => row.map((val, j) => [i, j, val])), label: { show: true } }]
      });
    }

    if (activeTab.value === 'network' && networkRef.value) {
      let chart = echarts.getInstanceByDom(networkRef.value);
      if (!chart) chart = echarts.init(networkRef.value);
      const nodes = sentences.map((sent, i) => ({ name: `S${i+1}`, value: sent.score, symbolSize: Math.max(20, sent.score * 150) }));
      const links = [];
      for (let i = 0; i < size; i++) {
        for (let j = i + 1; j < size; j++) { if (matrix[i][j] > 0.1) links.push({ source: `S${i+1}`, target: `S${j+1}`, value: matrix[i][j], lineStyle: { width: matrix[i][j] * 5 } }); }
      }
      chart.setOption({ tooltip: {}, series: [{ type: 'graph', layout: 'force', force: { repulsion: 200, edgeLength: 80 }, roam: true, label: { show: true }, data: nodes, links: links, itemStyle: { color: '#409eff' }, lineStyle: { color: '#ccc', curveness: 0.2 } }] });
    }

    // 🔥 词云 — 大小直观展现权重 🔥
    if (activeTab.value === 'wordcloud' && wordcloudRef.value) {
      let chart = echarts.getInstanceByDom(wordcloudRef.value);
      if (!chart) chart = echarts.init(wordcloudRef.value);

      let rawKeywords = result.value.keywords;
      if (!rawKeywords) rawKeywords = [];

      // 🌟 兜底：关键词为空时从摘要文本自动提取高频词
      if (rawKeywords.length === 0 && result.value.summaryText) {
        const text = result.value.summaryText;
        const words = text.match(/[\u4e00-\u9fa5]{2,4}/g) || [];
        const freq = {};
        words.forEach(w => { freq[w] = (freq[w] || 0) + 1; });
        rawKeywords = Object.entries(freq)
          .sort((a, b) => b[1] - a[1])
          .slice(0, 15)
          .map(([word, count]) => ({ word, weight: count / Math.max(...Object.values(freq)) }));
      }

      // 解析关键词数据
      const parsed = rawKeywords.map(k => {
        let text = "未知", score = 0.5;
        if (Array.isArray(k)) { text = k[0]; score = k[1]; }
        else if (typeof k === 'object' && k !== null) { text = k.word || k.name || k.keyword || "未知"; score = k.weight || k.value || k.score || 0.5; }
        else { text = String(k); }
        return { name: String(text), score: Number(score) };
      });

      // ⚡ 排名制赋值：彻底拉开大小差距
      // echarts-wordcloud 线性映射 value→sizeRange，值必须分散才有大小差异
      let cloudData = [];
      if (parsed.length > 0) {
        const sorted = [...parsed].sort((a, b) => b.score - a.score);
        const n = sorted.length;

        cloudData = sorted.map((item, idx) => {
          // 第1名=10000，最后一名=200，中间指数衰减
          // 这样 value 范围从 200 到 10000，线性映射到 sizeRange[14,76] 时差异巨大
          let value;
          if (n <= 3) {
            // 词太少时也拉开差距
            value = idx === 0 ? 10000 : (idx === 1 ? 4000 : 1500);
          } else {
            // 指数衰减：第1名=10000，每降一名衰减约40%
            value = Math.round(10000 * Math.pow(0.38, idx));
            value = Math.max(value, 200); // 最小值保底
          }

          return {
            name: item.name,
            value: value,
          };
        });
      }

      // 🎨 色板：按权重分层
      const deepColors = ['#E63946','#D62828','#F77F00','#FCBF49','#06A77D','#118AB2','#073B4C','#7209B7','#560BAD','#480CA8'];
      const midColors  = ['#FF6B6B','#FF8FA3','#FFB5A7','#FCD5CE','#F8EDEB','#FEE440','#90BE6D','#43AA8B','#4D908E','#577590'];
      const lightColors = ['#FFC8DD','#FFAFCC','#BDE0FE','#A2D2FF','#CDB4DB','#FFCAB0','#CAF0F8','#ADE8F4','#B8E0D2','#D8F3DC'];

      chart.setOption({
        backgroundColor: 'transparent',
        tooltip: {
          show: true,
          backgroundColor: 'rgba(255,255,255,0.96)',
          borderColor: '#e0e0e0',
          borderWidth: 1,
          padding: [8, 12],
          textStyle: { color: '#333', fontSize: 13 },
          formatter: function(p) {
            const rank = cloudData.findIndex(d => d.name === p.name) + 1;
            return `<div style="font-weight:600;color:#E63946;margin-bottom:4px;">${p.name}</div>` +
                   `<div style="color:#666;font-size:12px;">权重排名：第 ${rank} 名</div>` +
                   `<div style="color:#999;font-size:11px;">字越大 → 权重越高</div>`;
          }
        },
        series: [{
          type: 'wordCloud',
          shape: 'circle',
          left: 'center',
          top: 'center',
          width: '96%',
          height: '94%',
          sizeRange: [14, 76],         // 最小14px → 最大76px（5倍+差异）
          rotationRange: [-15, 15],     // 微倾斜
          rotationStep: 30,             // 只有两个方向
          gridSize: 16,                 // 加大间距，词语不穿插重叠
          drawOutOfBound: true,
          shrinkToFit: false,
          layoutAnimation: true,
          layoutAnimationDurationUpdate: 1200,
          layoutAnimationEasingUpdate: 'quadraticOut',
          textStyle: {
            fontFamily: '"Microsoft YaHei","PingFang SC",sans-serif',
            color: function(params) {
              const v = params.value || 0;
              if (v >= 7000) return deepColors[Math.floor(Math.random() * deepColors.length)];
              if (v >= 4000) return midColors[Math.floor(Math.random() * midColors.length)];
              return lightColors[Math.floor(Math.random() * lightColors.length)];
            },
            textShadowColor: 'rgba(0,0,0,0.15)',
            textShadowBlur: 2,
            textShadowOffsetX: 1,
            textShadowOffsetY: 1,
          },
          emphasis: {
            textStyle: {
              fontWeight: 'bold',
              fontSize: 40,
              color: '#E63946',
              textShadowColor: 'rgba(230,57,70,0.4)',
              textShadowBlur: 12,
              textShadowOffsetX: 0,
              textShadowOffsetY: 0,
            }
          },
          data: cloudData
        }]
      });
    }
  }, 200); 
};

watch(activeTab, () => {
  // 🌟 v-if 切换 tab 后 DOM 需要等一帧才就绪，不加 nextTick 会导致 ref 为空
  nextTick(() => renderCurrentChart());
});

const goBack = () => {
  // 🌟 返回前检查：有摘要数据且未评过分 → 先弹评分
  if (result.value && !hasScored.value) {
    currentHistoryId.value = parseInt(localStorage.getItem('latestHistoryId') || '0');
    selectedScore.value = 0;
    scoreDialogVisible.value = true;
    return;  // 评分提交后再跳走
  }
  router.push('/home');
};

// 🌟 评分触发逻辑：
//   1) 点"返回首页"时 → 未评过分则先弹评分
//   2) 超时兜底 → 根据摘要内容长度计算阅读时间后自动弹出（仅首页生成）
onMounted(() => {
  handleSummarize();
  // 从历史记录进入时不弹评分
  const fromHistory = localStorage.getItem('summaryFromHistory')
  if (fromHistory) {
    localStorage.removeItem('summaryFromHistory')
    return
  }
  // 🌟 智能阅读时间：按摘要长度估算（中文约400字/分钟，英文约200词/分钟）
  const summaryLen = (localStorage.getItem('latestSummary') || '{}').length
  const readTimeMs = Math.max(15000, Math.min(60000, summaryLen * 15))  // 15秒~60秒
  setTimeout(() => {
    if (result.value && !hasScored.value) {  // 还没评过才弹
      currentHistoryId.value = parseInt(localStorage.getItem('latestHistoryId') || '0');
      selectedScore.value = 0;
      scoreDialogVisible.value = true;
    }
  }, readTimeMs);
});

// 提交评分
const submitScore = async () => {
  try {
    if (currentHistoryId.value && currentHistoryId.value > 0) {
      await request.put('/history/score', null, { params: { id: currentHistoryId.value, score: selectedScore.value } });
      ElMessage.success(`感谢您的 ${selectedScore.value} 星评价！`);
    } else {
      await request.put('/history/score/latest', null, { params: { score: selectedScore.value } });
      ElMessage.success(`感谢您的 ${selectedScore.value} 星评价！`);
    }
    hasScored.value = true;
    scoreDialogVisible.value = false;
    // 用户可继续浏览结果页，通过导航栏自行离开
  } catch (err) {
    console.error('评分失败:', err);
    ElMessage.error('评分提交失败，请重试');
  }
};

// 跳过评分
const skipScore = () => {
  hasScored.value = true;
  scoreDialogVisible.value = false;
};
const copySummary = () => { if (result.value?.sentences) { navigator.clipboard.writeText(result.value.sentences.map(s => s.text).join('\n')).then(() => ElMessage.success('复制成功')); }};
const exportTXT = async () => {
  if (!result.value?.sentences) {
    ElMessage.warning('暂无摘要数据，请先生成摘要');
    return;
  }
  try {
    const text = result.value.sentences.map(s => s.text).join('\n');
    const content = `新闻摘要报告\n${'='.repeat(40)}\n\n📊 摘要长度：${summaryLength.value}字\n📈 压缩比：${compressionRatio.value}%\n⏰ 生成时间：${generateTime.value}\n\n${'─'.repeat(40)}\n【生成摘要】\n${'─'.repeat(40)}\n\n${text}\n\n${'─'.repeat(40)}\n【原文内容】\n${'─'.repeat(40)}\n\n${origText.value}\n`;

    if ('showSaveFilePicker' in window) {
      const handle = await window.showSaveFilePicker({
        suggestedName: `新闻摘要_${new Date().toLocaleDateString().replace(/\//g, '-')}.txt`,
        types: [{
          description: '文本文件',
          accept: { 'text/plain': ['.txt'] },
        }],
      });
      const writable = await handle.createWritable();
      await writable.write(content);
      await writable.close();
      ElMessage.success('文件已保存到指定位置');
    } else {
      const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `新闻摘要.txt`;
      a.click();
      URL.revokeObjectURL(url);
      ElMessage.warning('当前浏览器版本较低，已自动下载到默认目录');
    }
  } catch (err) {
    if (err.name !== 'AbortError') {
      console.error(err);
      ElMessage.error('导出失败');
    }
  }
};

// ====== 导出 Word（可选择保存位置） ======
const exportWord = async () => {
  if (!result.value?.sentences) {
    ElMessage.warning('暂无摘要数据，请先生成摘要');
    return;
  }
  try {
    // 1. 准备 Word 内容
    const sentences = result.value.sentences;
    const content = `
    <html xmlns:o='urn:schemas-microsoft-com:office:office' xmlns:w='urn:schemas-microsoft-com:office:word' xmlns='http://www.w3.org/TR/REC-html40'>
    <head><meta charset='utf-8'><title>新闻摘要报告</title></head>
    <body style="font-family: '微软雅黑', sans-serif; padding: 30px;">
      <h1 style="color: #303133; text-align: center; border-bottom: 2px solid #409eff; padding-bottom: 15px;">新闻摘要报告</h1>
      <div style="margin: 20px 0; background: #f4f7ff; padding: 15px; border-radius: 8px; border-left: 4px solid #409eff;">
        <p style="margin:5px 0"><strong>📊 摘要长度：</strong>${summaryLength.value}字</p>
        <p style="margin:5px 0"><strong>📈 压缩比：</strong>${compressionRatio.value}%</p>
        <p style="margin:5px 0"><strong>⏰ 生成时间：</strong>${generateTime.value}</p>
      </div>
      <h2 style="color: #409eff; margin-top: 25px;">📝 生成摘要</h2>
      ${sentences.map((sent, i) => `<p style="line-height: 2; color: #303133; text-indent: 2em; margin: 10px 0;"><strong>[${i + 1}]</strong> ${sent.text}</p>`).join('')}
      <hr style="border: none; border-top: 1px dashed #dcdfe6; margin: 25px 0;" />
      <h2 style="color: #909399;">📄 原文内容</h2>
      <div style="background: #fafafa; padding: 15px; border-radius: 8px; line-height: 1.8; color: #606266;">${origText.value}</div>
    </body>
    </html>`;

    // 2. 调用浏览器原生"另存为"选择器
    if ('showSaveFilePicker' in window) {
      const handle = await window.showSaveFilePicker({
        suggestedName: `新闻摘要_${new Date().toLocaleDateString().replace(/\//g, '-')}.doc`,
        types: [{
          description: 'Word 文档',
          accept: { 'application/msword': ['.doc'] },
        }],
      });
      const writable = await handle.createWritable();
      await writable.write(content);
      await writable.close();
      ElMessage.success('文件已保存到指定位置');
    } else {
      // 兜底方案
      const blob = new Blob([content], { type: 'application/msword' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `新闻摘要.doc`;
      a.click();
      URL.revokeObjectURL(url);
      ElMessage.warning('当前浏览器版本较低，已自动下载到默认目录');
    }
  } catch (err) {
    if (err.name !== 'AbortError') {
      console.error(err);
      ElMessage.error('导出失败');
    }
  }
};

</script>

<style scoped>
.summary-page { padding: 20px 40px; background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); min-height: 100vh; box-sizing: border-box; position: relative; }
.top-nav { display: flex; justify-content: space-between; align-items: center; background: white; padding: 15px 30px; border-radius: 12px; margin-bottom: 20px; box-shadow: 0 4px 12px rgba(0,0,0,0.1); }
.top-nav h2 { margin: 0; font-size: 20px; color: #303133; font-weight: 600; }
.nav-buttons { display: flex; gap: 8px; align-items: center; }
.main-content { min-height: calc(100vh - 120px); }
.box-card { height: 100%; border-radius: 12px; border: none; box-shadow: 0 8px 20px rgba(0,0,0,0.08); display: flex; flex-direction: column; }
:deep(.el-card__header) { padding: 15px 20px; border-bottom: 1px solid #f0f2f5; }
:deep(.el-card__body) { padding: 20px; flex: 1; display: flex; flex-direction: column; overflow: hidden; }
.card-header { display: flex; align-items: center; font-weight: bold; font-size: 16px; color: #303133; }
.card-header .el-icon { margin-right: 8px; color: #409EFF; font-size: 18px; }

/* 🌟 原文显示区域 */
.text-display { flex: 1; overflow-y: auto; line-height: 1.8; color: #606266; text-align: justify; padding-right: 10px; margin-bottom: 15px;}
.text-display.highlight-mode :deep(mark.hl-sentence) {
  background: linear-gradient(120deg, #fef0f0 0%, #fde2e2 100%);
  border-bottom: 2px solid #f56c6c;
  border-radius: 3px;
  padding: 1px 4px;
  color: #303133;
  font-weight: 500;
}
.text-display.highlight-mode :deep(mark.hl-sentence::after) {
  content: attr(data-idx);
  display: inline-block;
  background: #f56c6c;
  color: white;
  font-size: 10px;
  width: 16px;
  height: 16px;
  line-height: 16px;
  text-align: center;
  border-radius: 50%;
  margin-left: 4px;
  vertical-align: super;
}

.card-footer { font-size: 13px; color: #909399; display: flex; align-items: center; padding-top: 15px; border-top: 1px dashed #ebeef5; flex-wrap: wrap; gap: 6px; }

/* 🌟 高亮图例 */
.highlight-legend { margin-left: auto; display: flex; align-items: center; gap: 12px; font-size: 11px; color: #909399; }
.legend-dot { display: inline-block; width: 12px; height: 12px; border-radius: 3px; vertical-align: middle; margin-right: 4px; }
.legend-dot.selected { background: #fde2e2; border: 1px solid #f56c6c; }
.legend-dot.normal { background: transparent; border: 1px solid #dcdfe6; }

.meta-panel { background: #f4f7ff; border-radius: 8px; padding: 12px 15px; margin-bottom: 12px; border-left: 4px solid #409eff; }
.meta-row { display: flex; justify-content: space-between; font-size: 13px; color: #409eff; margin-bottom: 8px; }
.meta-row:last-child { margin-bottom: 0; }
.compression-text { color: #67c23a; }
.meta-time { color: #909399; font-size: 12px; }

/* 🌟 关键词面板 */
.keyword-panel {
  background: #fdf6ec; border-radius: 8px; padding: 10px 14px; margin-bottom: 14px;
  border-left: 4px solid #e6a23c;
}
.kw-title { font-size: 13px; font-weight: bold; color: #e6a23c; margin-bottom: 8px; display: flex; align-items: center; gap: 4px; }
.kw-tags { display: flex; flex-wrap: wrap; gap: 6px; }
.kw-tag { display: inline-flex; align-items: center; gap: 3px; }
.kw-score { font-size: 10px; opacity: 0.7; }

.summary-text-area { flex: 1; overflow-y: auto; margin-bottom: 20px; padding-right: 10px;}
.summary-paragraph { line-height: 1.8; color: #303133; text-indent: 2em; margin-bottom: 15px; text-align: justify; }
.sent-index { color: #409eff; font-weight: bold; margin-left: 2px; }
.action-buttons { padding-top: 15px; border-top: 1px dashed #ebeef5; }
.full-btn { width: 100%; }
.custom-tabs { flex: 1; display: flex; flex-direction: column; }
:deep(.el-tabs__content) { flex: 1; overflow: hidden; position: relative; }
.chart-container { width: 100%; }
.top-sentences { margin-top: 15px; }
.top-title { font-size: 14px; font-weight: bold; color: #f56c6c; margin-bottom: 12px; display: flex; align-items: center; gap: 5px; }
.top-item { display: flex; align-items: center; background: #fef0f0; padding: 10px; border-radius: 6px; margin-bottom: 8px; }
.top-badge { background: #f56c6c; color: white; width: 20px; height: 20px; border-radius: 50%; display: flex; justify-content: center; align-items: center; font-size: 12px; font-weight: bold; margin-right: 12px; flex-shrink: 0; }
.top-text { flex: 1; font-size: 12px; color: #606266; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; padding-right: 15px; }
.top-score { font-size: 12px; font-weight: bold; color: #f56c6c; flex-shrink: 0; }

/* 🌟 Tab 标签 + 感叹号提示 */
.tab-label-with-tip { display: inline-flex; align-items: center; gap: 3px; }
.tip-icon { font-size: 13px; color: #909399; cursor: help; vertical-align: middle; }
.tip-icon:hover { color: #409eff; }
.top-score { font-size: 12px; font-weight: bold; color: #f56c6c; }

/* 🌟 进度动画遮罩 */
.progress-overlay {
  position: fixed; top: 0; left: 0; right: 0; bottom: 0;
  background: rgba(0,0,0,0.45); backdrop-filter: blur(4px);
  z-index: 9999; display: flex; align-items: center; justify-content: center;
}
.progress-card {
  background: white; border-radius: 16px; padding: 36px 44px; text-align: center;
  box-shadow: 0 20px 60px rgba(0,0,0,0.2); min-width: 480px;
}
.progress-icon { margin-bottom: 16px; animation: spin 1.5s linear infinite; }
@keyframes spin { from { transform: rotate(0deg); } to { transform: rotate(360deg); } }
.progress-card h3 { margin: 0 0 24px; color: #303133; font-size: 18px; }
.progress-steps { display: flex; align-items: center; justify-content: center; margin-bottom: 18px; }
.progress-step { display: flex; flex-direction: column; align-items: center; gap: 6px; }
.step-dot {
  width: 32px; height: 32px; border-radius: 50%; display: flex; align-items: center;
  justify-content: center; font-size: 13px; font-weight: bold; color: #909399;
  background: #f2f3f5; border: 2px solid #dcdfe6; transition: all 0.4s ease;
}
.progress-step.active .step-dot {
  background: #409eff; border-color: #409eff; color: white;
  box-shadow: 0 0 0 4px rgba(64,158,255,0.2);
}
.progress-step.done .step-dot { background: #67c23a; border-color: #67c23a; color: white; }
.progress-step span { font-size: 11px; color: #909399; transition: color 0.3s; }
.progress-step.active span { color: #409eff; font-weight: 500; }
.progress-step.done span { color: #67c23a; }
.progress-line { width: 48px; height: 2px; background: #ebeef5; margin: 0 6px; margin-bottom: 22px; transition: background 0.4s; }
.progress-line.active { background: #67c23a; }
.progress-tip { font-size: 13px; color: #606266; margin: 0; min-height: 20px; }

::-webkit-scrollbar { width: 6px; }
::-webkit-scrollbar-thumb { background: #dcdfe6; border-radius: 4px; }
::-webkit-scrollbar-track { background: transparent; }
</style>