import axios from 'axios'
import { ElMessage } from 'element-plus'

const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 10000,
})

client.interceptors.request.use(config => {
  const token = sessionStorage.getItem('coffee_admin_token')
  if (token && !config.skipAuth) config.headers.Authorization = `Bearer ${token}`
  return config
})

client.interceptors.response.use(
  (response) => {
    if (response.data?.code !== 0) {
      const error = new Error(response.data?.message || '服务返回异常')
      if (!response.config.silent) ElMessage.error(error.message)
      return Promise.reject(error)
    }
    return response.data
  },
  (error) => {
    if (error.response?.status === 401 && !error.config?.skipAuth) {
      sessionStorage.removeItem('coffee_admin_token')
      window.dispatchEvent(new Event('coffee:unauthorized'))
    }
    const message = error.response?.data?.message ||
      (error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '暂时无法连接服务')
    if (!error.config?.silent) ElMessage.error(message)
    const result = new Error(message)
    result.status = error.response?.status
    return Promise.reject(result)
  },
)

export const getHealth = () => client.get('/health', { silent: true })
export const getReadiness = () => client.get('/health/ready', { silent: true })
export default client
