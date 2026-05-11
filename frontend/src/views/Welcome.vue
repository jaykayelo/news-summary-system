<template>
  <div class="welcome-container">
    <!-- 顶部欢迎区域 -->
    <div class="welcome-hero">
      <h1 class="hero-title">欢迎使用新闻摘要自动生成系统</h1>
      <p class="hero-subtitle">
        基于改进 TextRank 算法，为您提供高效、精准的长文本核心内容提取服务。
      </p>
      <el-button type="primary" size="large" class="start-btn" @click="goToSummary">
        开始提取摘要 →
      </el-button>
    </div>

    <!-- 系统运行概况统计 -->
    <div class="stat-section">
      <h3 class="section-title">系统运行概况</h3>
      <el-row :gutter="24">
        <el-col :span="8">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-title">已生成摘要总数</div>
            <div class="stat-value">{{ stats.totalCount }} <span class="stat-unit">篇</span></div>
            <div class="stat-desc">昨日新增 +{{ stats.yesterdayCount || 0 }}</div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-title">累计处理字数</div>
            <div class="stat-value">{{ stats.totalWords.toLocaleString() }} <span class="stat-unit">字</span></div>
            <div class="stat-desc">算法平均压缩率 {{ stats.avgRatio }}%</div>
          </el-card>
        </el-col>
        <el-col :span="8">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-title">系统平稳运行</div>
            <div class="stat-value">{{ stats.runningDays }} <span class="stat-unit">天</span></div>
            <div class="stat-desc">核心服务状态：良好</div>
          </el-card>
        </el-col>
      </el-row>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import request from '../utils/request'  // 🌟 从 Home.vue 复制过来的正确路径

const router = useRouter()

// 1. 定义响应式变量，存放统计数据（初始值防止白屏）
const stats = ref({
  totalCount: 0,
  totalWords: 0,
  runningDays: 1,
  avgRatio: '0.00'
})

// 2. 获取统计数据函数
const fetchStats = async () => {
  try {
    const res = await request.get('/summary/stats')
    if (res.data.code === 200) {
      stats.value = res.data.data  // ✅ 更新为真实数据
    }
  } catch (error) {
    console.error('获取系统概况失败', error)
  }
}

// 3. 页面加载后自动拉取数据
onMounted(() => {
  fetchStats()
})

// 跳转到摘要生成页
const goToSummary = () => {
  router.push('/home')
}
</script>

<style scoped>
.welcome-container {
  padding: 20px;
  max-width: 1200px;
  margin: 0 auto;
}

/* 欢迎大卡片 */
.welcome-hero {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-radius: 12px;
  padding: 60px 40px;
  color: white;
  text-align: center;
  margin-bottom: 40px;
  box-shadow: 0 10px 20px rgba(0, 0, 0, 0.1);
}

.hero-title {
  font-size: 32px;
  margin-bottom: 16px;
  font-weight: bold;
}

.hero-subtitle {
  font-size: 16px;
  opacity: 0.9;
  margin-bottom: 30px;
}

.start-btn {
  font-size: 16px;
  padding: 12px 30px;
  border-radius: 8px;
  transition: transform 0.2s;
}

.start-btn:hover {
  transform: translateY(-2px);
}

/* 统计区域 */
.section-title {
  font-size: 20px;
  color: #333;
  margin-bottom: 20px;
  font-weight: 600;
  border-left: 4px solid #667eea;
  padding-left: 10px;
}

.stat-card {
  text-align: center;
  padding: 20px 0;
  border-radius: 10px;
  transition: transform 0.2s;
}

.stat-card:hover {
  transform: translateY(-4px);
}

.stat-title {
  color: #909399;
  font-size: 14px;
  margin-bottom: 10px;
}

.stat-value {
  font-size: 36px;
  font-weight: bold;
  color: #303133;
  margin-bottom: 10px;
}

.stat-unit {
  font-size: 16px;
  font-weight: normal;
  color: #606266;
}

.stat-desc {
  font-size: 12px;
  color: #67c23a; /* 绿色提示字 */
}
</style>
