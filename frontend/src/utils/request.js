import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'
import { getToken, clearSession } from './auth'

// 统一的 axios 实例：baseURL 走 Vite 代理到后端 /api
const request = axios.create({
  baseURL: '/api',
  // 摘要算法首次加载 jieba 词典可能要十几秒
  timeout: 60000
})

// 只发送标准的 Authorization 头；身份完全由后端解析 token 决定
request.interceptors.request.use(config => {
  const token = getToken()
  if (token) config.headers['Authorization'] = token
  return config
})

let kicking = false
function toLogin(message) {
  clearSession()
  if (!kicking) {
    kicking = true
    ElMessage.error(message || '登录状态已失效，请重新登录')
    const back = router.currentRoute.value.fullPath
    router.push({ path: '/login', query: back && back !== '/login' ? { redirect: back } : {} })
      .finally(() => { setTimeout(() => { kicking = false }, 500) })
  }
}

request.interceptors.response.use(
  response => {
    const res = response.data
    if (res && res.code === 401) {
      toLogin(res.message)
      return Promise.reject(new Error('Unauthorized'))
    }
    return response
  },
  error => {
    const status = error.response && error.response.status
    const msg = error.response && error.response.data && error.response.data.message
    if (status === 401) {
      toLogin(msg)
    } else if (status === 403) {
      ElMessage.error(msg || '没有权限执行该操作')
    } else if (error.code === 'ECONNABORTED') {
      ElMessage.error('请求超时，请稍后重试')
    }
    return Promise.reject(error)
  }
)

export default request
