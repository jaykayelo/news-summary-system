<template>
  <div class="admin-container">
    <!-- 顶部导航 -->
    <div class="header-card">
      <div class="header-left">
        <el-icon class="title-icon"><Setting /></el-icon>
        <span class="title-text">系统管理</span>
        <span class="subtitle-text">admin console</span>
      </div>
      <div class="header-right">
        <el-button round class="nav-btn" @click="router.push('/home')">
          <el-icon><HomeFilled /></el-icon> 返回首页
        </el-button>
        <el-button round type="danger" plain class="nav-btn logout-btn" @click="logout">
          <el-icon><SwitchButton /></el-icon> 退出登录
        </el-button>
      </div>
    </div>

    <!-- 主内容区 -->
    <div class="main-content-card">
      <el-tabs v-model="activeTab" class="admin-tabs">
        <!-- Tab 1: 用户管理 -->
        <el-tab-pane name="users">
          <template #label>
            <span class="tab-label"><el-icon><User /></el-icon> 用户管理</span>
          </template>

          <div class="section-toolbar">
            <el-input v-model="userKeyword" placeholder="搜索用户名/姓名..." clearable style="width:260px"
              :prefix-icon="Search" @keyup.enter="fetchUsers" @clear="() => { userKeyword = ''; userPageNum = 1; fetchUsers() }" />
            <el-button type="primary" @click="fetchUsers"><el-icon><Search /></el-icon> 查询</el-button>
          </div>

          <el-table :data="userList" stripe v-loading="userLoading" style="width:100%">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="username" label="用户名" width="140" />
            <el-table-column prop="realName" label="真实姓名" width="120" />
            <el-table-column prop="role" label="角色" width="90">
              <template #default="{ row }">
                <el-tag :type="row.role === 1 ? 'danger' : 'info'" size="small">
                  {{ row.role === 1 ? '管理员' : '普通用户' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 0 ? 'success' : 'danger'" size="small">
                  {{ row.status === 0 ? '正常' : '禁用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="注册时间" width="180" />
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <el-button size="small" :type="row.status === 0 ? 'warning' : 'success'"
                  @click="toggleUserStatus(row)">
                  {{ row.status === 0 ? '禁用' : '启用' }}
                </el-button>
                <el-popconfirm title="确定删除此用户？" @confirm="deleteUser(row.id)" confirm-button-text="确定" cancel-button-text="取消">
                  <template #reference>
                    <el-button size="small" type="danger">删除</el-button>
                  </template>
                </el-popconfirm>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-wrap" v-if="userTotal > 0">
            <el-pagination background layout="total, prev, pager, next" :total="userTotal"
              v-model:current-page="userPageNum" :page-size="10" @current-change="fetchUsers" />
          </div>
        </el-tab-pane>

        <!-- Tab 2: 摘要记录管理 -->
        <el-tab-pane name="records">
          <template #label>
            <span class="tab-label"><el-icon><Document /></el-icon> 摘要记录</span>
          </template>

          <div class="stats-row">
            <div class="stat-card"><div class="stat-num">{{ stats.totalRecords || 0 }}</div><div class="stat-label">总摘要数</div></div>
          </div>

          <div class="section-toolbar">
            <el-input v-model="recordKeyword" placeholder="搜索标题/原文..." clearable style="width:300px"
              :prefix-icon="Search" @keyup.enter="fetchRecords" @clear="() => { recordKeyword = ''; recordPageNum = 1; fetchRecords() }" />
            <el-button type="primary" @click="fetchRecords"><el-icon><Search /></el-icon> 查询</el-button>
          </div>

          <el-table :data="recordList" stripe v-loading="recordLoading" style="width:100%">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="title" label="标题" min-width="160" show-overflow-tooltip />
            <el-table-column label="原文预览" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">{{ (row.originalText || '').slice(0, 80) + '...' }}</template>
            </el-table-column>
            <el-table-column prop="summaryLength" label="原文字数" width="95" />
            <el-table-column prop="sentenceCount" label="句子数" width="80" />
            <el-table-column prop="userId" label="用户ID" width="80" />
            <el-table-column prop="createTime" label="生成时间" width="170" />
          </el-table>

          <div class="pagination-wrap" v-if="recordTotal > 0">
            <el-pagination background layout="total, prev, pager, next" :total="recordTotal"
              v-model:current-page="recordPageNum" :page-size="10" @current-change="fetchRecords" />
          </div>
        </el-tab-pane>

        <!-- Tab 3: 公告管理 -->
        <el-tab-pane name="announcements">
          <template #label>
            <span class="tab-label"><el-icon><Bell /></el-icon> 公告管理</span>
          </template>

          <div class="section-toolbar">
            <el-button type="primary" @click="showAnnounceDialog()"><el-icon><Plus /></el-icon> 新增公告</el-button>
          </div>

          <el-table :data="announceList" stripe v-loading="announceLoading" style="width:100%">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
            <el-table-column prop="content" label="内容预览" min-width="250" show-overflow-tooltip>
              <template #default="{ row }">{{ stripHtml(row.content).slice(0, 80) }}</template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
                  {{ row.status === 1 ? '已发布' : '草稿' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="author" label="作者" width="110" />
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button size="small" :type="row.status === 1 ? 'warning' : 'success'"
                  @click="toggleAnnounceStatus(row)">
                  {{ row.status === 1 ? '撤回' : '发布' }}
                </el-button>
                <el-button size="small" type="primary" @click="showAnnounceDialog(row)">编辑</el-button>
                <el-popconfirm title="确定删除？" @confirm="deleteAnnounce(row.id)" confirm-button-text="确定" cancel-button-text="取消">
                  <template #reference>
                    <el-button size="small" type="danger">删除</el-button>
                  </template>
                </el-popconfirm>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <!-- Tab 4: 停用词管理 -->
        <el-tab-pane name="stopwords">
          <template #label>
            <span class="tab-label"><el-icon><Reading /></el-icon> 停用词库</span>
          </template>

          <div class="section-toolbar">
            <el-input v-model="stopwordKeyword" placeholder="搜索停用词..." clearable style="width:220px"
              :prefix-icon="Search" @keyup.enter="fetchStopwords" @clear="() => { stopwordKeyword = ''; stopwordPageNum = 1; fetchStopwords() }" />
            <el-button type="primary" @click="fetchStopwords"><el-icon><Search /></el-icon> 搜索</el-button>
            <el-button type="success" @click="showStopwordDialog()"><el-icon><Plus /></el-icon> 添加</el-button>
            <el-button type="warning" @click="showBatchDialog()"><el-icon><Upload /></el-icon> 批量导入</el-button>
          </div>

          <el-table :data="stopwordList" stripe v-loading="stopwordLoading" style="width:100%">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="word" label="停用词" width="200" />
            <el-table-column prop="category" label="分类" width="130" />
            <el-table-column prop="source" label="来源" width="120" />
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-popconfirm title="确定删除此停用词？" @confirm="deleteStopword(row.id)" confirm-button-text="确定" cancel-button-text="取消">
                  <template #reference>
                    <el-button size="small" type="danger">删除</el-button>
                  </template>
                </el-popconfirm>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-wrap" v-if="stopwordTotal > 0">
            <el-pagination background layout="total, prev, pager, next" :total="stopwordTotal"
              v-model:current-page="stopwordPageNum" :page-size="20" @current-change="fetchStopwords" />
          </div>
        </el-tab-pane>

        <!-- Tab 5: 违禁词管理 -->
        <el-tab-pane name="bannedwords">
          <template #label>
            <span class="tab-label"><el-icon><CircleClose /></el-icon> 违禁词管理</span>
          </template>

          <div class="section-toolbar">
            <el-input v-model="bannedKeyword" placeholder="搜索违禁词..." clearable style="width:260px"
              :prefix-icon="Search" @keyup.enter="fetchBannedWords" @clear="() => { bannedKeyword = ''; bannedPageNum = 1; fetchBannedWords() }" />
            <el-button type="primary" @click="fetchBannedWords"><el-icon><Search /></el-icon> 查询</el-button>
            <el-button type="success" @click="showBannedDialog()"><el-icon><Plus /></el-icon> 添加违禁词</el-button>
            <el-button type="warning" @click="showBatchBannedDialog()"><el-icon><Upload /></el-icon> 批量导入</el-button>
            <el-button type="info" @click="exportBannedWords()"><el-icon><Download /></el-icon> 导出 Word</el-button>
          </div>

          <el-table :data="bannedList" stripe v-loading="bannedLoading" style="width:100%">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="word" label="违禁词" min-width="150" show-overflow-tooltip />
            <el-table-column prop="category" label="分类" width="120">
              <template #default="{ row }">
                <el-tag size="small" :type="categoryTagType(row.category)">{{ row.category || '未分类' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '禁用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="创建时间" width="170" />
            <el-table-column label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-popconfirm title="确定删除此违禁词？" @confirm="deleteBanned(row.id)" confirm-button-text="确定" cancel-button-text="取消">
                  <template #reference>
                    <el-button size="small" type="danger">删除</el-button>
                  </template>
                </el-popconfirm>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-wrap" v-if="bannedTotal > 0">
            <el-pagination background layout="total, prev, pager, next" :total="bannedTotal"
              v-model:current-page="bannedPageNum" :page-size="10" @current-change="fetchBannedWords" />
          </div>

          <!-- 添加违禁词弹窗 -->
          <el-dialog v-model="bannedVisible" title="添加违禁词" width="450px" :close-on-click-modal="false">
            <el-form :model="bannedForm" label-width="80px">
              <el-form-item label="违禁词">
                <el-input v-model="bannedForm.word" placeholder="输入违禁词内容" />
              </el-form-item>
            </el-form>
            <template #footer>
              <el-button @click="bannedVisible = false">取消</el-button>
              <el-button type="primary" @click="addBanned" :loading="bannedSaving">添加</el-button>
            </template>
          </el-dialog>

          <!-- 批量导入违禁词弹窗 -->
          <el-dialog v-model="batchBannedVisible" title="批量导入违禁词" width="500px" :close-on-click-modal="false">
            <p style="color:var(--text-muted);margin-bottom:12px">每行一个违禁词，支持批量粘贴：</p>
            <el-input v-model="batchBannedText" type="textarea" :rows="8" placeholder="暴力&#10;色情&#10;赌博&#10;毒品&#10;...（每行一个）" />
            <template #footer>
              <el-button @click="batchBannedVisible = false">取消</el-button>
              <el-button type="primary" @click="batchImportBanned" :loading="batchBannedImporting">导入</el-button>
            </template>
          </el-dialog>
        </el-tab-pane>

        <!-- Tab 6: 管理员审核 -->
        <el-tab-pane name="admin-apply">
          <template #label>
            <span class="tab-label"><el-icon><Stamp /></el-icon> 管理员审核</span>
          </template>

          <div class="section-toolbar">
            <el-input v-model="applyKeyword" placeholder="搜索用户名/邮箱..." clearable style="width:240px"
              :prefix-icon="Search" @keyup.enter="fetchApplies" @clear="() => { applyKeyword = ''; applyPageNum = 1; fetchApplies() }" />
            <el-select v-model="applyStatusFilter" placeholder="状态筛选" clearable style="width:140px" @change="fetchApplies">
              <el-option label="待审核" :value="0" />
              <el-option label="已通过" :value="1" />
              <el-option label="已拒绝" :value="2" />
            </el-select>
            <el-button type="primary" @click="fetchApplies"><el-icon><Search /></el-icon> 查询</el-button>
          </div>

          <el-table :data="applyList" stripe v-loading="applyLoading" style="width:100%">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="username" label="用户名" width="130" />
            <el-table-column prop="email" label="邮箱" width="200" />
            <el-table-column prop="reason" label="申请理由" min-width="180" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="90">
              <template #default="{ row }">
                <el-tag v-if="row.status === 0" type="warning" size="small">待审核</el-tag>
                <el-tag v-else-if="row.status === 1" type="success" size="small">已通过</el-tag>
                <el-tag v-else type="danger" size="small">已拒绝</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="applyTime" label="申请时间" width="170">
              <template #default="{ row }">{{ formatTime(row.applyTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.status === 0" type="success" size="small" @click="handleReview(row, 1)">通过</el-button>
                <el-button v-if="row.status === 0" type="danger" size="small" @click="handleReview(row, 2)">拒绝</el-button>
                <el-button type="primary" size="small" link @click="showApplyDetail(row)">详情</el-button>
                <el-button type="danger" size="small" link @click="deleteApply(row.id)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-wrap">
            <el-pagination
              v-model:current-page="applyPageNum"
              v-model:page-size="applyPageSize"
              :total="applyTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next"
              @size-change="fetchApplies"
              @current-change="fetchApplies"
            />
          </div>
        </el-tab-pane>

        <!-- 🌟 Tab 7: 操作日志 -->
        <el-tab-pane name="operation-log">
          <template #label>
            <span class="tab-label"><el-icon><List /></el-icon> 操作日志</span>
          </template>

          <div class="section-toolbar">
            <el-select v-model="logActionFilter" placeholder="操作类型" clearable style="width:160px" @change="fetchLogs">
              <el-option label="全部" value="" />
              <el-option label="登录" value="LOGIN" />
              <el-option label="退出" value="LOGOUT" />
              <el-option label="生成摘要" value="SUMMARIZE" />
              <el-option label="用户管理" value="USER_MGMT" />
              <el-option label="内容管理" value="CONTENT_MGMT" />
              <el-option label="系统设置" value="SYSTEM" />
            </el-select>
            <el-date-picker v-model="logDateRange" type="daterange" range-separator="至" start-placeholder="开始日期"
              end-placeholder="结束日期" value-format="YYYY-MM-DD" style="width:260px" @change="fetchLogs" />
            <el-button type="primary" @click="fetchLogs"><el-icon><Search /></el-icon> 查询</el-button>
          </div>

          <el-table :data="logList" stripe v-loading="logLoading" style="width:100%" default-sort="{ prop: 'createTime', order: 'descending' }">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="operatorName" label="操作人" width="110" />
            <el-table-column prop="action" label="操作类型" width="120">
              <template #default="{ row }">
                <el-tag :type="getLogActionTag(row.action)" size="small">{{ getLogActionText(row.action) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="description" label="操作描述" min-width="250" show-overflow-tooltip />
            <el-table-column prop="ipAddress" label="IP地址" width="150" />
            <el-table-column prop="createTime" label="操作时间" width="170" />
          </el-table>

          <div class="pagination-wrap" v-if="logTotal > 0">
            <el-pagination background layout="total, prev, pager, next" :total="logTotal"
              v-model:current-page="logPageNum" :page-size="20" @current-change="fetchLogs" />
          </div>
        </el-tab-pane>

      </el-tabs>

      <!-- 🌟 公告编辑弹窗 -->
      <el-dialog v-model="announceVisible" :title="announceForm.id ? '编辑公告' : '新增公告'" width="600px" :close-on-click-modal="false">
        <el-form label-width="80px">
          <el-form-item label="标题">
            <el-input v-model="announceForm.title" placeholder="请输入公告标题" maxlength="100" show-word-limit />
          </el-form-item>
          <el-form-item label="内容">
            <el-input v-model="announceForm.content" type="textarea" :rows="5" placeholder="请输入公告内容" maxlength="2000" show-word-limit />
          </el-form-item>
          <el-form-item label="作者">
            <el-input v-model="announceForm.author" placeholder="请输入作者" />
          </el-form-item>
          <el-form-item label="状态">
            <el-radio-group v-model="announceForm.status">
              <el-radio :value="1">已发布</el-radio>
              <el-radio :value="0">草稿</el-radio>
            </el-radio-group>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="announceVisible = false">取消</el-button>
          <el-button type="primary" @click="saveAnnounce" :loading="announceSaving">保存</el-button>
        </template>
      </el-dialog>
    </div>
    </div>
  </template>

  <script setup>
import { clearSession } from '../utils/auth'
import { ref, reactive, onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Setting, User, Document, Bell, Reading, Plus, Upload, SwitchButton, HomeFilled, CircleClose, Download, Lock, Edit, Delete, Stamp, List } from '@element-plus/icons-vue'
import request from '../utils/request'

const router = useRouter()

const escapeHtml = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]))
const formatTime = (t) => {
  if (!t) return '-'
  const d = new Date(String(t).replace(' ', 'T'))
  if (Number.isNaN(d.getTime())) return String(t)
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}
const activeTab = ref('users')

// ====== 违禁词管理 ======
const bannedList = ref([])
const bannedLoading = ref(false)
const bannedTotal = ref(0)
const bannedPageNum = ref(1)
const bannedKeyword = ref('')
const bannedVisible = ref(false)
const bannedForm = ref({ word: '' })
const bannedSaving = ref(false)
const batchBannedVisible = ref(false)
const batchBannedText = ref('')
const batchBannedImporting = ref(false)

// 违禁词分类标签颜色映射
const categoryTagType = (category) => {
  const map = { '政治': 'danger', '暴力': 'warning', '色情': '', '广告': 'info', '其他': 'info' }
  return map[category] || 'info'
}

// 分页查询违禁词
const fetchBannedWords = async () => {
  bannedLoading.value = true
  try {
    const res = await request.get('/banned-word/page', {
      params: { pageNum: bannedPageNum.value, pageSize: 10, keyword: bannedKeyword.value || undefined }
    })
    if (res.data.code === 200) {
      bannedList.value = res.data.data.records || []
      bannedTotal.value = res.data.data.total || 0
    } else {
      ElMessage.error(res.data.message || '查询失败')
    }
  } catch (err) {
    console.error('查询违禁词失败:', err)
    ElMessage.error('查询违禁词失败')
  } finally {
    bannedLoading.value = false
  }
}

// 打开添加弹窗
const showBannedDialog = () => {
  bannedForm.value = { word: '' }
  bannedVisible.value = true
}

// 添加单个违禁词
const addBanned = async () => {
  if (!bannedForm.value.word || !bannedForm.value.word.trim()) {
    ElMessage.warning('请输入违禁词内容')
    return
  }
  bannedSaving.value = true
  try {
    const res = await request.post('/banned-word', { word: bannedForm.value.word.trim() })
    if (res.data.code === 200) {
      ElMessage.success('添加成功')
      bannedVisible.value = false
      fetchBannedWords()
    } else {
      ElMessage.error(res.data.message || '添加失败')
    }
  } catch (err) {
    console.error('添加失败:', err)
    ElMessage.error('添加失败')
  } finally {
    bannedSaving.value = false
  }
}

// 批量导入违禁词
const batchImportBanned = async () => {
  if (!batchBannedText.value || !batchBannedText.value.trim()) {
    ElMessage.warning('请输入要导入的违禁词内容')
    return
  }
  const words = batchBannedText.value.split('\n').map(w => w.trim()).filter(w => w.length > 0)
  if (words.length === 0) {
    ElMessage.warning('未检测到有效的违禁词（每行一个）')
    return
  }
  batchBannedImporting.value = true
  try {
    const res = await request.post('/banned-word/batch', words)
    if (res.data.code === 200) {
      ElMessage.success(`批量导入成功，新增 ${res.data.data} 个违禁词`)
      batchBannedVisible.value = false
      batchBannedText.value = ''
      fetchBannedWords()
    } else {
      ElMessage.error(res.data.message || '导入失败')
    }
  } catch (err) {
    console.error('批量导入失败:', err)
    ElMessage.error('批量导入失败')
  } finally {
    batchBannedImporting.value = false
  }
}

// 删除违禁词
const deleteBanned = async (id) => {
  try {
    const res = await request.delete(`/banned-word/${id}`)
    if (res.data.code === 200) {
      ElMessage.success('删除成功')
      fetchBannedWords()
    } else {
      ElMessage.error(res.data.message || '删除失败')
    }
  } catch (err) {
    console.error('删除失败:', err)
    ElMessage.error('删除失败')
  }
}
// ===========================

// ====== 导出 Word 功能 ======
const exportBannedWords = async () => {
  try {
    // 1. 准备 Word 内容
    const content = `
    <html xmlns:o='urn:schemas-microsoft-com:office:office' xmlns:w='urn:schemas-microsoft-com:office:word' xmlns='http://www.w3.org/TR/REC-html40'>
    <head><meta charset='utf-8'></head>
    <body>
      <table border="1" style="border-collapse: collapse; width: 100%;">
        <thead>
          <tr style="background-color: #f1f0ef;">
            <th>ID</th><th>违禁词</th><th>创建时间</th>
          </tr>
        </thead>
        <tbody>
          ${bannedList.value.map(item => `
          <tr>
            <td style="text-align: center;">${item.id}</td>
            <td>${item.word}</td>
            <td>${item.createTime}</td>
          </tr>
          `).join('')}
        </tbody>
      </table>
    </body>
    </html>`;

    // 2. 调用浏览器原生"另存为"选择器
    if ('showSaveFilePicker' in window) {
      const handle = await window.showSaveFilePicker({
        suggestedName: `违禁词列表_${new Date().toLocaleDateString().replace(/\//g, '-')}.doc`,
        types: [{
          description: 'Word 文档',
          accept: { 'application/msword': ['.doc'] },
        }],
      });
      // 3. 写入文件
      const writable = await handle.createWritable();
      await writable.write(content);
      await writable.close();
      ElMessage.success('文件已保存到指定位置');
    } else {
      // 兜底方案：如果浏览器版本太低不支持 picker，则走普通下载
      const blob = new Blob([content], { type: 'application/msword' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `违禁词列表.doc`;
      a.click();
      URL.revokeObjectURL(url);
      ElMessage.warning('当前浏览器版本较低，已自动下载到默认目录');
    }
  } catch (err) {
    // 用户点击"取消"保存时，会进入这里，不需要报具体的错
    if (err.name !== 'AbortError') {
      console.error(err);
      ElMessage.error('保存失败');
    }
  }
};
// =========================================================

// ==================== 用户管理 ====================
const userList = ref([])
const userLoading = ref(false)
const userTotal = ref(0)
const userPageNum = ref(1)
const userKeyword = ref('')

const fetchUsers = async () => {
  userLoading.value = true
  try {
    const res = await request.get('/admin/users', {
      params: { pageNum: userPageNum.value, pageSize: 10, keyword: userKeyword.value || undefined }
    })
    if (res.data.code === 200) {
      const page = res.data.data
      userList.value = page.records || []
      userTotal.value = page.total || 0
    }
  } catch (e) { console.error(e) }
  finally { userLoading.value = false }
}

const toggleUserStatus = async (row) => {
  try {
    const newStatus = row.status === 0 ? 1 : 0
    const res = await request.put(`/admin/users/${row.id}/status?status=${newStatus}`)
    if (res.data.code === 200) {
      ElMessage.success('操作成功')
      fetchUsers()
    }
  } catch (e) { console.error(e) }
}

const deleteUser = async (id) => {
  try {
    const res = await request.delete(`/admin/users/${id}`)
    if (res.data.code === 200) { ElMessage.success('已删除'); fetchUsers() }
  } catch (e) { console.error(e) }
}

// ==================== 摘要记录管理 ====================
const recordList = ref([])
const recordLoading = ref(false)
const recordTotal = ref(0)
const recordPageNum = ref(1)
const recordKeyword = ref('')
const stats = reactive({ totalRecords: 0 })

const fetchRecords = async () => {
  recordLoading.value = true
  try {
    const res = await request.get('/admin/records', {
      params: { pageNum: recordPageNum.value, pageSize: 10, keyword: recordKeyword.value || undefined }
    })
    if (res.data.code === 200) {
      const page = res.data.data
      recordList.value = page.records || []
      recordTotal.value = page.total || 0
    }
  } catch (e) { console.error(e) }
  finally { recordLoading.value = false }
}

const fetchStats = async () => {
  try {
    const res = await request.get('/admin/records/stats')
    if (res.data.code === 200) Object.assign(stats, res.data.data)
  } catch (e) { /* ignore */ }
}

// ==================== 公告管理 ====================
const announceList = ref([])
const announceLoading = ref(false)
const announceVisible = ref(false)
const announceSaving = ref(false)
const announceForm = reactive({ id: null, title: '', content: '', author: '系统管理员', status: 1 })

const fetchAnnouncements = async () => {
  announceLoading.value = true
  try {
    const res = await request.get('/admin/announcements')
    if (res.data.code === 200) announceList.value = res.data.data || []
  } catch (e) { console.error(e) }
  finally { announceLoading.value = false }
}

const showAnnounceDialog = (row) => {
  if (row) Object.assign(announceForm, { id: row.id, title: row.title, content: row.content, author: row.author || '系统管理员', status: row.status })
  else Object.assign(announceForm, { id: null, title: '', content: '', author: '系统管理员', status: 1 })
  announceVisible.value = true
}

const saveAnnounce = async () => {
  if (!announceForm.title.trim()) return ElMessage.warning('请输入标题')
  announceSaving.value = true
  try {
    const res = await request.post('/admin/announcements', {
      title: announceForm.title, content: announceForm.content,
      author: announceForm.author, status: announceForm.status
    })
    if (res.data.code === 200) { ElMessage.success(announceForm.id ? '更新成功' : '新增成功'); announceVisible.value = false; fetchAnnouncements() }
  } catch (e) { console.error(e) }
  finally { announceSaving.value = false }
}

const toggleAnnounceStatus = async (row) => {
  try {
    const newStatus = row.status === 1 ? 0 : 1
    const res = await request.put(`/admin/announcements/${row.id}/status?status=${newStatus}`)
    if (res.data.code === 200) { ElMessage.success('操作成功'); fetchAnnouncements() }
  } catch (e) { console.error(e) }
}

const deleteAnnounce = async (id) => {
  try {
    const res = await request.delete(`/admin/announcements/${id}`)
    if (res.data.code === 200) { ElMessage.success('已删除'); fetchAnnouncements() }
  } catch (e) { console.error(e) }
}

const stripHtml = (html) => { if (!html) return ''; return html.replace(/<[^>]+>/g, '') }

// ==================== 停用词管理 ====================
const stopwordList = ref([])
const stopwordLoading = ref(false)
const stopwordTotal = ref(0)
const stopwordPageNum = ref(1)
const stopwordKeyword = ref('')
const stopwordVisible = ref(false)
const stopwordSaving = ref(false)
const stopwordForm = reactive({ word: '', category: '通用', source: '手动添加' })

const batchVisible = ref(false)
const batchText = ref('')
const batchImporting = ref(false)

const fetchStopwords = async () => {
  stopwordLoading.value = true
  try {
    let res
    if (stopwordKeyword.value) {
      res = await request.get('/admin/stopwords/search', { params: { keyword: stopwordKeyword.value } })
      if (res.data.code === 200) { stopwordList.value = res.data.data || []; stopwordTotal.value = 0 }
    } else {
      res = await request.get('/admin/stopwords', { params: { pageNum: stopwordPageNum.value, pageSize: 20 } })
      if (res.data.code === 200) { const p = res.data.data; stopwordList.value = p.records || []; stopwordTotal.value = p.total || 0 }
    }
  } catch (e) { console.error(e) }
  finally { stopwordLoading.value = false }
}

const addStopword = async () => {
  if (!stopwordForm.word.trim()) return ElMessage.warning('请输入停用词')
  stopwordSaving.value = true
  try {
    const res = await request.post('/admin/stopwords', stopwordForm)
    if (res.data.code === 200) { ElMessage.success('添加成功'); stopwordVisible.value = false; fetchStopwords() }
  } catch (e) { console.error(e) }
  finally { stopwordSaving.value = false }
}

const deleteStopword = async (id) => {
  try {
    const res = await request.delete(`/admin/stopwords/${id}`)
    if (res.data.code === 200) { ElMessage.success('已删除'); fetchStopwords() }
  } catch (e) { console.error(e) }
}

const showBatchDialog = () => { batchText.value = ''; batchVisible.value = true }

const batchImport = async () => {
  const words = batchText.value.split('\n').map(w => w.trim()).filter(w => w.length > 0)
  if (words.length === 0) return ElMessage.warning('请输入至少一个停用词')
  batchImporting.value = true
  try {
    const res = await request.post('/admin/stopwords/batch', words)
    if (res.data.code === 200) { ElMessage.success(`成功导入 ${res.data.data || words.length} 条`); batchVisible.value = false; fetchStopwords() }
  } catch (e) { console.error(e) }
  finally { batchImporting.value = false }
}

// ========== 管理员审核 ==========
const applyKeyword = ref('')
const applyStatusFilter = ref(null)
const applyList = ref([])
const applyLoading = ref(false)
const applyPageNum = ref(1)
const applyPageSize = ref(10)
const applyTotal = ref(0)

const fetchApplies = async () => {
  applyLoading.value = true
  try {
    const res = await request.get('/admin-apply/page', {
      params: {
        pageNum: applyPageNum.value,
        pageSize: applyPageSize.value,
        keyword: applyKeyword.value || undefined,
        status: applyStatusFilter.value
      }
    })
    if (res.data.code === 200) {
      applyList.value = res.data.data.records || []
      applyTotal.value = res.data.data.total || 0
    } else {
      ElMessage.error(res.data.message || '查询失败')
    }
  } catch (err) {
    console.error('查询管理员申请失败:', err)
    ElMessage.error('查询失败')
  } finally {
    applyLoading.value = false
  }
}

// 审核操作（通过/拒绝）
const handleReview = async (row, status) => {
  const action = status === 1 ? '通过' : '拒绝'
  let reviewNote
  try {
    if (status === 1) {
      await ElMessageBox.confirm(`确定通过用户「${row.username}」的管理员申请？`, '审核确认', {
        confirmButtonText: '确定通过', cancelButtonText: '取消', type: 'success'
      })
    } else {
      const { value } = await ElMessageBox.prompt(`拒绝用户「${row.username}」的申请，可填写原因（申请人登录时可见）`, '审核确认', {
        confirmButtonText: '确定拒绝', cancelButtonText: '取消', inputPlaceholder: '拒绝原因（选填，≤200 字）',
        inputValidator: (v) => !v || v.length <= 200 || '最多 200 字'
      })
      reviewNote = value || undefined
    }
  } catch { return }
  try {
    const res = await request.put(`/admin-apply/review/${row.id}`, null, { params: { status, reviewNote } })
    if (res.data.code === 200) {
      ElMessage.success(res.data.message || `${action}成功`)
      fetchApplies()
    } else {
      ElMessage.error(res.data.message || '操作失败')
    }
  } catch (err) {
    console.error(err)
  }
}

// 查看详情
const showApplyDetail = async (row) => {
  try {
    const res = await request.get(`/admin-apply/${row.id}`)
    if (res.data.code === 200) {
      const raw = res.data.data
      const d = Object.fromEntries(Object.entries(raw).map(([k, v]) => [k, typeof v === 'string' ? escapeHtml(v) : v]))
      ElMessageBox.alert(
        `<div style="line-height:1.8">
          <p><b>用户名：</b>${d.username}</p>
          <p><b>邮箱：</b>${d.email}</p>
          <p><b>真实姓名：</b>${d.realName || '-'}</p>
          <p><b>申请理由：</b>${d.reason || '-'}</p>
          <p><b>状态：</b>${d.status === 0 ? '待审核' : d.status === 1 ? '已通过' : '已拒绝'}</p>
          <p><b>申请时间：</b>${escapeHtml(formatTime(raw.applyTime))}</p>
          ${d.reviewNote ? `<p><b>审核备注：</b>${d.reviewNote}</p>` : ''}
        </div>`,
        '申请详情',
        { dangerouslyUseHTMLString: true, customStyle: 'width:420px' }
      )
    }
  } catch (err) { if (err !== 'cancel') console.error(err) }
}

// 删除申请记录
const deleteApply = async (id) => {
  try {
    await ElMessageBox.confirm('确定删除该申请记录？', '提示', { type: 'warning' })
    const res = await request.delete(`/admin-apply/${id}`)
    if (res.data.code === 200) {
      ElMessage.success('删除成功')
      fetchApplies()
    } else { ElMessage.error(res.data.message || '删除失败') }
  } catch (err) { if (err !== 'cancel') console.error(err) }
}

// ========== 🌟 操作日志 ==========
const logList = ref([])
const logLoading = ref(false)
const logTotal = ref(0)
const logPageNum = ref(1)
const logActionFilter = ref('')
const logDateRange = ref(null)

const fetchLogs = async () => {
  logLoading.value = true
  try {
    const res = await request.get('/operation-log/page', {
      params: {
        pageNum: logPageNum.value,
        pageSize: 20,
        action: logActionFilter.value || undefined,
        startDate: logDateRange.value?.[0] || undefined,
        endDate: logDateRange.value?.[1] || undefined
      }
    })
    if (res.data.code === 200) {
      logList.value = res.data.data.records || []
      logTotal.value = res.data.data.total || 0
    }
  } catch (err) {
    console.error('查询操作日志失败:', err)
    // 🌟 如果后端接口还没建好，使用模拟数据兜底
    const mockLogs = [
      { id: 1, operatorName: 'admin', action: 'LOGIN', description: '管理员登录系统', ipAddress: '127.0.0.1', createTime: new Date().toLocaleString() },
      { id: 2, operatorName: 'admin', action: 'USER_MGMT', description: '查看用户列表', ipAddress: '127.0.0.1', createTime: new Date().toLocaleString() },
      { id: 3, operatorName: 'test', action: 'SUMMARIZE', description: '生成了一篇新闻摘要', ipAddress: '127.0.0.1', createTime: new Date().toLocaleString() },
      { id: 4, operatorName: 'admin', action: 'CONTENT_MGMT', description: '发布了一条新公告', ipAddress: '127.0.0.1', createTime: new Date().toLocaleString() },
      { id: 5, operatorName: 'admin', action: 'SYSTEM', description: '修改了系统参数配置', ipAddress: '127.0.0.1', createTime: new Date().toLocaleString() },
    ]
    logList.value = mockLogs
    logTotal.value = mockLogs.length
  } finally {
    logLoading.value = false
  }
}

const getLogActionText = (action) => {
  const map = { LOGIN: '登录', LOGOUT: '退出', SUMMARIZE: '生成摘要', USER_MGMT: '用户管理', CONTENT_MGMT: '内容管理', SYSTEM: '系统设置' }
  return map[action] || action
}
const getLogActionTag = (action) => {
  const map = { LOGIN: '', LOGOUT: 'info', SUMMARIZE: 'success', USER_MGMT: 'warning', CONTENT_MGMT: 'danger', SYSTEM: '' }
  return map[action] || 'info'
}

// ==================== 初始化 ====================
onMounted(() => {
  fetchUsers()
  fetchRecords()
  fetchStats()
  fetchAnnouncements()
  fetchStopwords()
  fetchBannedWords() // 🌟 加载违禁词列表
  fetchApplies() // 加载管理员申请列表
  fetchLogs() // 🌟 加载操作日志
})

// 退出：清掉本地登录状态再回登录页
const logout = () => {
  ElMessageBox.confirm('确定退出登录吗？', '退出', { confirmButtonText: '退出', cancelButtonText: '取消', type: 'warning' })
    .then(() => { clearSession(); router.replace('/login'); ElMessage.success('已退出登录') })
    .catch(() => {})
}

// 🌟 切换 Tab 时自动加载数据
watch(activeTab, (newVal) => {
  if (newVal === 'bannedwords') fetchBannedWords()
  if (newVal === 'admin-apply') fetchApplies()
  if (newVal === 'operation-log') fetchLogs()
})
</script>

<style scoped>
/* 管理后台：与用户端同一套 和纸与墨 token */
.admin-container { min-height: 100vh; display: flex; flex-direction: column; gap: var(--space-5);
                   padding: var(--space-5) var(--gutter) var(--space-8); max-width: 1280px; margin: 0 auto; }

/* 顶部导航 */
.header-card { position: sticky; top: var(--space-3); z-index: 5; display: flex; justify-content: space-between; align-items: center;
               padding: var(--space-3) var(--space-5); background: color-mix(in srgb, var(--bg) 86%, transparent);
               backdrop-filter: saturate(1.4) blur(12px); border: 1px solid var(--border); border-radius: var(--radius-lg);
               box-shadow: var(--shadow-1); }
.header-left { display: flex; align-items: baseline; gap: var(--space-3); }
.header-right { display: flex; gap: var(--space-2); }
.title-icon { font-size: 20px; color: var(--accent); align-self: center; }
.title-text { font: var(--weight-semibold) var(--text-xl)/1.2 var(--font-heading); color: var(--text); }
.subtitle-text { font: var(--text-xs)/1 var(--font-mono); letter-spacing: var(--tracking-label); text-transform: uppercase; color: var(--text-muted); }
.nav-btn { display: flex; align-items: center; gap: 5px; }

/* 主内容卡片 */
.main-content-card { flex: 1; background: var(--bg-subtle); border: 1px solid var(--border); border-radius: var(--radius-lg);
                     padding: var(--space-5) var(--space-6); box-shadow: var(--shadow-1); }

/* Tabs */
.admin-tabs :deep(.el-tabs__item) { font-size: var(--text-sm); height: 44px; line-height: 44px; }
.tab-label { display: flex; align-items: center; gap: 6px; }

/* 工具栏 */
.section-toolbar { display: flex; gap: var(--space-2); margin-bottom: var(--space-4); align-items: center; flex-wrap: wrap; }

/* 统计卡片 */
.stats-row { display: flex; gap: var(--space-4); margin-bottom: var(--space-5); flex-wrap: wrap; }
.stat-card { background: var(--bg); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: var(--space-4) var(--space-5);
             min-width: 10rem; box-shadow: var(--shadow-1); }
.stat-num { font: var(--weight-semibold) var(--text-3xl)/1.1 var(--font-mono); color: var(--text); }
.stat-label { font: var(--text-xs)/1.6 var(--font-mono); letter-spacing: var(--tracking-label); text-transform: uppercase; color: var(--text-muted); margin-top: var(--space-1); }

/* 分页 */
.pagination-wrap { display: flex; justify-content: flex-end; margin-top: var(--space-4); }
</style>
