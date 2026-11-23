import { request } from '@/utils/request'
import type {
  PageResult,
  UserCreatePayload,
  UserQuery,
  UserUpdatePayload,
  UserVO,
} from '@/types/api'

/** 分页查询用户（GET /api/system/users） */
export function listUsers(params: UserQuery): Promise<PageResult<UserVO>> {
  return request<PageResult<UserVO>>({
    url: '/system/users',
    method: 'get',
    params,
  })
}

/** 新建用户（POST /api/system/users） */
export function createUser(payload: UserCreatePayload): Promise<number | null> {
  return request<number | null>({
    url: '/system/users',
    method: 'post',
    data: payload,
  })
}

/** 修改用户资料与角色（PUT /api/system/users/{id}） */
export function updateUser(
  id: number,
  payload: UserUpdatePayload,
): Promise<null> {
  return request<null>({
    url: `/system/users/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 逻辑删除用户（DELETE /api/system/users/{id}） */
export function removeUser(id: number): Promise<null> {
  return request<null>({
    url: `/system/users/${id}`,
    method: 'delete',
  })
}

/** 重置用户密码（PUT /api/system/users/{id}/password） */
export function resetUserPassword(id: number, password: string): Promise<null> {
  return request<null>({
    url: `/system/users/${id}/password`,
    method: 'put',
    data: { password },
  })
}

/** 启用 / 停用用户（PUT /api/system/users/{id}/status） */
export function updateUserStatus(id: number, status: number): Promise<null> {
  return request<null>({
    url: `/system/users/${id}/status`,
    method: 'put',
    data: { status },
  })
}
