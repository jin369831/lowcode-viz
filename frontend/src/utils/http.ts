/**
 * HTTP 错误归一化（纯函数，便于单元测试）
 * 契约：失败时 code 为业务码且 HTTP 状态同步（401 未认证、403 无权限、400 参数/业务错误、500 服务端异常）
 */

export interface HttpErrorInput {
  /** HTTP 状态码；网络异常时为 undefined */
  status?: number
  /** 后端 Result.message */
  message?: string
}

export interface ResolvedHttpError {
  /** 展示给用户的提示文案 */
  message: string
  /** 是否属于登录态失效，需要清除 token 并跳转登录页 */
  unauthorized: boolean
  /** 是否为并发冲突：调用方通常自行弹确认框，拦截器不再重复 toast */
  conflict?: boolean
}

/** 统一兜底文案 */
export const FALLBACK_MESSAGE = '网络异常，请稍后重试'

/** 根据 HTTP 状态与后端 message 计算提示文案 */
export function resolveHttpError(
  input?: HttpErrorInput | null,
): ResolvedHttpError {
  const status = input?.status
  const serverMessage = input?.message?.trim()

  if (status === 401) {
    return { message: serverMessage || '登录已过期，请重新登录', unauthorized: true }
  }
  if (status === 403) {
    return { message: serverMessage || '无权限访问该资源', unauthorized: false }
  }
  if (status === 400) {
    return { message: serverMessage || '请求参数有误', unauthorized: false }
  }
  if (status === 500) {
    return { message: serverMessage || '服务端异常，请稍后重试', unauthorized: false }
  }
  if (status === 409) {
    return {
      message: serverMessage || '数据已被其他人修改，请刷新后重试',
      unauthorized: false,
      conflict: true,
    }
  }
  return { message: serverMessage || FALLBACK_MESSAGE, unauthorized: false }
}
