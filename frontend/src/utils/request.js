import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router' // 确保能拿到路由用于踢回登录页

// 1. 创建 axios 实例
const request = axios.create({
  // 🌟 撤销之前的硬编码，改回 /api，让代理去接管！
  baseURL: '/api',
  timeout: 10000
})

// 🌟 2. 核心保镖：请求拦截器
request.interceptors.request.use(
  config => {
    let token = localStorage.getItem('token');

    if (token && token !== 'dummy-token' && token !== 'undefined') {
      // 💥 智能判断：如果自带了 Bearer，就不要重复加了！
      if (token.startsWith('Bearer ')) {
        config.headers['Authorization'] = token;
        config.headers['token'] = token.replace('Bearer ', '');
      } else {
        config.headers['Authorization'] = 'Bearer ' + token;
        config.headers['token'] = token;
      }
      config.headers['X-Token'] = token;
    }

    // 🌟 携带当前登录用户ID，让后端知道是谁在操作
    const userId = localStorage.getItem('userId');
    if (userId) {
      config.headers['X-User-Id'] = userId;
    }

    return config;
  },
  error => {
    return Promise.reject(error);
  }
);

// 🌟 3. 售后服务：响应拦截器（负责看后端脸色行事）
request.interceptors.response.use(
  response => {
    let res = response.data;

    // 如果后端偷偷返回 401，直接强制踢回登录页
    if (res.code === 401) {
      ElMessage.error('登录状态已过期，请重新登录！');
      localStorage.removeItem('token');
      router.push('/login');
      return Promise.reject('Unauthorized');
    }

    return response;
  },
  error => {
    return Promise.reject(error);
  }
);

export default request
