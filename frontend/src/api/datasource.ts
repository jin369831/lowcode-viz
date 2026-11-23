import { request } from '@/utils/request'
import type {
  ConnectionTestResult,
  DataSourcePayload,
  DataSourceQuery,
  DataSourceTestPayload,
  DataSourceVO,
  PageResult,
} from '@/types/api'

/** 分页查询数据源（GET /api/datasources） */
export function listDataSources(
  params: DataSourceQuery,
): Promise<PageResult<DataSourceVO>> {
  return request<PageResult<DataSourceVO>>({
    url: '/datasources',
    method: 'get',
    params,
  })
}

/** 数据源详情（GET /api/datasources/{id}） */
export function getDataSource(id: number): Promise<DataSourceVO> {
  return request<DataSourceVO>({
    url: `/datasources/${id}`,
    method: 'get',
  })
}

/** 新建数据源（POST /api/datasources） */
export function createDataSource(payload: DataSourcePayload): Promise<number | null> {
  return request<number | null>({
    url: '/datasources',
    method: 'post',
    data: payload,
  })
}

/** 修改数据源（PUT /api/datasources/{id}，password 为空表示不修改） */
export function updateDataSource(
  id: number,
  payload: DataSourcePayload,
): Promise<null> {
  return request<null>({
    url: `/datasources/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 逻辑删除数据源（DELETE /api/datasources/{id}） */
export function removeDataSource(id: number): Promise<null> {
  return request<null>({
    url: `/datasources/${id}`,
    method: 'delete',
  })
}

/** 临时连接测试（POST /api/datasources/test，不落库） */
export function testDataSource(
  payload: DataSourceTestPayload,
): Promise<ConnectionTestResult> {
  return request<ConnectionTestResult>({
    url: '/datasources/test',
    method: 'post',
    data: payload,
  })
}

/** 测试已保存数据源（POST /api/datasources/{id}/test） */
export function testSavedDataSource(id: number): Promise<ConnectionTestResult> {
  return request<ConnectionTestResult>({
    url: `/datasources/${id}/test`,
    method: 'post',
  })
}

/** 启用 / 停用数据源（PUT /api/datasources/{id}/status） */
export function updateDataSourceStatus(
  id: number,
  status: number,
): Promise<null> {
  return request<null>({
    url: `/datasources/${id}/status`,
    method: 'put',
    data: { status },
  })
}
