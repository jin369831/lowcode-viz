import { describe, expect, it, vi } from 'vitest'
import { useCanvasPointer } from './useCanvasPointer'
import { DEFAULT_CANVAS, moveRect, resizeRect, snapValue } from '@/utils/designer'
import type { CanvasSize, Rect } from '@/utils/designer'
import type { PageComponent } from '@/types/api'

/** 构造一个最小可用组件 */
function makeComponent(patch: Partial<PageComponent> = {}): PageComponent {
  return {
    uid: 'c-aaaaaa',
    compType: 'BAR',
    name: '柱状图',
    x: 10,
    y: 20,
    w: 100,
    h: 50,
    zIndex: 3,
    props: {},
    data: null,
    ...patch,
  }
}

function createPointer(canvas: CanvasSize = { ...DEFAULT_CANVAS }) {
  const commit = vi.fn()
  const components: PageComponent[] = []
  const controller = useCanvasPointer({
    canvasSize: () => canvas,
    canvasBackground: () => '#0b1a33',
    commit,
    findComponent: (uid) => components.find((item) => item.uid === uid),
    onSelect: () => {},
  })
  return { controller, commit, components }
}

describe('useCanvasPointer', () => {
  it('未测量容器宽度时使用最小宽度估算缩放比例', () => {
    const { controller } = createPointer({ width: 1920, height: 1080 })
    // 320 / 1920 ≈ 0.1667，且被限制在 0.1 之上
    expect(controller.scale.value).toBeCloseTo(320 / 1920, 5)
  })

  it('缩放比例不超过 1（画布小于容器时不放大）', () => {
    const { controller } = createPointer({ width: 200, height: 100 })
    expect(controller.scale.value).toBe(1)
  })

  it('stageStyle / canvasStyle 按缩放比例与画布尺寸生成', () => {
    const { controller } = createPointer({ width: 1920, height: 1080 })
    const scale = controller.scale.value
    expect(controller.stageStyle.value.width).toBe(`${1920 * scale}px`)
    expect(controller.stageStyle.value.height).toBe(`${1080 * scale}px`)
    expect(controller.canvasStyle.value.width).toBe('1920px')
    expect(controller.canvasStyle.value.height).toBe('1080px')
    expect(controller.canvasStyle.value.background).toBe('#0b1a33')
    expect(controller.canvasStyle.value.transform).toBe(`scale(${scale})`)
  })

  it('itemStyle 输出绝对定位样式', () => {
    const { controller } = createPointer()
    const style = controller.itemStyle(makeComponent())
    expect(style).toEqual({
      left: '10px',
      top: '20px',
      width: '100px',
      height: '50px',
      zIndex: '3',
    })
  })

  it('nudge 按设计稿像素移动并吸附到网格、记录一次历史', () => {
    const { controller, commit } = createPointer()
    const item = makeComponent({ x: 10, y: 20 })
    controller.nudge(item, 13, 17)
    // grid=1：直接按 1px 精度移动
    expect(item.x).toBe(23)
    expect(item.y).toBe(37)
    expect(commit).toHaveBeenCalledTimes(1)
  })

  it('nudge 不会把组件移出画布', () => {
    const { controller } = createPointer({ width: 400, height: 300 })
    const item = makeComponent({ x: 300, y: 250, w: 100, h: 50 })
    controller.nudge(item, 500, 500)
    expect(item.x).toBe(300)
    expect(item.y).toBe(250)
  })

  it('提供八个缩放手柄', () => {
    const { controller } = createPointer()
    expect([...controller.resizeHandles]).toEqual(['nw', 'n', 'ne', 'e', 'se', 's', 'sw', 'w'])
  })
})

describe('画布几何纯函数（与 useCanvasPointer 配合）', () => {
  const canvas: CanvasSize = { width: 1000, height: 800 }

  it('snapValue 取整到 10px 网格', () => {
    expect(snapValue(14)).toBe(10)
    expect(snapValue(16)).toBe(20)
    expect(snapValue(14, 5)).toBe(15)
  })

  it('moveRect 吸附并保持在画布内', () => {
    const rect: Rect = { x: 100, y: 100, w: 200, h: 100 }
    const moved = moveRect(rect, 24, 6, canvas)
    expect(moved).toEqual({ x: 120, y: 110, w: 200, h: 100 })

    const clamped = moveRect({ x: 900, y: 700, w: 200, h: 100 }, 500, 500, canvas)
    expect(clamped.x).toBe(800)
    expect(clamped.y).toBe(700)
  })

  it('resizeRect 调整尺寸时遵守最小宽高与画布边界', () => {
    const rect: Rect = { x: 100, y: 100, w: 200, h: 100 }
    const east = resizeRect(rect, 'e', 30, 0, canvas)
    expect(east.w).toBe(230)

    const shrink = resizeRect(rect, 'se', -500, -500, canvas)
    expect(shrink.w).toBeGreaterThanOrEqual(40)
    expect(shrink.h).toBeGreaterThanOrEqual(30)
  })
})
