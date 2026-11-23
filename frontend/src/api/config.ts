import { request } from '@/utils/request'
import type {
  ConfigPayload,
  ConfigQuery,
  ConfigVO,
  PageResult,
} from '@/types/api'

/**
 * 参数配置接口（P0 五期）：
 * /api/system/configs 分页 + CRUD；configKey 唯一（重复后端返回 400「参数键名已存在」）。
 */

/** 参数配置分页（GET /api/system/configs，权限 system:config:list） */
export function listConfigs(params: ConfigQuery): Promise<PageResult<ConfigVO>> {
  return request<PageResult<ConfigVO>>({
    url: '/system/configs',
    method: 'get',
    params,
  })
}

/** 新建参数配置（POST /api/system/configs，权限 system:config:add） */
export function createConfig(payload: ConfigPayload): Promise<number | null> {
  return request<number | null>({
    url: '/system/configs',
    method: 'post',
    data: payload,
  })
}

/** 修改参数配置（PUT /api/system/configs/{id}，权限 system:config:edit） */
export function updateConfig(id: number, payload: ConfigPayload): Promise<null> {
  return request<null>({
    url: `/system/configs/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 删除参数配置（DELETE /api/system/configs/{id}，权限 system:config:remove） */
export function removeConfig(id: number): Promise<null> {
  return request<null>({
    url: `/system/configs/${id}`,
    method: 'delete',
  })
}
