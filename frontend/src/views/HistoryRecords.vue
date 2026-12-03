<template>
  <AppShell eyebrow="history" title="历史记录" lead="每次生成都会保存在这里，只有你自己能看到。点开一条可以回看当时的句子得分和相似度图。">
    <section class="jk-card motion-fade-rise" style="--i:1">
      <div class="filters">
        <el-input v-model="keyword" placeholder="搜索标题、原文或摘要" clearable class="filter-search"
                  @keyup.enter="reload" @clear="reload" />
        <el-select v-model="category" placeholder="全部类别" clearable class="filter-cat" @change="reload">
          <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
        </el-select>
        <span class="filter-total jk-eyebrow">共 {{ total }} 条</span>
      </div>

      <el-table v-loading="loading" :data="rows" empty-text="还没有记录，去生成第一篇摘要吧" @row-click="open">
        <el-table-column label="标题" min-width="220">
          <template #default="{ row }">
            <div class="cell-title">{{ row.title || '（无标题）' }}</div>
            <div class="cell-summary">{{ row.summaryText }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类别" width="96" align="center">
          <template #default="{ row }"><span v-if="row.category" class="jk-tag">{{ row.category }}</span></template>
        </el-table-column>
        <el-table-column label="压缩率" width="96" align="right">
          <template #default="{ row }"><span class="mono">{{ row.compressionRatio != null ? row.compressionRatio + '%' : '—' }}</span></template>
        </el-table-column>
        <el-table-column label="评分" width="140" align="center">
          <template #default="{ row }">
            <el-rate v-if="row.score" :model-value="row.score" disabled size="small" />
            <span v-else class="muted">未评分</span>
          </template>
        </el-table-column>
        <el-table-column label="生成时间" width="160">
          <template #default="{ row }"><span class="mono">{{ fmtTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="" width="140" align="right">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="open(row)">查看</el-button>
            <el-popconfirm title="删除这条记录？" confirm-button-text="删除" cancel-button-text="取消" @confirm="remove(row.id)">
              <template #reference><el-button link type="danger" @click.stop>删除</el-button></template>
            </el-popconfirm>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination v-model:current-page="page" v-model:page-size="size" :page-sizes="[10, 20, 50]"
                       :total="total" layout="total, sizes, prev, pager, next" background
                       @size-change="reload" @current-change="fetch" />
      </div>
    </section>
  </AppShell>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppShell from '../components/AppShell.vue'
import request from '../utils/request'

const CATEGORIES = ['时政', '科技', '财经', '体育', '娱乐']
const router = useRouter()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const category = ref('')

const fmtTime = t => (t ? String(t).replace('T', ' ').slice(0, 16) : '—')

const fetch = async () => {
  loading.value = true
  try {
    const { data } = await request.get('/history/page', {
      params: { pageNum: page.value, pageSize: size.value, category: category.value || undefined, keyword: keyword.value.trim() || undefined }
    })
    if (data.code !== 200) { ElMessage.error(data.message || '读取失败'); return }
    rows.value = data.data.records || []
    total.value = Number(data.data.total) || 0
    // 删除最后一页的最后一条后自动回到上一页
    if (!rows.value.length && page.value > 1 && total.value > 0) { page.value -= 1; return fetch() }
  } catch {
    ElMessage.error('读取历史记录失败')
  } finally {
    loading.value = false
  }
}
const reload = () => { page.value = 1; fetch() }

const open = row => router.push({ path: '/summary', query: { id: row.id } })

const remove = async id => {
  try {
    const { data } = await request.delete(`/history/${id}`)
    if (data.code === 200) { ElMessage.success('已删除'); fetch() }
    else ElMessage.error(data.message || '删除失败')
  } catch {
    ElMessage.error('删除失败')
  }
}

onMounted(fetch)
</script>

<style scoped>
.filters { display: flex; gap: var(--space-3); align-items: center; flex-wrap: wrap; margin-bottom: var(--space-4); }
.filter-search { width: min(100%, 20rem); }
.filter-cat { width: 9rem; }
.filter-total { margin-left: auto; }
.cell-title { color: var(--text); font-weight: var(--weight-medium); }
.cell-summary { color: var(--text-muted); font-size: var(--text-xs); overflow: hidden; text-overflow: ellipsis;
                display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
.mono { font-family: var(--font-mono); font-size: var(--text-xs); color: var(--text-muted); }
.muted { color: var(--text-faint); font-size: var(--text-xs); }
:deep(.el-table__row) { cursor: pointer; }
.pager { display: flex; justify-content: flex-end; margin-top: var(--space-4); }
</style>
