import { isAxiosError } from 'axios'
import { request } from '@/utils/request'
import type {
  PageDetailVO,
  PageListQuery,
  PageOption,
  PagePayload,
  PageResult,
  PageVersionDetailVO,
  PageVersionVO,
  PageVO,
} from '@/types/api'

/**
 * 页面（可视化设计器）接口层，对齐 docs/接口约定-P0三期.md §2。
 * 说明：契约中「保存」为 PUT /api/pages/{id} 整体替换（页面信息 + 全部组件），
 * 组件不需要单独接口，因此这里不实现 /components 子路径。
 */

/** 分页查询页面（GET /api/pages，权限 page:list） */
export function listPages(params: PageListQuery): Promise<PageResult<PageVO>> {
  return request<PageResult<PageVO>>({
    url: '/pages',
    method: 'get',
    params,
  })
}

/** 页面详情，含 canvas 与全部组件（GET /api/pages/{id}，权限 page:list） */
export function getPage(id: number): Promise<PageDetailVO> {
  return request<PageDetailVO>({
    url: `/pages/${id}`,
    method: 'get',
  })
}

/** 新建页面（POST /api/pages，权限 page:add），返回新建后的页面详情 */
export function createPage(payload: PagePayload): Promise<PageDetailVO> {
  return request<PageDetailVO>({
    url: '/pages',
    method: 'post',
    data: payload,
  })
}

/** 整体保存页面（PUT /api/pages/{id}，权限 page:edit）：页面信息与组件替换式覆盖
 *
 * 携带 `version` 做乐观锁校验：与库中不一致时后端返回 409，由调用方决定是否刷新。
 * 返回值可能为 null（旧后端只在 data 中返回 version 以外的内容）。
 */
export function updatePage(id: number, payload: PagePayload): Promise<PageDetailVO | null> {
  return request<PageDetailVO | null>({
    url: `/pages/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 判断是否为「页面已被其他人修改」的 409 冲突 */
export function isPageVersionConflict(error: unknown): boolean {
  return isAxiosError(error) && error.response?.status === 409
}

/** 逻辑删除页面（DELETE /api/pages/{id}，权限 page:remove），组件一并删除 */
export function removePage(id: number): Promise<null> {
  return request<null>({
    url: `/pages/${id}`,
    method: 'delete',
  })
}

/** 启用 / 停用页面（PUT /api/pages/{id}/status，权限 page:edit） */
export function updatePageStatus(id: number, status: number): Promise<null> {
  return request<null>({
    url: `/pages/${id}/status`,
    method: 'put',
    data: { status },
  })
}

/** 页面下拉选项（GET /api/pages/options，登录即可） */
export function pageOptions(): Promise<PageOption[]> {
  return request<PageOption[]>({
    url: '/pages/options',
    method: 'get',
  })
}

/* ---------------------- 发布与版本（P0 四期） ---------------------- */

/** 发布页面（POST /api/pages/{id}/publish），返回新生成的版本 */
export function publishPage(id: number, remark?: string | null): Promise<PageVersionVO> {
  return request<PageVersionVO>({
    url: `/pages/${id}/publish`,
    method: 'post',
    data: { remark: remark?.trim() ? remark.trim() : null },
  })
}

/** 版本列表（GET /api/pages/{id}/versions），按版本号倒序 */
export function listPageVersions(id: number): Promise<PageVersionVO[]> {
  return request<PageVersionVO[]>({
    url: `/pages/${id}/versions`,
    method: 'get',
  })
}

/** 版本详情，data.snapshot 为解析后的 JSON 对象（GET /api/pages/{id}/versions/{versionId}） */
export function getPageVersion(id: number, versionId: number): Promise<PageVersionDetailVO> {
  return request<PageVersionDetailVO>({
    url: `/pages/${id}/versions/${versionId}`,
    method: 'get',
  })
}

/** 还原指定版本（POST /api/pages/{id}/versions/{versionId}/restore），返回还原后的页面详情 */
export function restorePageVersion(id: number, versionId: number): Promise<PageDetailVO> {
  return request<PageDetailVO>({
    url: `/pages/${id}/versions/${versionId}/restore`,
    method: 'post',
  })
}
