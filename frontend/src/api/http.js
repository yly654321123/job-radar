import axios from 'axios'
import { ElMessage } from 'element-plus'

const http = axios.create({
  baseURL: '/api',
  timeout: 90000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('jr_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 0) return body.data
      if (body.code === 401) {
        localStorage.removeItem('jr_token')
        localStorage.removeItem('jr_user')
        if (!location.pathname.startsWith('/login')) location.href = '/login'
        return Promise.reject(new Error(body.message || '登录已过期'))
      }
      const err = new Error(body.message || '操作失败')
      err.code = body.code
      return Promise.reject(err)
    }
    return body
  },
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('jr_token')
      localStorage.removeItem('jr_user')
      if (!location.pathname.startsWith('/login')) location.href = '/login'
      return Promise.reject(new Error('登录已过期，请重新登录'))
    }
    const msg = error.response?.data?.message || error.message || '网络异常，请稍后再试'
    return Promise.reject(new Error(msg))
  }
)

export function showError(e) {
  ElMessage.error(e?.message || '操作失败，请稍后再试')
}

export default http
