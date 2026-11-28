import { request } from '@/utils/request'
import type {
  DatasetFilterRule,
  DatasetOption,
  DatasetPayload,
  DatasetPreview,
  DatasetPreviewPayload,
  DatasetQuery,
  DatasetSavedPreviewPayload,
  DatasetVO,
  PageResult,
  ValidateFiltersResult,
} from '@/types/api'

/** 分页查询数据集（GET /api/datasets，权限 dataset:list） */
export function listDatasets(
  params: DatasetQuery,
): Promise<PageResult<DatasetVO>> {
  return request<PageResult<DatasetVO>>({
    url: '/datasets',
    method: 'get',
    params,
  })
}

/** 数据集详情，含 fields / params（GET /api/datasets/{id}，权限 dataset:list） */
export function getDataset(id: number): Promise<DatasetVO> {
  return request<DatasetVO>({
    url: `/datasets/${id}`,
    method: 'get',
  })
}

/** 新建数据集（POST /api/datasets，权限 dataset:add），返回新建后的数据集 */
export function createDataset(payload: DatasetPayload): Promise<DatasetVO> {
  return request<DatasetVO>({
    url: '/datasets',
    method: 'post',
    data: payload,
  })
}

/** 修改数据集（PUT /api/datasets/{id}，fields/params 整体覆盖） */
export function updateDataset(
  id: number,
  payload: DatasetPayload,
): Promise<null> {
  return request<null>({
    url: `/datasets/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 逻辑删除数据集（DELETE /api/datasets/{id}，权限 dataset:remove） */
export function removeDataset(id: number): Promise<null> {
  return request<null>({
    url: `/datasets/${id}`,
    method: 'delete',
  })
}

/** 启用 / 停用数据集（PUT /api/datasets/{id}/status，权限 dataset:edit） */
export function updateDatasetStatus(id: number, status: number): Promise<null> {
  return request<null>({
    url: `/datasets/${id}/status`,
    method: 'put',
    data: { status },
  })
}

/** 未保存 SQL 的即时预览（POST /api/datasets/preview，权限 dataset:add） */
export function previewDataset(
  payload: DatasetPreviewPayload,
): Promise<DatasetPreview> {
  return request<DatasetPreview>({
    url: '/datasets/preview',
    method: 'post',
    data: payload,
  })
}

/** 已保存数据集预览（POST /api/datasets/{id}/preview，权限 dataset:list） */
export function previewSavedDataset(
  id: number,
  payload: DatasetSavedPreviewPayload,
): Promise<DatasetPreview> {
  return request<DatasetPreview>({
    url: `/datasets/${id}/preview`,
    method: 'post',
    data: payload,
  })
}

/** 数据集下拉选项（GET /api/datasets/options，登录即可） */
export function datasetOptions(): Promise<DatasetOption[]> {
  return request<DatasetOption[]>({
    url: '/datasets/options',
    method: 'get',
  })
}

/** 校验数据过滤规则（POST /api/datasets/validate-filters，权限 dataset:add） */
export function validateDatasetFilters(
  filterRules: DatasetFilterRule[],
): Promise<ValidateFiltersResult> {
  return request<ValidateFiltersResult>({
    url: '/datasets/validate-filters',
    method: 'post',
    data: { filterRules },
  })
}
