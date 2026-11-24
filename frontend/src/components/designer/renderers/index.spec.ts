import { describe, expect, it } from 'vitest'
import { COMPONENT_RENDERERS, RENDERER_TYPES, getRenderer } from './index'

/** 契约中约定的七种组件类型 */
const EXPECTED_TYPES = ['BAR', 'LINE', 'PIE', 'TABLE', 'TEXT', 'IMAGE', 'STAT'] as const

describe('渲染器注册表', () => {
  it('登记了全部七种组件类型', () => {
    expect(RENDERER_TYPES).toEqual([...EXPECTED_TYPES])
    expect(Object.keys(COMPONENT_RENDERERS).sort()).toEqual([...EXPECTED_TYPES].sort())
  })

  it('每种类型都有对应的渲染器组件', () => {
    for (const type of EXPECTED_TYPES) {
      const renderer = getRenderer(type)
      expect(renderer, `缺少 ${type} 的渲染器`).toBeTruthy()
    }
  })

  it('不同组件类型映射到不同的渲染器', () => {
    const renderers = new Set(EXPECTED_TYPES.map((type) => getRenderer(type)))
    expect(renderers.size).toBe(EXPECTED_TYPES.length)
  })

  it('未知类型返回 null，由调用方显示占位', () => {
    expect(getRenderer('UNKNOWN')).toBeNull()
    expect(getRenderer('')).toBeNull()
  })
})
