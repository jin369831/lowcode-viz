import axios, {
  type AxiosError,
  type AxiosResponse,
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig,
} from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, removeToken } from './auth'
import { resolveHttpError } from './http'
import type { Result } from '@/types/api'

/** axios 实例：统一 /api 前缀与超时时间 */
const service = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

/** 请求拦截：注入 Bearer token */
service.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = getToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error: unknown) => Promise.reject(error),
)

/** 响应拦截：解包 Result，成功返回 data，失败统一提示 */
service.interceptors.response.use(
  (response: AxiosResponse<Result>) => {
    const res = response.data
    if (res.code === 0) {
      // 拦截器约定返回业务数据；真实类型由下方 request<T>() 的泛型收敛
      return res.data as unknown as AxiosResponse
    }
    const message = res.message || '请求失败'
    ElMessage.error(message)
    return Promise.reject(new Error(message))
  },
  (error: AxiosError<Result>) => {
    const resolved = resolveHttpError({
      status: error.response?.status,
      message: error.response?.data?.message,
    })

    // 401：清除本地 token 并跳转登录页（用 window.location 避免与 router 循环依赖）
    if (resolved.unauthorized) {
      removeToken()
      if (window.location.pathname !== '/login') {
        const redirect = encodeURIComponent(
          `${window.location.pathname}${window.location.search}`,
        )
        window.location.href = `/login?redirect=${redirect}`
      }
    }

    // 409 并发冲突由调用方（如设计器保存）弹确认框，这里不再重复提示
    if (!resolved.conflict) {
      ElMessage.error(resolved.message)
    }
    return Promise.reject(error)
  },
)

/**
 * 统一请求方法：泛型 T 表示后端 data 字段的类型
 * @example request<UserInfo>({ url: '/auth/me', method: 'get' })
 */
export async function request<T = unknown>(
  config: AxiosRequestConfig,
): Promise<T> {
  // 响应拦截器已把 AxiosResponse 解包为后端 data 字段，这里收敛为业务类型 T
  const data: unknown = await service.request(config)
  return data as T
}

export default service
