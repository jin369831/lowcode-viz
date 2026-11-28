import { describe, expect, it } from 'vitest'
import {
  ZOOM_MAX,
  ZOOM_MIN,
  ZOOM_STEP,
  anchoredScroll,
  clampZoom,
  nextZoom,
  resolveScale,
} from './useWheelZoom'

describe('nextZoom', () => {
  it('向上滚（deltaY < 0）按 1.1 倍放大', () => {
    expect(nextZoom(1, -100)).toBeCloseTo(ZOOM_STEP, 5)
    expect(nextZoom(0.5, -1)).toBeCloseTo(0.55, 5)
  })

  it('向下滚（deltaY > 0）按 1.1 倍缩小', () => {
    expect(nextZoom(1, 100)).toBeCloseTo(1 / ZOOM_STEP, 5)
    expect(nextZoom(2, 3)).toBeCloseTo(2 / ZOOM_STEP, 5)
  })

  it('放大不超过 300%、缩小不低于 10%', () => {
    expect(nextZoom(2.9, -1000)).toBe(ZOOM_MAX)
    expect(nextZoom(0.11, 1000)).toBe(ZOOM_MIN)
    expect(nextZoom(3, -10)).toBe(ZOOM_MAX)
    expect(nextZoom(0.1, 10)).toBe(ZOOM_MIN)
  })

  it('deltaY 为 0 / NaN / 非数字时保持不变', () => {
    expect(nextZoom(0.8, 0)).toBe(0.8)
    expect(nextZoom(0.8, Number.NaN)).toBe(0.8)
    // 非法当前比例按 10% 处理，再按滚轮方向放大一格
    expect(nextZoom(Number.NaN, -1)).toBeCloseTo(ZOOM_MIN * ZOOM_STEP, 5)
  })

  it('可自定义步进倍数', () => {
    expect(nextZoom(1, -1, 1.5)).toBeCloseTo(1.5, 5)
    expect(nextZoom(1.5, 1, 1.5)).toBeCloseTo(1, 5)
  })
})

describe('clampZoom', () => {
  it('把非法值收敛到最小比例，正常值保持', () => {
    expect(clampZoom(0.05)).toBe(ZOOM_MIN)
    expect(clampZoom(9)).toBe(ZOOM_MAX)
    expect(clampZoom(1.25)).toBe(1.25)
    expect(clampZoom(Number.NaN)).toBe(ZOOM_MIN)
  })
})

describe('resolveScale', () => {
  it('未显式指定时使用容器自适应比例', () => {
    expect(resolveScale(null, 0.31)).toBeCloseTo(0.31, 5)
  })

  it('显式比例优先，不随容器变化漂移', () => {
    expect(resolveScale(1, 0.97)).toBe(1)
    expect(resolveScale(0.5, 0.31)).toBe(0.5)
  })

  it('显式比例同样收敛到 10%–300%', () => {
    expect(resolveScale(5, 0.31)).toBe(ZOOM_MAX)
    expect(resolveScale(0.01, 0.31)).toBe(ZOOM_MIN)
    expect(resolveScale(Number.NaN, 0.31)).toBe(ZOOM_MIN)
  })
})

describe('anchoredScroll', () => {
  it('放大时保持光标下的画布内容不动（滚动位置随之增大）', () => {
    const result = anchoredScroll(
      { scrollLeft: 100, scrollTop: 50, viewportX: 200, viewportY: 100 },
      0.5,
      1,
    )
    // content = (100 + 200) / 0.5 = 600 → 600 * 1 - 200 = 400
    expect(result.scrollLeft).toBeCloseTo(400, 5)
    // content = (50 + 100) / 0.5 = 300 → 300 * 1 - 100 = 200
    expect(result.scrollTop).toBeCloseTo(200, 5)
  })

  it('缩小时滚动位置按比例减小，且不会出现负值', () => {
    const result = anchoredScroll(
      { scrollLeft: 400, scrollTop: 200, viewportX: 200, viewportY: 100 },
      1,
      0.5,
    )
    expect(result.scrollLeft).toBeCloseTo(100, 5)
    expect(result.scrollTop).toBeCloseTo(50, 5)

    const edge = anchoredScroll({ scrollLeft: 0, scrollTop: 0, viewportX: 10, viewportY: 10 }, 1, 0.5)
    expect(edge.scrollLeft).toBe(0)
    expect(edge.scrollTop).toBe(0)
  })

  it('比例非法时按最小比例处理，结果仍然有限', () => {
    const result = anchoredScroll(
      { scrollLeft: 10, scrollTop: 20, viewportX: 30, viewportY: 40 },
      0,
      0,
    )
    expect(Number.isFinite(result.scrollLeft)).toBe(true)
    expect(Number.isFinite(result.scrollTop)).toBe(true)
    expect(result.scrollLeft).toBeGreaterThanOrEqual(0)
    expect(result.scrollTop).toBeGreaterThanOrEqual(0)
  })
})
