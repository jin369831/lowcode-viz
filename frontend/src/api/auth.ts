import { request } from '@/utils/request'
import type {
  ChangePasswordPayload,
  LoginPayload,
  LoginResult,
  UserInfo,
} from '@/types/api'

/** 登录（POST /api/auth/login） */
export function login(payload: LoginPayload): Promise<LoginResult> {
  return request<LoginResult>({
    url: '/auth/login',
    method: 'post',
    data: payload,
  })
}

/** 获取当前登录用户信息（GET /api/auth/me） */
export function me(): Promise<UserInfo> {
  return request<UserInfo>({
    url: '/auth/me',
    method: 'get',
  })
}

/** 修改当前用户密码（PUT /api/auth/password） */
export function changePassword(payload: ChangePasswordPayload): Promise<null> {
  return request<null>({
    url: '/auth/password',
    method: 'put',
    data: payload,
  })
}

/** 兼容旧命名：等价于 me() */
export const getMe = me

export type {
  ChangePasswordPayload,
  LoginPayload,
  LoginResult,
  UserInfo,
}
