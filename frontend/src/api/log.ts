import { request } from '@/utils/request'
import type {
  LoginLogQuery,
  LoginLogVO,
  OperLogQuery,
  OperLogVO,
  PageResult,
} from '@/types/api'

/**
 * 日志接口（P0 五期）：
 * - 登录日志：GET /api/system/logs/login、DELETE /api/system/logs/login（清空）
 * - 操作日志：GET /api/system/logs/oper、DELETE /api/system/logs/oper（清空）
 */

/** 登录日志分页（GET /api/system/logs/login，权限 system:log:list） */
export function listLoginLogs(params: LoginLogQuery): Promise<PageResult<LoginLogVO>> {
  return request<PageResult<LoginLogVO>>({
    url: '/system/logs/login',
    method: 'get',
    params,
  })
}

/** 清空登录日志（DELETE /api/system/logs/login，权限 system:log:remove） */
export function clearLoginLogs(): Promise<null> {
  return request<null>({
    url: '/system/logs/login',
    method: 'delete',
  })
}

/** 操作日志分页（GET /api/system/logs/oper，权限 system:log:list） */
export function listOperLogs(params: OperLogQuery): Promise<PageResult<OperLogVO>> {
  return request<PageResult<OperLogVO>>({
    url: '/system/logs/oper',
    method: 'get',
    params,
  })
}

/** 清空操作日志（DELETE /api/system/logs/oper，权限 system:log:remove） */
export function clearOperLogs(): Promise<null> {
  return request<null>({
    url: '/system/logs/oper',
    method: 'delete',
  })
}
