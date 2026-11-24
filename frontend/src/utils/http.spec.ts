import { describe, expect, it } from 'vitest'
import { FALLBACK_MESSAGE, resolveHttpError } from './http'

describe('resolveHttpError', () => {
  it('401 视为登录态失效，要求跳转登录页', () => {
    const result = resolveHttpError({ status: 401, message: '未认证' })
    expect(result.unauthorized).toBe(true)
    expect(result.message).toBe('未认证')
  })

  it('401 没有后端文案时使用默认提示', () => {
    const result = resolveHttpError({ status: 401 })
    expect(result.unauthorized).toBe(true)
    expect(result.message).toBe('登录已过期，请重新登录')
  })

  it('403 提示无权限且不跳转登录页', () => {
    const result = resolveHttpError({ status: 403 })
    expect(result.unauthorized).toBe(false)
    expect(result.message).toBe('无权限访问该资源')
  })

  it('403 优先展示后端返回的业务提示', () => {
    const result = resolveHttpError({ status: 403, message: '缺少 system:user:add 权限' })
    expect(result.message).toBe('缺少 system:user:add 权限')
  })

  it('400 参数/业务错误展示后端文案', () => {
    const result = resolveHttpError({ status: 400, message: '用户名已存在' })
    expect(result.unauthorized).toBe(false)
    expect(result.message).toBe('用户名已存在')
  })

  it('400 无后端文案时使用参数错误默认提示', () => {
    expect(resolveHttpError({ status: 400 }).message).toBe('请求参数有误')
  })

  it('500 使用服务端异常默认提示', () => {
    const result = resolveHttpError({ status: 500 })
    expect(result.unauthorized).toBe(false)
    expect(result.message).toBe('服务端异常，请稍后重试')
  })

  it('409 并发冲突标记 conflict 且保留后端文案', () => {
    const result = resolveHttpError({
      status: 409,
      message: '页面已被其他人修改，请刷新后重试',
    })
    expect(result.conflict).toBe(true)
    expect(result.unauthorized).toBe(false)
    expect(result.message).toBe('页面已被其他人修改，请刷新后重试')
  })

  it('409 无后端文案时使用并发冲突默认提示', () => {
    expect(resolveHttpError({ status: 409 }).message).toBe(
      '数据已被其他人修改，请刷新后重试',
    )
  })

  it('网络异常（无状态码）时使用兜底文案', () => {
    expect(resolveHttpError({}).message).toBe(FALLBACK_MESSAGE)
    expect(resolveHttpError(null).message).toBe(FALLBACK_MESSAGE)
  })

  it('blank message 回退到状态码默认文案', () => {
    expect(resolveHttpError({ status: 403, message: '   ' }).message).toBe(
      '无权限访问该资源',
    )
  })
})
