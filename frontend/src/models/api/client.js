import axios from 'axios'
import { clearSession, loadToken } from '@/models/session'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '',
})

function isPublicAuthRequest(config) {
  const url = String(config?.url ?? '')
  const method = String(config?.method ?? 'get').toLowerCase()
  if (method !== 'post') return false
  return url.includes('/usuarios/login') || url.includes('/usuarios/recuperar-senha')
}

api.interceptors.request.use((config) => {
  if (isPublicAuthRequest(config)) {
    return config
  }
  const token = loadToken()
  if (token) {
    config.headers = config.headers ?? {}
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status
    if (status === 401 && !isPublicAuthRequest(error.config)) {
      clearSession()
      if (typeof window !== 'undefined') {
        const path = window.location.pathname
        const paginaPublica =
          path === '/login' ||
          path === '/recuperar-senha' ||
          path === '/sso' ||
          path === '/verificacao' ||
          path === '/authenticator' ||
          path === '/senha-alterada' ||
          path === '/sessao-expirada' ||
          path === '/'
        if (!paginaPublica) {
          window.location.assign('/login?motivo=expirada')
        }
      }
    }
    return Promise.reject(error)
  },
)

export default api
