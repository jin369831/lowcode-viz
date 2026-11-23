import { request } from '@/utils/request'
import type {
  ShareCreatePayload,
  ShareUpdatePayload,
  ShareVO,
} from '@/types/api'

/**
 * 分享链接接口层，对齐 docs/接口约定-P0四期.md §3。
 * 全部需要登录态（page:edit）；公开查看端的接口见 api/view.ts。
 */

/** 某页面的分享列表（GET /api/shares?pageId=） */
export function listShares(pageId: number): Promise<ShareVO[]> {
  return request<ShareVO[]>({
    url: '/shares',
    method: 'get',
    params: { pageId },
  })
}

/** 创建分享（POST /api/shares）；versionId 为空表示使用最新发布版本 */
export function createShare(payload: ShareCreatePayload): Promise<ShareVO> {
  return request<ShareVO>({
    url: '/shares',
    method: 'post',
    data: payload,
  })
}

/** 修改分享（PUT /api/shares/{id}）：访问模式 / 密码 / 有效期 / 启停 */
export function updateShare(id: number, payload: ShareUpdatePayload): Promise<null> {
  return request<null>({
    url: `/shares/${id}`,
    method: 'put',
    data: payload,
  })
}

/** 删除分享（DELETE /api/shares/{id}，逻辑删除） */
export function removeShare(id: number): Promise<null> {
  return request<null>({
    url: `/shares/${id}`,
    method: 'delete',
  })
}
