import { request } from '@/utils/request'
import type {
  RoleBrief,
  RoleCreatePayload,
  RoleUpdatePayload,
  RoleVO,
} from '@/types/api'

/** 角色全量列表（GET /api/system/roles，不分页） */
export function listRoles(): Promise<RoleVO[]> {
  return request<RoleVO[]>({
    url: '/system/roles',
    method: 'get',
  })
}

/** 角色下拉选项（GET /api/system/roles/options，登录即可访问） */
export function roleOptions(): Promise<RoleBrief[]> {
  return request<RoleBrief[]>({
    url: '/system/roles/options',
    method: 'get',
  })
}

/** 新建角色（POST /api/system/roles） */
export function createRole(payload: RoleCreatePayload): Promise<number | null> {
  return request<number | null>({
    url: '/system/roles',
    method: 'post',
    data: payload,
  })
}

/** 修改角色（PUT /api/system/roles/{id}，code 不可改） */
export function updateRole(
  id: number,
  payload: RoleUpdatePayload,
): Promise<null> {
  return request<null>({
    url: `/system/roles/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 删除角色（DELETE /api/system/roles/{id}，内置角色或仍被引用时后端返回 400） */
export function removeRole(id: number): Promise<null> {
  return request<null>({
    url: `/system/roles/${id}`,
    method: 'delete',
  })
}
