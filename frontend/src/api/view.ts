import axios from 'axios'
import type { AxiosInstance } from 'axios'
import { getToken } from '@/utils/auth'
import { viewDatasetPreviewPath } from '@/utils/view'
import type {
  DatasetPreview,
  DatasetSavedPreviewPayload,
  Result,
  ViewPageVO,
  ViewVerifyResult,
} from '@/types/api'

/**
 * 公开查看端（GET /api/view/{token} 等）专用请求实例。
 *
 * 与 utils/request.ts 的单例刻意隔离：
 * - 不注入登录 Bearer，也不做 401 跳登录（查看端是匿名可访问的，跳转登录会打断用户）；
 * - 不解包 Result 后弹全局 ElMessage，错误交给页面自己展示（含 404「链接不存在或已失效」）；
 * - 仅当本地恰好有登录 token 时，才在附加请求里带上它（用于占位取数，见 loadDatasetPreviewQuietly）。
 */

/** 查看端请求错误：保留 HTTP 状态码，便于页面区分 404 / 403 等文案 */
export class ViewRequestError extends Error {
  readonly status?: number

  constructor(message: string, status?: number) {
    super(message)
    this.name = 'ViewRequestError'
    this.status = status
  }
}

/** 独立实例：不与全局拦截器共享 */
const viewClient: AxiosInstance = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

/** 判断响应体是否满足 Result<T> 结构 */
function isResult(value: unknown): value is Result<unknown> {
  return Boolean(value) && typeof value === 'object' && typeof (value as Result<unknown>).code === 'number'
}

/** 从 Axios 响应中解包 Result；业务失败抛出 ViewRequestError */
async function unwrap<T>(promise: Promise<{ data: unknown; status: number }>): Promise<T> {
  let response: { data: unknown; status: number }
  try {
    response = await promise
  } catch (error) {
    const axiosError = error as {
      response?: { status?: number; data?: unknown }
      message?: string
    }
    const status = axiosError.response?.status
    const body = axiosError.response?.data
    const message = isResult(body) ? body.message : axiosError.message || '网络异常，请稍后重试'
    throw new ViewRequestError(message, status)
  }
  const body = response.data
  if (!isResult(body)) {
    throw new ViewRequestError('响应格式异常', response.status)
  }
  if (body.code !== 0) {
    throw new ViewRequestError(body.message || '请求失败', response.status)
  }
  return body.data as T
}

/**
 * 获取公开页面内容（GET /api/view/{token}）。
 * 密码模式下后端返回 needPassword=true 且不含 components。
 */
export function getViewPage(token: string, ticket?: string | null): Promise<ViewPageVO> {
  const headers: Record<string, string> = {}
  if (ticket && ticket.trim()) {
    headers['X-View-Ticket'] = ticket.trim()
  }
  return unwrap<ViewPageVO>(viewClient.get(`/view/${encodeURIComponent(token)}`, { headers }))
}

/** 校验访问密码（POST /api/view/{token}/verify），返回 30 分钟有效的访问票据 */
export function verifyViewPassword(token: string, password: string): Promise<ViewVerifyResult> {
  return unwrap<ViewVerifyResult>(
    viewClient.post(`/view/${encodeURIComponent(token)}/verify`, { password }),
  )
}

/**
 * 匿名查看端取数：POST /api/view/{token}/datasets/{id}/preview。
 *
 * 后端按分享快照校验：只能读取该页面引用过的数据集；PASSWORD 模式需带 X-View-Ticket。
 * P1 组件过滤：传 componentUid，由服务端读取快照中该组件的 data.filters 并应用，
 * 客户端不传 componentFilters（防止匿名用户去掉过滤看全量）。
 * 失败返回 null，让组件显示「暂无数据」占位，不阻塞整页。
 */
export async function loadViewDatasetPreview(
  token: string,
  datasetId: number,
  ticket?: string | null,
  componentUid?: string,
): Promise<DatasetPreview | null> {
  if (!(datasetId > 0) || !token.trim()) {
    return null
  }
  const path = viewDatasetPreviewPath(token, datasetId)
  if (!path) {
    return null
  }
  const headers: Record<string, string> = {}
  if (ticket && ticket.trim()) {
    headers['X-View-Ticket'] = ticket.trim()
  }
  const payload: DatasetSavedPreviewPayload & { componentUid?: string } = { params: {} }
  if (componentUid && componentUid.trim()) {
    payload.componentUid = componentUid.trim()
  }
  try {
    return await unwrap<DatasetPreview>(viewClient.post(path, payload, { headers }))
  } catch {
    return null
  }
}

/**
 * 静默取数：供只读渲染（大屏预览 / 版本快照 / 公开查看端）使用。
 *
 * 契约的查看接口不返回数据集行数据，因此这里再尝试调用「已保存数据集预览」：
 * - 本地有登录 token 时带 Authorization；
 * - 有查看票据时可以尝试 X-View-Ticket（后端若支持票据取数即可生效）；
 * - 任何失败（未授权、网络异常）都返回 null，让组件显示「暂无数据」占位，不阻塞整页。
 */
export async function loadDatasetPreviewQuietly(
  datasetId: number,
  ticket?: string | null,
): Promise<DatasetPreview | null> {
  if (!(datasetId > 0)) {
    return null
  }
  const headers: Record<string, string> = {}
  const token = getToken()
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }
  if (ticket && ticket.trim()) {
    headers['X-View-Ticket'] = ticket.trim()
  }
  const payload: DatasetSavedPreviewPayload = { params: {} }
  try {
    return await unwrap<DatasetPreview>(
      viewClient.post(`/datasets/${datasetId}/preview`, payload, { headers }),
    )
  } catch {
    return null
  }
}
