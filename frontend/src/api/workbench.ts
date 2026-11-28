import { request } from '@/utils/request'
import type { WorkbenchSummary } from '@/types/api'

/**
 * 工作台概览：统计数量、近 7 天新建趋势、最近编辑的页面与数据集。
 * 登录即可调用，无额外权限码。
 */
export function getWorkbenchSummary(): Promise<WorkbenchSummary> {
  return request<WorkbenchSummary>({
    url: '/workbench/summary',
    method: 'get',
  })
}
