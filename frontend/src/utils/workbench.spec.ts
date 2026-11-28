import { describe, expect, it } from 'vitest'
import type { WorkbenchSummary } from '@/types/api'
import {
  MAX_IMAGE_BYTES,
  buildStatCards,
  buildTrendOption,
  formatUpdateTime,
  isEmptySummary,
  normalizeTrend,
  statusText,
  validateImageFile,
} from '@/utils/workbench'

describe('buildStatCards', () => {
  it('按数据源/数据集/页面/分享顺序组装 4 张卡片', () => {
    const cards = buildStatCards({ datasources: 2, datasets: 3, pages: 4, templates: 5, shares: 1 })
    expect(cards.map((card) => card.key)).toEqual(['datasources', 'datasets', 'pages', 'shares'])
    expect(cards.map((card) => card.value)).toEqual([2, 3, 4, 1])
  })

  it('缺字段、负数、NaN 一律按 0 处理', () => {
    const cards = buildStatCards({ datasources: -1, datasets: Number.NaN, pages: 2.7 })
    expect(cards.map((card) => card.value)).toEqual([0, 0, 2, 0])
  })

  it('counts 为空时全部为 0', () => {
    expect(buildStatCards(null).every((card) => card.value === 0)).toBe(true)
  })
})

describe('normalizeTrend', () => {
  it('缺失日期补 0 并且与 dates 对齐', () => {
    const trend = normalizeTrend({ dates: ['2026-11-22', '2026-11-23'], pages: [2], datasets: [1, 3] })
    expect(trend.dates).toEqual(['2026-11-22', '2026-11-23'])
    expect(trend.pages).toEqual([0, 2])
    expect(trend.datasets).toEqual([1, 3])
  })

  it('超过 7 天时只保留最后 7 天', () => {
    const dates = Array.from({ length: 9 }, (_, index) => `2026-11-${String(index + 1).padStart(2, '0')}`)
    const trend = normalizeTrend({ dates, pages: [1, 2, 3, 4, 5, 6, 7, 8, 9] })
    expect(trend.dates).toHaveLength(7)
    expect(trend.dates[0]).toBe('2026-11-03')
    expect(trend.pages).toEqual([3, 4, 5, 6, 7, 8, 9])
  })

  it('dates 为空时返回空序列', () => {
    expect(normalizeTrend(null)).toEqual({ dates: [], pages: [], datasets: [] })
    expect(normalizeTrend({ dates: [], pages: [1] })).toEqual({ dates: [], pages: [], datasets: [] })
  })

  it('非数组或非数字元素按 0 处理', () => {
    const trend = normalizeTrend({
      dates: ['2026-11-22', '2026-11-23'],
      pages: [undefined, '3'] as unknown as number[],
      datasets: 'x' as unknown as number[],
    })
    expect(trend.pages).toEqual([0, 3])
    expect(trend.datasets).toEqual([0, 0])
  })
})

describe('buildTrendOption', () => {
  it('两组 series 使用传入的真实数据', () => {
    const option = buildTrendOption({ dates: ['2026-11-22'], pages: [2], datasets: [1] })
    const series = option.series as Array<{ name: string; data: number[] }>
    expect(series.map((item) => item.name)).toEqual(['页面', '数据集'])
    expect(series[0]?.data).toEqual([2])
    expect(series[1]?.data).toEqual([1])
  })
})

describe('isEmptySummary', () => {
  it('统计全 0 且无最近记录时为空', () => {
    const summary: WorkbenchSummary = {
      counts: { datasources: 0, datasets: 0, pages: 0, templates: 0, shares: 0 },
      trend: { dates: [], pages: [], datasets: [] },
      recentPages: [],
      recentDatasets: [],
    }
    expect(isEmptySummary(summary)).toBe(true)
  })

  it('任意计数不为 0 或存在最近记录时不为空', () => {
    const base: WorkbenchSummary = {
      counts: { datasources: 0, datasets: 0, pages: 0, templates: 0, shares: 0 },
      trend: { dates: [], pages: [], datasets: [] },
      recentPages: [],
      recentDatasets: [],
    }
    expect(isEmptySummary({ ...base, counts: { ...base.counts, shares: 1 } })).toBe(false)
    expect(
      isEmptySummary({
        ...base,
        recentDatasets: [{ id: 1, name: '数据集', datasourceName: null, status: 1, updateTime: null }],
      }),
    ).toBe(false)
  })

  it('null 视为空', () => {
    expect(isEmptySummary(null)).toBe(true)
  })
})

describe('validateImageFile', () => {
  it('合法图片通过', () => {
    expect(validateImageFile({ type: 'image/png', size: 1024 })).toEqual({ ok: true, message: '' })
  })

  it('非图片类型拒绝', () => {
    const result = validateImageFile({ type: 'application/pdf', size: 1024 })
    expect(result.ok).toBe(false)
    expect(result.message).toContain('只支持图片文件')
  })

  it('超过 512KB 拒绝', () => {
    const result = validateImageFile({ type: 'image/jpeg', size: MAX_IMAGE_BYTES + 1 })
    expect(result.ok).toBe(false)
    expect(result.message).toContain('512KB')
  })

  it('空文件 / 未选择文件拒绝', () => {
    expect(validateImageFile({ type: 'image/png', size: 0 }).ok).toBe(false)
    expect(validateImageFile(null).ok).toBe(false)
  })
})

describe('展示兜底', () => {
  it('更新时间空值显示 -', () => {
    expect(formatUpdateTime(null)).toBe('-')
    expect(formatUpdateTime('  ')).toBe('-')
    expect(formatUpdateTime('2026-11-28 18:20:00')).toBe('2026-11-28 18:20:00')
  })

  it('状态文案', () => {
    expect(statusText(1)).toBe('启用')
    expect(statusText(0)).toBe('停用')
    expect(statusText(null)).toBe('停用')
  })
})
