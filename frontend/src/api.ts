import axios from 'axios'

export const api = axios.create({ baseURL: import.meta.env.VITE_API_BASE_URL || '/api', timeout: 15000 })
api.interceptors.request.use(config => {
  const token = sessionStorage.getItem('autoops_token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  config.headers['X-Request-Id'] = crypto.randomUUID()
  return config
})
api.interceptors.response.use(response => response, error => {
  if (error.response?.status === 401) {
    sessionStorage.removeItem('autoops_token'); sessionStorage.removeItem('autoops_user')
    if (location.pathname !== '/login') location.assign('/login')
  }
  return Promise.reject(error)
})

export function errorMessage(error: any) { return error.response?.data?.message || error.message || '请求失败' }
