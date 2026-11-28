import type { EChartsOption } from 'echarts'
import type { WorkbenchCounts, WorkbenchSummary, WorkbenchTrend } from '@/types/api'

/** 趋势图固定展示最近 7 天 */
export const TREND_DAYS = 7

/** 图片组件本地上传大小上限：512 KB */
export const MAX_IMAGE_BYTES = 512 * 1024

/** 统计卡标识 */
export type StatCardKey = 'datasources' | 'datasets' | 'pages' | 'shares'

/** 工作台统计卡 */
export interface StatCard {
  key: StatCardKey
  label: string
  value: number
  unit: string
}

/** 图片文件校验结果 */
export interface ImageFileCheck {
  ok: boolean
  /** 不通过时的中文提示；通过时为空串 */
  message: string
}

/** 图片文件的最小结构（便于单测，不依赖浏览器 File） */
export interface ImageFileLike {
  type: string
  size: number
  name?: string
}

const STAT_CARD_META: ReadonlyArray<{ key: StatCardKey; label: string; unit: string }> = [
  { key: 'datasources', label: '数据源', unit: '个' },
  { key: 'datasets', label: '数据集', unit: '个' },
  { key: 'pages', label: '页面', unit: '个' },
  { key: 'shares', label: '分享', unit: '个' },
]

/** 把任意输入收敛为非负整数，避免接口缺字段时显示 NaN */
function toCount(value: unknown): number {
  const num = typeof value === 'number' ? value : Number(value)
  if (!Number.isFinite(num) || num <= 0) {
    return 0
  }
  return Math.floor(num)
}

/**
 * 组装 4 张统计卡（数据源 / 数据集 / 页面 / 分享）。
 * counts 缺失或字段异常时按 0 处理，保证卡片始终可渲染。
 */
export function buildStatCards(counts?: Partial<WorkbenchCounts> | null): StatCard[] {
  return STAT_CARD_META.map((meta) => ({
    key: meta.key,
    label: meta.label,
    value: toCount(counts?.[meta.key]),
    unit: meta.unit,
  }))
}

/**
 * 规范化趋势数据：
 * - dates 缺失时返回空序列；
 * - pages / datasets 与 dates 对齐（多余截断，缺失补 0）；
 * - 只保留最近 7 天。
 */
export function normalizeTrend(
  trend?: Partial<WorkbenchTrend> | null,
  days: number = TREND_DAYS,
): WorkbenchTrend {
  const rawDates = Array.isArray(trend?.dates) ? trend?.dates ?? [] : []
  const dates = rawDates
    .filter((item): item is string => typeof item === 'string' && item.length > 0)
    .slice(-days)
  if (dates.length === 0) {
    return { dates: [], pages: [], datasets: [] }
  }
  const align = (values: unknown): number[] => {
    const list = Array.isArray(values) ? values : []
    const tail = list.slice(-dates.length)
    // 序列比 dates 短时在「前端」补 0：趋势按日期递增，最新数据对齐最后一天
    const padding = Math.max(0, dates.length - tail.length)
    const aligned = [...Array<number>(padding).fill(0), ...tail.map((item) => toCount(item))]
    return aligned.slice(-dates.length)
  }
  return {
    dates,
    pages: align(trend?.pages),
    datasets: align(trend?.datasets),
  }
}

/**
 * 用趋势数据构建 ECharts 柱状图配置（页面 / 数据集两组）。
 * 按天新建数量是离散计数，柱状图比折线更易读。
 */
export function buildTrendOption(trend: WorkbenchTrend): EChartsOption {
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { data: ['页面', '数据集'], top: 0 },
    grid: { left: 44, right: 24, top: 40, bottom: 32 },
    xAxis: {
      type: 'category',
      data: trend.dates,
      axisLine: { lineStyle: { color: '#dcdfe6' } },
      axisTick: { alignWithLabel: true },
      axisLabel: { color: '#909399' },
    },
    yAxis: {
      type: 'value',
      minInterval: 1,
      axisLabel: { color: '#909399' },
      splitLine: { lineStyle: { color: '#f0f2f5' } },
    },
    series: [
      {
        name: '页面',
        type: 'bar',
        barMaxWidth: 16,
        itemStyle: { color: '#409eff', borderRadius: [3, 3, 0, 0] },
        data: trend.pages,
      },
      {
        name: '数据集',
        type: 'bar',
        barMaxWidth: 16,
        itemStyle: { color: '#67c23a', borderRadius: [3, 3, 0, 0] },
        data: trend.datasets,
      },
    ],
  }
}

/**
 * 是否「全空」：统计全为 0 且最近列表都为空。
 * 用于展示新建数据源的引导（接口失败时由页面单独处理错误态）。
 */
export function isEmptySummary(summary?: Partial<WorkbenchSummary> | null): boolean {
  if (!summary) {
    return true
  }
  const counts: Partial<WorkbenchCounts> = summary.counts ?? {}
  const total = (['datasources', 'datasets', 'pages', 'templates', 'shares'] as const).reduce(
    (sum, key) => sum + toCount(counts[key]),
    0,
  )
  const recentPages = Array.isArray(summary.recentPages) ? summary.recentPages.length : 0
  const recentDatasets = Array.isArray(summary.recentDatasets) ? summary.recentDatasets.length : 0
  return total === 0 && recentPages === 0 && recentDatasets === 0
}

/**
 * 校验图片文件：类型必须 image/*，大小 ≤ 512KB。
 * 通过时返回 { ok: true, message: '' }，失败时 message 为中文提示。
 */
export function validateImageFile(file?: ImageFileLike | null): ImageFileCheck {
  if (!file) {
    return { ok: false, message: '请选择图片文件' }
  }
  const type = typeof file.type === 'string' ? file.type.toLowerCase() : ''
  if (!type.startsWith('image/')) {
    return { ok: false, message: '只支持图片文件（image/*）' }
  }
  const size = typeof file.size === 'number' && Number.isFinite(file.size) ? file.size : 0
  if (size <= 0) {
    return { ok: false, message: '图片内容为空，请重新选择' }
  }
  if (size > MAX_IMAGE_BYTES) {
    return { ok: false, message: '图片不能超过 512KB，请压缩后重试' }
  }
  return { ok: true, message: '' }
}

/** 时间展示兜底：null / 空串显示 '-' */
export function formatUpdateTime(value?: string | null): string {
  if (typeof value !== 'string') {
    return '-'
  }
  const text = value.trim()
  return text.length > 0 ? text : '-'
}

/** 状态文案：1 启用，其余停用 */
export function statusText(status?: number | boolean | null): string {
  return Number(status) === 1 ? '启用' : '停用'
}
