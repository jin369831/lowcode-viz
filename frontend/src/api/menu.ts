import { request } from '@/utils/request'
import type { MenuNodeVO, RoleMenusPayload } from '@/types/api'

/**
 * 菜单与角色授权接口（P0 五期）：
 * - GET /api/system/menus：全量菜单树（含按钮节点，权限 system:menu:list）
 * - GET /api/system/roles/{id}/menus：角色已授权菜单 id（权限 system:role:list）
 * - PUT /api/system/roles/{id}/menus：覆盖式授权（权限 system:role:edit）
 */

/** 全量菜单树（GET /api/system/menus） */
export function menuTree(): Promise<MenuNodeVO[]> {
  return request<MenuNodeVO[]>({
    url: '/system/menus',
    method: 'get',
  })
}

/** 角色已授权的菜单 id 列表（GET /api/system/roles/{id}/menus，含父节点） */
export function roleMenuIds(roleId: number): Promise<number[]> {
  return request<number[]>({
    url: `/system/roles/${roleId}/menus`,
    method: 'get',
  })
}

/** 覆盖式授权（PUT /api/system/roles/{id}/menus，menuIds 为空数组表示清空） */
export function updateRoleMenus(roleId: number, menuIds: number[]): Promise<null> {
  const payload: RoleMenusPayload = { menuIds }
  return request<null>({
    url: `/system/roles/${roleId}/menus`,
    method: 'put',
    data: payload,
  })
}
