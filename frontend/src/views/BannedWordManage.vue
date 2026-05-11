<template>
  <div class="banned-word-container">
    <el-card shadow="never">
      <!-- 工具栏：搜索 + 新增 -->
      <div class="toolbar">
        <div class="search-area">
          <el-input v-model="queryParams.keyword" placeholder="请输入违禁词" clearable style="width: 200px"
            @keyup.enter="handleSearch" @clear="() => { queryParams.keyword = ''; queryParams.pageNum = 1; fetchData() }" />
          <el-button type="primary" @click="handleSearch" style="margin-left: 10px;">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </div>
        <el-button type="success" @click="handleAdd">+ 新增违禁词</el-button>
      </div>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" border style="margin-top: 20px;">
        <el-table-column type="index" label="序号" width="80" align="center" />
        <el-table-column prop="word" label="违禁词内容" />
        <el-table-column prop="createTime" label="创建时间" width="180" align="center" />
        <el-table-column label="操作" width="150" align="center">
          <template #default="scope">
            <el-button type="primary" link @click="handleEdit(scope.row)">编辑</el-button>
            <el-button type="danger" link @click="handleDelete(scope.row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <el-pagination v-model:current-page="queryParams.pageNum" v-model:page-size="queryParams.pageSize"
        :total="total" layout="total, sizes, prev, pager, next, jumper"
        style="margin-top: 20px; justify-content: flex-end;"
        @size-change="fetchData" @current-change="fetchData" />
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog :title="dialogTitle" v-model="dialogVisible" width="400px" destroy-on-close>
      <el-form :model="formData" :rules="rules" ref="formRef" label-width="80px">
        <el-form-item label="违禁词" prop="word">
          <el-input v-model="formData.word" placeholder="请输入违禁词内容" autocomplete="off" />
        </el-form-item>
      </el-form>
      <template #footer>
        <span class="dialog-footer">
          <el-button @click="dialogVisible = false">取消</el-button>
          <el-button type="primary" @click="submitForm">确定</el-button>
        </span>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

// 数据状态
const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const queryParams = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: ''
})

// 弹窗状态
const dialogVisible = ref(false)
const dialogTitle = ref('')
const formRef = ref(null)
const formData = reactive({
  id: null,
  word: ''
})

// 表单校验
const rules = {
  word: [{ required: true, message: '违禁词不能为空', trigger: 'blur' }]
}

// 获取数据列表
const fetchData = async () => {
  loading.value = true
  try {
    const res = await request.get('/admin/banned-word/page', { params: queryParams })
    if (res.code === 200) {
      // 兼容两种分页格式
      const data = res.data
      tableData.value = data.records || data.list || []
      total.value = data.total || 0
    }
  } catch (error) {
    ElMessage.error('获取列表失败')
  } finally {
    loading.value = false
  }
}

// 搜索
const handleSearch = () => {
  queryParams.pageNum = 1
  fetchData()
}

// 重置
const resetQuery = () => {
  queryParams.keyword = ''
  handleSearch()
}

// 新增操作
const handleAdd = () => {
  dialogTitle.value = '新增违禁词'
  formData.id = null
  formData.word = ''
  dialogVisible.value = true
}

// 编辑操作
const handleEdit = (row) => {
  dialogTitle.value = '编辑违禁词'
  formData.id = row.id
  formData.word = row.word
  dialogVisible.value = true
}

// 提交表单
const submitForm = () => {
  formRef.value.validate(async (valid) => {
    if (!valid) return
    try {
      const url = formData.id ? '/admin/banned-word/update' : '/admin/banned-word/add'
      const method = formData.id ? 'put' : 'post'
      const res = await request[method](url, formData)
      if (res.code === 200) {
        ElMessage.success(formData.id ? '修改成功' : '新增成功')
        dialogVisible.value = false
        fetchData()
      } else {
        ElMessage.error(res.message || '操作失败')
      }
    } catch (error) {
      console.error(error)
    }
  })
}

// 删除操作
const handleDelete = (row) => {
  ElMessageBox.confirm(`确定要删除违禁词 "${row.word}" 吗？`, '警告', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(async () => {
    const res = await request.delete(`/admin/banned-word/delete/${row.id}`)
    if (res.code === 200) {
      ElMessage.success('删除成功')
      fetchData()
    }
  }).catch(() => { })
}

// 页面加载
onMounted(() => {
  fetchData()
})
</script>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.search-area {
  display: flex;
  align-items: center;
}
</style>
