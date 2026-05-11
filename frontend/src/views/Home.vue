<template>
  <div class="home-container">
    <div class="header-card">
      <div class="header-left">
        <el-icon class="title-icon"><Document /></el-icon>
        <span class="title-text">新闻摘要生成</span>
        <span class="subtitle-text">基于改进 TextRank 算法</span>
      </div>
      <div class="header-right">
        <el-button round class="nav-btn" @click="router.push('/history')">
          <el-icon><Clock /></el-icon> 历史记录
        </el-button>
        <el-button round class="nav-btn" @click="router.push('/profile')">
          <el-icon><User /></el-icon> 个人中心
        </el-button>
        <el-button v-if="isAdminUser" round class="nav-btn" type="warning" plain @click="router.push('/admin')">
          <el-icon><Setting /></el-icon> 管理后台
        </el-button>
        <el-button round type="danger" plain class="nav-btn logout-btn" @click="handleLogout">
          <el-icon><SwitchButton /></el-icon> 退出登录
        </el-button>
      </div>
    </div>

    <div class="main-content-card">
      <el-tabs v-model="activeTab" class="custom-tabs">
        <el-tab-pane name="manual">
          <template #label>
            <span class="tab-label"><el-icon><EditPen /></el-icon> 手动输入</span>
          </template>
          
          <div class="input-wrapper">
            <el-input
              v-model="inputText"
              type="textarea"
              :rows="14"
              placeholder="在此粘贴您需要提取摘要的新闻内容..."
              resize="none"
              class="custom-textarea"
            />
            <div class="word-count" :class="{ 'is-warning': inputText.length >= 4500, 'is-danger': inputText.length >= 5000 }">
              {{ inputText.length }} / 5000
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane name="upload">
          <template #label>
            <span class="tab-label"><el-icon><Upload /></el-icon> 文件上传</span>
          </template>
          
          <div class="upload-wrapper">
            <el-upload
              class="custom-upload"
              drag
              action="#"
              :auto-upload="false"
              :on-change="handleFileChange"
              accept=".txt,.docx"
            >
              <el-icon class="el-icon--upload"><upload-filled /></el-icon>
              <div class="el-upload__text">
                将文件拖到此处，或 <em>点击上传</em>
              </div>
              <template #tip>
                <div class="el-upload__tip">
                  支持 .txt, .docx 格式，单个文件不超过 10MB
                </div>
              </template>
            </el-upload>
          </div>
        </el-tab-pane>

        <!-- 🌟 网址抓取 Tab -->
        <el-tab-pane label="网址抓取" name="url">
          <div class="url-input-section">
            <p style="color: #606266; font-size: 14px; margin-bottom: 12px;">
              输入新闻文章的网址，系统将自动抓取正文内容并生成摘要
            </p>
            <p style="color: #909399; font-size: 12px; margin-bottom: 12px;">
              ✅ 推荐站点：
              <a href="http://www.xinhuanet.com" target="_blank" style="color:#409eff;text-decoration:none">新华网</a> ·
              <a href="http://www.people.com.cn" target="_blank" style="color:#409eff;text-decoration:none">人民网</a> ·
              <a href="http://www.cctv.com" target="_blank" style="color:#409eff;text-decoration:none">央视网</a> ·
              <a href="https://www.thepaper.cn" target="_blank" style="color:#409eff;text-decoration:none">澎湃新闻</a> ·
              <a href="https://news.163.com" target="_blank" style="color:#409eff;text-decoration:none">网易新闻</a> ·
              <a href="https://news.qq.com" target="_blank" style="color:#409eff;text-decoration:none">腾讯新闻</a> ·
              <a href="https://news.sina.com.cn" target="_blank" style="color:#409eff;text-decoration:none">新浪新闻</a> ·
              <a href="https://www.sohu.com" target="_blank" style="color:#409eff;text-decoration:none">搜狐新闻</a>
            </p>
            <div style="display: flex; gap: 12px;">
              <el-input v-model="urlInput" placeholder="粘贴新闻网址，支持新华网/人民网/央视/澎湃/网易/腾讯/新浪等" clearable size="large"
                style="flex: 1;" @keyup.enter="fetchUrlContent" @clear="() => { urlInput = ''; urlFetchedTitle = ''; urlContent = '' }">
                <template #prefix><el-icon><Link /></el-icon></template>
              </el-input>
              <el-button type="primary" size="large" :loading="urlLoading" @click="fetchUrlContent"
                style="min-width: 100px;">
                {{ urlLoading ? '抓取中...' : '抓取内容' }}
              </el-button>
            </div>
            <div v-if="urlFetchedTitle" style="margin-top: 16px; padding: 12px 16px; background: #f0f9ff; border-radius: 8px; border-left: 4px solid #409eff;">
              <p style="margin: 0; color: #409eff; font-weight: bold;">📰 {{ urlFetchedTitle }}</p>
              <p style="margin: 6px 0 0 0; color: #909399; font-size: 13px;">已抓取 {{ urlFetchedText ? urlFetchedText.length : 0 }} 字，点击下方"开始生成"生成摘要</p>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>

      <!-- 🌟 新闻类别自动识别 -->
      <div class="category-section" v-if="params.text || urlFetchedText">
        <p class="section-label">新闻类别：</p>
        <span class="auto-category-tag" :class="'tag-' + detectedCategory.type">
          <el-icon><Collection /></el-icon>
          {{ detectedCategory.label }}
        </span>
        <span class="category-hint">（基于文本内容自动识别）</span>
      </div>

      <el-collapse v-model="activeCollapse" class="params-collapse">
        <el-collapse-item name="1">
          <template #title>
            <span class="collapse-title"><el-icon><Setting /></el-icon> 参数设置 (高级)</span>
          </template>
          <div class="params-grid">
            <div class="param-item">
              <el-tooltip content="最终生成的摘要包含的句子数量，建议新闻类文本控制在3-5句。" placement="top">
                <span class="param-label">
                  摘要长度 (句数) <el-icon class="help-icon"><QuestionFilled /></el-icon>:
                </span>
              </el-tooltip>
              <el-input-number v-model="params.summaryLength" :min="1" :max="10" size="small" />
            </div>
            
            <div class="param-item">
              <el-tooltip content="控制句子间相似度计算的阈值。值越高要求句子间越相似，通常推荐 0.1-0.3。" placement="top">
                <span class="param-label">
                  相似度阈值 <el-icon class="help-icon"><QuestionFilled /></el-icon>:
                </span>
              </el-tooltip>
              <el-input-number v-model="params.threshold" :step="0.05" :min="0" :max="1" size="small" />
            </div>
            
            <div class="param-item">
              <el-tooltip content="PageRank算法中的防悬跃参数，模拟沿着链接跳转的概率，默认保持 0.85 即可。" placement="top">
                <span class="param-label">
                  阻尼系数 <el-icon class="help-icon"><QuestionFilled /></el-icon>:
                </span>
              </el-tooltip>
              <el-input-number v-model="params.damping" :step="0.05" :min="0" :max="1" size="small" />
            </div>
            
            <div class="param-item">
              <el-tooltip content="针对新闻倒金字塔结构，为文章首尾句及标题赋予的额外权重乘数。" placement="top">
                <span class="param-label">
                  位置权重 <el-icon class="help-icon"><QuestionFilled /></el-icon>:
                </span>
              </el-tooltip>
              <el-input-number v-model="params.positionWeight" :step="0.1" :min="0" :max="2" size="small" />
            </div>
          </div>
        </el-collapse-item>
      </el-collapse>

      <div class="action-footer">
        <el-button @click="handleClear" size="large" class="clear-btn" plain>清空内容</el-button>
        <el-button type="primary" size="large" @click="handleGenerate" :loading="isGenerating" class="generate-btn">
          开始生成
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
// 🌟 新增了 User(个人中心图标) 和 QuestionFilled(疑问帮助图标)
import { Document, Clock, SwitchButton, EditPen, Upload, UploadFilled, Setting, User, QuestionFilled, Link, Collection } from '@element-plus/icons-vue'
import request from '../utils/request'

const router = useRouter()

// 状态变量
const activeTab = ref('manual')
const inputText = ref('')
const isGenerating = ref(false)
const activeCollapse = ref([])

// 🌟 当前用户是否管理员（用于显示管理后台入口）
const isAdminUser = computed(() => {
  const role = localStorage.getItem('user_role')
  return role === 'admin' || role === '1'
}) 

// 高级参数
const params = reactive({
  summaryLength: 3,
  threshold: 0.1,
  damping: 0.85,
  positionWeight: 1.0,
  category: '时政'  // 🌟 由自动识别覆盖
})

// ====== 🌟 新闻类别自动识别 ======
const CATEGORY_KEYWORDS = {
  '时政': ['政府','国家','政策','法律','法规','国务院','人大','政协','主席','总理',
    '部长','官员','外交','国际','会议','发布','通知','决定','条例','办法',
    '实施','执行','通过','批准','签署','声明','讲话','报告','工作','部署',
    '习近平','党中央','中央','省委','市委','县委','政府','公安','法院',
    '检察','纪委','监察','审计','税务','工商','民政','司法','立法',
    '选举','换届','任命','免职','调研','视察','考察','指导','批示'],
  '科技': ['人工智能','AI','芯片','半导体','5G','6G','量子','算法','大数据',
    '云计算','区块链','元宇宙','VR','AR','机器人','自动驾驶','新能源',
    '电池','光伏','航天','卫星','火箭','科研','实验','技术','创新',
    '发明','专利','研发','互联网','软件','硬件','编程','代码','开源',
    '华为','腾讯','阿里','百度','苹果','谷歌','微软','英伟达','特斯拉',
    '手机','电脑','智能','电子','数字','信息','网络','服务器','算力'],
  '财经': ['股票','股市','基金','银行','利率','贷款','通胀','GDP','经济',
    '营收','利润','财报','上市','融资','投资','理财','保险','证券',
    '期货','外汇','比特币','加密货币','楼市','房价','房地产','租金',
    '税收','财政','预算','债务','亏损','盈利','市值','涨停','跌停',
    '央行','美联储','降息','加息','通胀','通缩','消费','零售','出口',
    '进口','贸易','关税','并购','重组','破产','裁员','涨薪','薪资'],
  '体育': ['足球','篮球','排球','乒乓球','羽毛球','网球','游泳','田径',
    '奥运会','亚运会','世界杯','欧冠','NBA','CBA','中超','英超',
    '联赛','锦标赛','冠军','亚军','季军','金牌','银牌','铜牌','纪录',
    '教练','球员','运动员','裁判','赛场','比赛','赛事','训练','备战',
    '进球','得分','胜','负','平局','晋级','淘汰','决赛','半决赛',
    '梅西','C罗','詹姆斯','库里','樊振东','孙颖莎','全红婵','郑钦文'],
  '娱乐': ['电影','电视剧','综艺','演员','歌手','明星','偶像','演唱会',
    '票房','上映','导演','编剧','获奖','提名','电影节','奥斯卡',
    '金鸡奖','百花奖','华表奖','金曲奖','综艺','真人秀','选秀',
    '网红','直播','短视频','抖音','快手','微博','热搜','绯闻',
    '结婚','离婚','恋情','官宣','生日','粉丝','应援','打榜','出道',
    '专辑','单曲','MV','代言','广告','时尚','模特','红毯','造型']
}

const detectedCategory = computed(() => {
  const text = (inputText.value || urlFetchedText.value || '').toLowerCase()
  if (!text || text.length < 10) return { type: 'default', label: '等待输入...', value: '时政' }

  const scores = {}
  for (const [cat, keywords] of Object.entries(CATEGORY_KEYWORDS)) {
    let score = 0
    for (const kw of keywords) {
      // 统计关键词出现次数，长词权重更高
      const count = (text.match(new RegExp(kw, 'g')) || []).length
      score += count * kw.length
    }
    scores[cat] = score
  }

  // 找最高分类别
  let bestCat = '时政'
  let bestScore = 0
  for (const [cat, score] of Object.entries(scores)) {
    if (score > bestScore) { bestScore = score; bestCat = cat }
  }

  params.category = bestCat // 自动回填到提交参数
  return { type: bestCat, label: bestCat, value: bestCat }
})

// ====== 网址抓取相关 ======
const urlInput = ref('')
const urlLoading = ref(false)
const urlFetchedTitle = ref('')
const urlFetchedText = ref('')

// 抓取网址内容（优化版）
const fetchUrlContent = async () => {
  const url = urlInput.value.trim()
  if (!url) { ElMessage.warning('请输入网址'); return }
  if (!url.startsWith('http://') && !url.startsWith('https://')) {
    urlInput.value = 'https://' + url
  }
  urlLoading.value = true
  urlFetchedTitle.value = ''
  urlFetchedText.value = ''
  try {
    const res = await request.post('/fetch/url', { url: urlInput.value })
    if (res.data.code === 200 && res.data.data) {
      urlFetchedTitle.value = res.data.data.title || '未知标题'
      urlFetchedText.value = res.data.data.content || ''
      inputText.value = urlFetchedText.value
      const cost = res.data.data.costMs || 0
      ElMessage.success(`抓取成功：${urlFetchedTitle.value}（${urlFetchedText.value.length}字，耗时${cost}ms）`)
    } else {
      ElMessage.error(res.data.message || '抓取失败')
    }
  } catch (err) {
    console.error('抓取失败:', err)
    ElMessage.error('抓取失败，请检查网址是否有效或手动复制文章内容')
  } finally {
    urlLoading.value = false
  }
}
// ===========================

// 文件上传处理
const handleFileChange = (file) => {
  const reader = new FileReader()
  reader.onload = (e) => {
    inputText.value = e.target.result
    ElMessage.success('文件解析成功，请检查内容后点击生成')
  }
  reader.onerror = () => {
    ElMessage.error('文件读取失败，请检查文件编码')
  }
  reader.readAsText(file.raw, 'utf-8') 
}

// 清空内容
const handleClear = () => {
  if (!inputText.value && !urlInput.value) return
  ElMessageBox.confirm('确定要清空当前输入的所有内容吗？', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(() => {
    inputText.value = ''
    urlInput.value = ''
    urlFetchedTitle.value = ''
    urlFetchedText.value = ''
    activeTab.value = 'manual'
    ElMessage.success('内容已清空')
  }).catch(() => {})
}

// 退出登录
const handleLogout = () => {
  ElMessageBox.confirm('确定要退出当前系统吗？', '提示', {
    confirmButtonText: '确定退出',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(() => {
    localStorage.removeItem('token')
    localStorage.removeItem('user_name')
    localStorage.removeItem('userId')
    localStorage.removeItem('user_id')
    localStorage.removeItem('user_role')
    localStorage.removeItem('remembered_user')
    localStorage.removeItem('latestSummary')
    localStorage.removeItem('latestHistoryId')
    router.push('/login')
    ElMessage.success('已退出登录')
  }).catch(() => {})
}

// 开始生成摘要
const handleGenerate = async () => {
  if (!inputText.value.trim()) {
    ElMessage.warning('请先输入或上传新闻内容！')
    return
  }
  if (inputText.value.length < 20) {
    ElMessage.warning('输入的新闻内容过短，无法生成有效摘要！')
    return
  }

  // 🌟 违禁词检查：生成前先检测文本是否包含违禁词
  try {
    const checkRes = await request.post('/banned-word/check', { text: inputText.value })
    if (checkRes.data.code === 200 && checkRes.data.data && checkRes.data.data.length > 0) {
      const words = checkRes.data.data
      ElMessageBox.alert(
        `检测到文本中包含以下 <strong style="color:#f56c6c">${words.length}</strong> 个违禁词：<br/><br/>` +
        `<span style="background:#fef0f0;padding:2px 8px;border-radius:4px;color:#f56c6c;font-weight:bold">${words.join('</span> <span style="background:#fef0f0;padding:2px 8px;border-radius:4px;color:#f56c6c;font-weight:bold">')}</span>` +
        `<br/><br/>请修改内容后重新提交。`,
        '⚠️ 发现违禁词',
        { dangerouslyUseHTMLString: true, confirmButtonText: '我知道了', type: 'warning' }
      )
      return  // 阻止生成
    }
  } catch (err) {
    // 检查接口失败不阻断生成，仅记录日志
    console.warn('违禁词检查失败，继续生成:', err)
  }

  isGenerating.value = true

  try {
    // 🌟 核心修复：发起真实的 POST 请求，并严格对齐 Java DTO 的驼峰命名
    const res = await request.post('/summary/generate', {
      title: "自动提取",
      text: inputText.value,
      sentenceCount: params.summaryLength,
      similarityThreshold: params.threshold,
      dampingFactor: params.damping,
      titleWeight: params.positionWeight,
      firstParaWeight: 1.3,
      lastParaWeight: 1.1,
      category: params.category  // 🌟 新增：新闻类别
    })
    // 🌟 修复：request.js 响应拦截器返回的是 axios 完整 response 对象，需要通过 .data 访问后端数据
    if (res.data.code === 200) {
      isGenerating.value = false
      ElMessage.success('处理成功！')
      // 💡 res.data.data 才是真正的摘要数据（Result<T> 的 data 字段）
      localStorage.setItem('latestSummary', JSON.stringify(res.data.data))
      // 🌟 保存历史记录ID（用于评分功能）
      if (res.data.data.historyId) {
        localStorage.setItem('latestHistoryId', res.data.data.historyId)
      }
      router.push('/summary')
    } else {
      isGenerating.value = false
      ElMessage.error(res.data.message || '生成失败')
    }
  } catch (error) {
    isGenerating.value = false
    console.error('API Error:', error)
    ElMessage.error('网络请求异常')
  }
}
</script>

<style scoped>
/* 核心容器：全屏紫蓝色背景 */
.home-container {
  min-height: 100vh;
  background: #6c63ff; 
  padding: 24px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

/* 顶部悬浮卡片 */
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
  font-size: 24px;
  color: #6c63ff;
}

.title-text {
  font-size: 20px;
  font-weight: bold;
  color: #333;
}

.subtitle-text {
  font-size: 14px;
  color: #909399;
  margin-top: 4px;
  border-left: 2px solid #ebeef5;
  padding-left: 12px;
}

.header-right {
  display: flex;
  gap: 12px;
}

.nav-btn {
  display: flex;
  align-items: center;
  gap: 5px;
}

/* 主内容悬浮卡片 */
.main-content-card {
  background: #ffffff;
  border-radius: 12px;
  padding: 30px 40px;
  flex: 1;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
  display: flex;
  flex-direction: column;
}

/* Tabs 样式优化 */
.custom-tabs :deep(.el-tabs__item) {
  font-size: 16px;
  height: 50px;
  line-height: 50px;
}

.tab-label {
  display: flex;
  align-items: center;
  gap: 6px;
}

/* 输入框区域样式 */
.input-wrapper {
  position: relative;
  margin-top: 10px;
}

.custom-textarea :deep(.el-textarea__inner) {
  background-color: #f8f9fa;
  border: 1px solid #e4e7ed;
  border-radius: 10px;
  padding: 16px 20px 40px 20px; 
  font-size: 15px;
  line-height: 1.6;
  color: #333;
  transition: all 0.3s;
}

.custom-textarea :deep(.el-textarea__inner:focus) {
  background-color: #ffffff;
  border-color: #6c63ff;
  box-shadow: 0 0 0 1px #6c63ff inset;
}

/* 字数统计 */
.word-count {
  position: absolute;
  bottom: 12px;
  right: 16px;
  font-size: 13px;
  color: #909399;
  background: rgba(255, 255, 255, 0.8);
  padding: 2px 8px;
  border-radius: 4px;
}

.word-count.is-warning { color: #e6a23c; font-weight: bold; }
.word-count.is-danger { color: #f56c6c; font-weight: bold; }

/* 上传组件样式 */
.upload-wrapper {
  margin-top: 10px;
}

.custom-upload :deep(.el-upload-dragger) {
  border-radius: 10px;
  height: 300px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  background-color: #f8f9fa;
}

.custom-upload :deep(.el-upload-dragger:hover) {
  border-color: #6c63ff;
  background-color: rgba(108, 99, 255, 0.05);
}

/* 参数设置面板 */
.params-collapse {
  margin-top: 30px;
  border-radius: 8px;
  overflow: hidden;
}

.collapse-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: bold;
  color: #606266;
}

.params-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 30px;
  padding: 10px 20px;
  background: #fafafa;
  border-radius: 8px;
}

.param-item {
  display: flex;
  align-items: center;
  gap: 12px;
}

/* 🌟 新闻类别自动识别区块 */
.category-section {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 20px;
  background: linear-gradient(135deg, #f0f5ff, #fafafa);
  border-radius: 8px;
  margin-top: 10px;
  border-left: 3px solid #409eff;
}

.section-label {
  font-size: 14px;
  color: #606266;
  font-weight: 600;
  white-space: nowrap;
  margin: 0;
}

.auto-category-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 14px;
  border-radius: 20px;
  font-size: 13px;
  font-weight: bold;
  transition: all 0.3s;
}
.tag-时政 { background: #e6f1fc; color: #1a56a8; border: 1px solid #a0c4ff; }
.tag-科技 { background: #e8f5e9; color: #2e7d32; border: 1px solid #a5d6a7; }
.tag-财经 { background: #fff3e0; color: #e65100; border: 1px solid #ffcc80; }
.tag-体育 { background: #fce4ec; color: #c62828; border: 1px solid #ef9a9a; }
.tag-娱乐 { background: #f3e5f5; color: #7b1fa2; border: 1px solid #ce93d8; }
.tag-default { background: #f5f5f5; color: #999; border: 1px solid #ddd; }

.category-hint {
  font-size: 12px;
  color: #909399;
}

/* 🌟 修改了 param-label 样式，并增加了小问号样式 */
.param-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 14px;
  color: #606266;
  cursor: help; /* 鼠标放上去会变成问号形状 */
}

.help-icon {
  color: #909399;
  font-size: 14px;
}

.help-icon:hover {
  color: #6c63ff; /* 鼠标悬停变紫蓝色 */
}

/* 底部按钮 */
.action-footer {
  margin-top: auto; 
  padding-top: 30px;
  display: flex;
  justify-content: flex-end;
  gap: 16px;
}

.clear-btn {
  width: 120px;
  border-radius: 8px;
}

.generate-btn {
  width: 160px;
  border-radius: 8px;
  background: #6c63ff; 
  border-color: #6c63ff;
  font-size: 16px;
  font-weight: bold;
}

.generate-btn:hover {
  background: #5b54d6;
  border-color: #5b54d6;
}
</style>