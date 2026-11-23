import { request } from '@/utils/request'
import type {
  DictDataPayload,
  DictDataVO,
  DictOption,
  DictTypePayload,
  DictTypeQuery,
  DictTypeVO,
  PageResult,
} from '@/types/api'

/**
 * 字典接口（P0 五期）：
 * - 字典类型：/api/system/dicts（分页 + CRUD）
 * - 字典数据：/api/system/dicts/{dictType}/data、/api/system/dicts/data（CRUD）
 * - 下拉选项：/api/system/dicts/options/{dictType}（登录即可，仅启用数据）
 */

/** 字典类型分页（GET /api/system/dicts，权限 system:dict:list） */
export function listDictTypes(params: DictTypeQuery): Promise<PageResult<DictTypeVO>> {
  return request<PageResult<DictTypeVO>>({
    url: '/system/dicts',
    method: 'get',
    params,
  })
}

/** 新建字典类型（POST /api/system/dicts，权限 system:dict:add） */
export function createDictType(payload: DictTypePayload): Promise<number | null> {
  return request<number | null>({
    url: '/system/dicts',
    method: 'post',
    data: payload,
  })
}

/** 修改字典类型（PUT /api/system/dicts/{id}，权限 system:dict:edit） */
export function updateDictType(id: number, payload: DictTypePayload): Promise<null> {
  return request<null>({
    url: `/system/dicts/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 删除字典类型（DELETE /api/system/dicts/{id}，后端级联删除其字典数据） */
export function removeDictType(id: number): Promise<null> {
  return request<null>({
    url: `/system/dicts/${id}`,
    method: 'delete',
  })
}

/** 指定类型的字典数据（GET /api/system/dicts/{dictType}/data，不分页） */
export function listDictData(dictType: string): Promise<DictDataVO[]> {
  return request<DictDataVO[]>({
    url: `/system/dicts/${encodeURIComponent(dictType)}/data`,
    method: 'get',
  })
}

/** 新建字典数据（POST /api/system/dicts/data） */
export function createDictData(payload: DictDataPayload): Promise<number | null> {
  return request<number | null>({
    url: '/system/dicts/data',
    method: 'post',
    data: payload,
  })
}

/** 修改字典数据（PUT /api/system/dicts/data/{id}） */
export function updateDictData(id: number, payload: DictDataPayload): Promise<null> {
  return request<null>({
    url: `/system/dicts/data/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 删除字典数据（DELETE /api/system/dicts/data/{id}） */
export function removeDictData(id: number): Promise<null> {
  return request<null>({
    url: `/system/dicts/data/${id}`,
    method: 'delete',
  })
}

/** 字典下拉选项（GET /api/system/dicts/options/{dictType}，仅启用数据） */
export function dictOptions(dictType: string): Promise<DictOption[]> {
  return request<DictOption[]>({
    url: `/system/dicts/options/${encodeURIComponent(dictType)}`,
    method: 'get',
  })
}
