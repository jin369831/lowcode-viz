import { request } from '@/utils/request'

/** 后端统一响应结构（与后端约定：成功 code=0） */
export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

/** 登录入参 */
export interface LoginPayload {
  username: string
  password: string
}

/** 用户信息 */
export interface UserInfo {
  id: number
  username: string
  nickname: string
  roles: string[]
}

/** 登录返回结果 */
export interface LoginResult {
  token: string
  userInfo: UserInfo
}

/** 登录 */
export function login(payload: LoginPayload): Promise<LoginResult> {
  return request<LoginResult>({
    url: '/auth/login',
    method: 'post',
    data: payload,
  })
}

/** 获取当前登录用户信息 */
export function getMe(): Promise<UserInfo> {
  return request<UserInfo>({
    url: '/auth/me',
    method: 'get',
  })
}
