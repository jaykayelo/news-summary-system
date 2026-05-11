<template>
  <div class="history-page" v-loading="loading">
    <div class="top-nav">
      <div class="nav-left">
        <h2><el-icon><Clock /></el-icon> 摘要历史记录</h2>
      </div>
      <div class="nav-buttons">
        <el-button round size="small" @click="router.push('/home')"><el-icon><HomeFilled /></el-icon> 首页</el-button>
        <el-button round size="small" @click="router.push('/profile')"><el-icon><User /></el-icon> 个人中心</el-button>
        <el-button type="primary" :icon="ArrowLeft" @click="goBack" round>返回首页</el-button>
      </div>
    </div>

    <el-card class="table-card">
      <!-- 🌟 分类筛选器 + 搜索框 -->
      <div class="filter-bar">
        <el-input v-model="searchKeyword" placeholder="搜索原文/摘要内容..." clearable
          :prefix-icon="Search" @keyup.enter="handleFilter"
          @clear="() => { searchKeyword = ''; currentPage = 1; fetchHistory() }"
          style="width:280px" />
        <el-select v-model="filterCategory" placeholder="按类别筛选" clearable @change="handleFilter"
          @clear="() => { filterCategory = ''; currentPage = 1; fetchHistory() }">
          <el-option label="全部" value="" />
          <el-option label="时政" value="时政" />
          <el-option label="科技" value="科技" />
          <el-option label="财经" value="财经" />
          <el-option label="体育" value="体育" />
          <el-option label="娱乐" value="娱乐" />
        </el-select>
      </div>

      <el-table :data="historyList" style="width: 100%" stripe border empty-text="暂无历史记录">
        <el-table-column type="index" label="序号" width="60" align="center" />
        <el-table-column prop="createTime" label="生成时间" width="180" align="center">
          <template #default="scope">
            <el-tag size="small" type="info">{{ scope.row.createTime }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="originalText" label="原文预览" show-overflow-tooltip>
          <template #default="scope">
            <span class="text-preview">{{ scope.row.originalText }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="summaryText" label="摘要预览" show-overflow-tooltip>
          <template #default="scope">
            <span class="text-preview summary-preview">{{ scope.row.summaryText }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="compressionRatio" label="压缩率" width="100" align="center">
          <template #default="scope">
            <el-tag type="success" effect="plain">{{ scope.row.compressionRatio }}%</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="category" label="类别" width="100" align="center">
          <template #default="scope">
            <el-tag :type="getCategoryTag(scope.row.category)">
              {{ scope.row.category || '其他' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="score" label="评分" width="120" align="center">
          <template #default="scope">
            <template v-if="scope.row.score">
              <el-rate :model-value="scope.row.score" disabled :colors="['#F7BA2A', '#FF9900', '#FF5900']" size="small" />
              <span style="margin-left: 6px; color: #606266; font-size: 13px;">{{ scope.row.score }}星</span>
            </template>
            <span v-else style="color: #c0c4cc; font-size: 13px;">未评分</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" align="center" fixed="right">
          <template #default="scope">
            <el-button type="primary" link @click="handleViewDetail(scope.row)">查看详情</el-button>
            <el-popconfirm title="确定要删除这条记录吗？" @confirm="deleteRecord(scope.row.id)">
              <template #reference>
                <el-button type="danger" link>删除</el-button>
              </template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-container">
        <el-pagination
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          :total="total"
          @size-change="handleSizeChange"
          @current-change="handleCurrentChange"
        />
      </div>
    </el-card>

    <!-- 详情弹窗 -->
    <el-dialog v-model="dialogVisible" title="摘要提取详情" width="60%" destroy-on-close>
      <div v-if="currentRecord">
        <el-descriptions title="基本信息" :column="2" border>
          <el-descriptions-item label="新闻标题">{{ currentRecord.title || '无标题' }}</el-descriptions-item>
          <el-descriptions-item label="生成时间">{{ currentRecord.createTime }}</el-descriptions-item>
          <el-descriptions-item label="原文长度">{{ currentRecord.originalLength || (currentRecord.originalText ? currentRecord.originalText.length : 0) }} 字</el-descriptions-item>
          <el-descriptions-item label="摘要长度">{{ currentRecord.summaryLength || (currentRecord.summaryText ? currentRecord.summaryText.length : 0) }} 字</el-descriptions-item>
        </el-descriptions>
        <el-divider />
        <div class="text-compare">
          <div class="text-box">
            <h3>📝 新闻摘要</h3>
            <p class="summary-content">{{ currentRecord.summaryText || currentRecord.summary_text }}</p>
          </div>
          <div class="text-box">
            <h3>📰 新闻原文</h3>
            <p class="original-content">{{ currentRecord.originalText || currentRecord.original_text }}</p>
          </div>
        </div>
      </div>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">关 闭</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue';
import { useRouter } from 'vue-router';
import request from '../utils/request'; // 你的 axios 封装文件
import { ElMessage } from 'element-plus';
import { ArrowLeft, Clock, View, Delete, Search, HomeFilled, User } from '@element-plus/icons-vue';

const router = useRouter();

// === 状态变量 ===
const loading = ref(false);
const historyList = ref([]);
const currentPage = ref(1);
const pageSize = ref(10);
const total = ref(0);

// 🌟 分类筛选：当前选中的类别
const filterCategory = ref('');

// 🌟 关键词搜索
const searchKeyword = ref('');

// 🌟 详情弹窗状态
const dialogVisible = ref(false);
const currentRecord = ref(null);

// === 获取数据字典 ===
const fetchHistory = async () => {
  loading.value = true;
  try {
    // 🌟 1. 启用真实的后端请求！
    const res = await request.get('/history/page', {
      params: {
        pageNum: currentPage.value,
        pageSize: pageSize.value,
        category: filterCategory.value || undefined,
        keyword: searchKeyword.value || undefined  // 🌟 支持关键词搜索
      }
    });
    if (res.data.code === 200) {
      // 适配 MyBatis-Plus 的分页返回结构（通常在 records 里）
      historyList.value = res.data.data.records || res.data.data.list;
      total.value = res.data.data.total;
    } else {
      ElMessage.error(res.data.msg || '获取历史记录失败');
    }

  } catch (error) {
    console.error('加载历史记录报错:', error);
    ElMessage.error('网络请求异常');
  } finally {
    loading.value = false;
  }
};

// 🌟 根据类别返回标签颜色类型
const getCategoryTag = (category) => {
  if (!category) return 'info' // 默认灰色
  switch (category) {
    case '时政': return 'danger' // 红色
    case '科技': return 'primary' // 蓝色
    case '财经': return 'success' // 绿色
    case '体育': return 'warning' // 橙色
    case '娱乐': return 'warning' // 橙色
    default: return 'info' // 其他都用灰色
  }
};

// 🌟 分类筛选：改变筛选条件时触发
const handleFilter = () => {
  currentPage.value = 1;  // 重置到第一页
  fetchHistory();         // 重新拉取数据
};

// === 操作方法 ===
const goBack = () => {
  router.push('/home');
};

// 🌟 查看详情：跳转到 SummaryCore 查看完整分析（词云/图表等）
const handleViewDetail = (row) => {
  // 将历史记录数据缓存到 localStorage，跳转 SummaryCore
  const sentences = (row.summaryText || '').split(/[。！？.!?]+/).filter(s => s.trim())
  const summaryData = {
    originalText: row.originalText || '',
    summaryText: row.summaryText || '',
    sentences: sentences.map((text, i) => ({ text: text.trim(), index: i, score: 1 - i * 0.1 })),
    keywords: [],
    recordId: row.id,
    historyId: row.id,
    category: row.category,
    compressionRatio: row.compressionRatio || '0'
  }
  localStorage.setItem('latestSummary', JSON.stringify(summaryData))
  localStorage.setItem('summaryFromHistory', '1')  // 🌟 标记来源：历史记录
  router.push('/summary')
}

const deleteRecord = async (id) => {
  try {
    // 假设删除接口是 DELETE /api/history/{id}
    const res = await request.delete(`/history/${id}`);
    if (res.data.code === 200) {
      ElMessage.success('删除成功');
      fetchHistory(); // 刷新列表
    } else {
      ElMessage.error('删除失败');
    }
  } catch (error) {
    ElMessage.error('删除请求异常');
  }
};

// === 分页事件 ===
const handleSizeChange = (val) => {
  pageSize.value = val;
  fetchHistory();
};

const handleCurrentChange = (val) => {
  currentPage.value = val;
  fetchHistory();
};

onMounted(() => {
  fetchHistory();
});
</script>

<style scoped>
.history-page {
  padding: 20px 40px;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  min-height: 100vh;
  box-sizing: border-box;
}

.top-nav {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: white;
  padding: 15px 30px;
  border-radius: 12px;
  margin-bottom: 20px;
  box-shadow: 0 4px 12px rgba(0,0,0,0.1);
}

.nav-left h2 {
  margin: 0;
  font-size: 20px;
  color: #303133;
  display: flex;
  align-items: center;
  gap: 8px;
}

.table-card {
  border-radius: 12px;
  border: none;
  box-shadow: 0 8px 20px rgba(0,0,0,0.08);
  min-height: calc(100vh - 140px);
}

/* 🌟 分类筛选栏 + 搜索 */
.filter-bar {
  margin-bottom: 16px;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 12px;
}

.text-preview {
  color: #606266;
  font-size: 13px;
}

.summary-preview {
  font-weight: 500;
  color: #409EFF;
}

.pagination-container {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

/* 🌟 详情弹窗样式 */
.text-compare {
  display: flex;
  gap: 20px;
  margin-top: 10px;
}

.text-box {
  flex: 1;
  padding: 16px;
  background: #f8f9fa;
  border-radius: 8px;
  max-height: 400px;
  overflow-y: auto;
}

.text-box h3 {
  margin: 0 0 12px 0;
  font-size: 16px;
  color: #303133;
}

.summary-content {
  color: #409eff;
  line-height: 1.8;
  white-space: pre-wrap;
  font-size: 14px;
}

.original-content {
  color: #606266;
  line-height: 1.8;
  white-space: pre-wrap;
  font-size: 14px;
}
</style>
