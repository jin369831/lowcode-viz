import { request } from '@/utils/request'
import type {
  PageResult,
  TemplateCategoryPayload,
  TemplateCategoryVO,
  TemplateCreatePayload,
  TemplateFavoriteResult,
  TemplateFromPagePayload,
  TemplateInstantiatePayload,
  TemplateInstantiateResult,
  TemplateMetaPayload,
  TemplateQuery,
  TemplateVO,
} from '@/types/api'

/**
 * 模板市场接口（P1 模板市场：docs/接口约定-P1模板市场.md §3）。
 * 所有路径都以 /api 为前缀（request 实例已配置 baseURL）。
 */

/* ------------------------------ 分类 ------------------------------ */

/** 分类列表；onlyEnabled 为 true 时只返回启用的分类（新建 / 编辑模板弹窗用） */
export function listTemplateCategories(onlyEnabled = false): Promise<TemplateCategoryVO[]> {
  return request<TemplateCategoryVO[]>({
    url: '/templates/categories',
    method: 'get',
    params: onlyEnabled ? { onlyEnabled: true } : undefined,
  })
}

/** 新建分类（template:add） */
export function createTemplateCategory(payload: TemplateCategoryPayload): Promise<number> {
  return request<number>({ url: '/templates/categories', method: 'post', data: payload })
}

/** 修改分类（template:edit） */
export function updateTemplateCategory(
  id: number,
  payload: TemplateCategoryPayload,
): Promise<void> {
  return request<void>({ url: `/templates/categories/${id}`, method: 'put', data: payload })
}

/** 删除分类（template:remove） */
export function removeTemplateCategory(id: number): Promise<void> {
  return request<void>({ url: `/templates/categories/${id}`, method: 'delete' })
}

/* ------------------------------ 模板 ------------------------------ */

/** 模板分页列表（template:list） */
export function listTemplates(params: TemplateQuery): Promise<PageResult<TemplateVO>> {
  return request<PageResult<TemplateVO>>({ url: '/templates', method: 'get', params })
}

/** 模板详情（template:list） */
export function getTemplate(id: number): Promise<TemplateVO> {
  return request<TemplateVO>({ url: `/templates/${id}`, method: 'get' })
}

/** 直接创建模板（template:add） */
export function createTemplate(payload: TemplateCreatePayload): Promise<number> {
  return request<number>({ url: '/templates', method: 'post', data: payload })
}

/** 从页面（或页面中的组件）创建模板（template:add） */
export function createTemplateFromPage(
  pageId: number,
  payload: TemplateFromPagePayload,
): Promise<number> {
  return request<number>({
    url: `/templates/from-page/${pageId}`,
    method: 'post',
    data: payload,
  })
}

/** 修改模板元信息（template:edit，内置模板不可改） */
export function updateTemplate(id: number, payload: TemplateMetaPayload): Promise<void> {
  return request<void>({ url: `/templates/${id}`, method: 'put', data: payload })
}

/** 删除模板（template:remove，内置模板不可删） */
export function removeTemplate(id: number): Promise<void> {
  return request<void>({ url: `/templates/${id}`, method: 'delete' })
}

/** 收藏模板（登录即可） */
export function favoriteTemplate(id: number): Promise<TemplateFavoriteResult> {
  return request<TemplateFavoriteResult>({ url: `/templates/${id}/favorite`, method: 'post' })
}

/** 取消收藏（登录即可） */
export function unfavoriteTemplate(id: number): Promise<TemplateFavoriteResult> {
  return request<TemplateFavoriteResult>({ url: `/templates/${id}/favorite`, method: 'delete' })
}

/** 使用模板创建页面（template:add） */
export function instantiateTemplate(
  id: number,
  payload: TemplateInstantiatePayload = {},
): Promise<TemplateInstantiateResult> {
  return request<TemplateInstantiateResult>({
    url: `/templates/${id}/instantiate`,
    method: 'post',
    data: payload,
  })
}
