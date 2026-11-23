import type { EChartsOption } from 'echarts'
import type {
  CanvasConfig,
  ComponentProps,
  ComponentType,
  DatasetPreviewColumn,
  MetricAgg,
  MetricConfig,
  PageComponent,
} from '@/types/api'

/**
 * 可视化设计器的纯函数集合：
 * - 组件库元数据 / 默认 props / 默认尺寸
 * - 画布坐标换算（10px 吸附、边界约束、八向缩放）
 * - 数据聚合（SUM / AVG / COUNT / MAX / MIN / NONE，空值处理）
 * - ECharts option 构建（BAR / LINE / PIE）
 *
 * 全部为无副作用函数（不改入参），便于单元测试；视图层只负责状态与交互。
 */

/** 默认画布配置（设计稿尺寸 1920×1080） */
export const DEFAULT_CANVAS: CanvasConfig = {
  width: 1920,
  height: 1080,
  background: '#0b1a33',
}

/** 吸附栅格（px） */
export const GRID_SIZE = 10

/** 撤销 / 重做历史上限 */
export const MAX_HISTORY = 50

/** 组件最小尺寸（px） */
export const MIN_COMPONENT_WIDTH = 40
export const MIN_COMPONENT_HEIGHT = 30

/** 数据取数行数上限（与后端预览上限一致） */
export const MAX_PREVIEW_ROWS = 200

/** 指标聚合方式的中文名（属性面板下拉用） */
export const METRIC_AGG_OPTIONS: ReadonlyArray<{ value: MetricAgg; label: string }> = [
  { value: 'SUM', label: '求和 SUM' },
  { value: 'AVG', label: '平均 AVG' },
  { value: 'COUNT', label: '计数 COUNT' },
  { value: 'MAX', label: '最大 MAX' },
  { value: 'MIN', label: '最小 MIN' },
  { value: 'NONE', label: '不聚合 NONE' },
]

/** 组件库元数据（左侧组件库与默认尺寸） */
export interface ComponentMeta {
  type: ComponentType
  label: string
  /** 组件库分组：图表 / 基础 / 其他 */
  group: '图表' | '基础' | '其他'
  /** Element Plus 图标名 */
  icon: string
  width: number
  height: number
  /** 是否支持数据集绑定（文本/图片不支持） */
  bindable: boolean
}

export const COMPONENT_LIBRARY: ReadonlyArray<ComponentMeta> = [
  { type: 'BAR', label: '柱状图', group: '图表', icon: 'Histogram', width: 560, height: 320, bindable: true },
  { type: 'LINE', label: '折线图', group: '图表', icon: 'TrendCharts', width: 560, height: 320, bindable: true },
  { type: 'PIE', label: '饼图', group: '图表', icon: 'PieChart', width: 420, height: 320, bindable: true },
  { type: 'TABLE', label: '表格', group: '其他', icon: 'Grid', width: 560, height: 280, bindable: true },
  { type: 'TEXT', label: '文本', group: '基础', icon: 'Document', width: 320, height: 120, bindable: false },
  { type: 'IMAGE', label: '图片', group: '基础', icon: 'Picture', width: 320, height: 200, bindable: false },
  { type: 'STAT', label: '指标卡', group: '基础', icon: 'Odometer', width: 280, height: 140, bindable: true },
]

/** 按类型取组件库元数据 */
export function componentMeta(type: ComponentType): ComponentMeta {
  const found = COMPONENT_LIBRARY.find((item) => item.type === type)
  // 兜底：类型非法时退化为柱状图，避免设计器直接崩溃
  return found ?? COMPONENT_LIBRARY[0]
}

/* ------------------------------ props 访问器 ------------------------------ */

/** 读取字符串型 props（类型不符时返回 fallback） */
export function readString(
  props: ComponentProps,
  key: string,
  fallback = '',
): string {
  const value = props[key]
  return typeof value === 'string' ? value : fallback
}

/** 读取数字型 props（数字字符串也接受） */
export function readNumber(
  props: ComponentProps,
  key: string,
  fallback = 0,
): number {
  const value = props[key]
  if (typeof value === 'number' && Number.isFinite(value)) {
    return value
  }
  if (typeof value === 'string' && value.trim() !== '') {
    const parsed = Number(value)
    if (Number.isFinite(parsed)) {
      return parsed
    }
  }
  return fallback
}

/** 读取布尔型 props */
export function readBoolean(
  props: ComponentProps,
  key: string,
  fallback = false,
): boolean {
  const value = props[key]
  return typeof value === 'boolean' ? value : fallback
}

/* -------------------------------- 组件创建 -------------------------------- */

/** 生成组件唯一键（`c-` + 6 位小写字母/数字），并避开已存在的 uid */
export function createUid(existing: readonly string[] = []): string {
  const alphabet = 'abcdefghijklmnopqrstuvwxyz0123456789'
  let uid = ''
  do {
    let suffix = ''
    for (let i = 0; i < 6; i += 1) {
      suffix += alphabet[Math.floor(Math.random() * alphabet.length)]
    }
    uid = `c-${suffix}`
  } while (existing.includes(uid))
  return uid
}

/** 各类型组件的默认 props（契约 §3；每次调用返回新对象，避免共享引用） */
export function createDefaultProps(type: ComponentType): ComponentProps {
  switch (type) {
    case 'BAR':
      return {
        title: '柱状图',
        showLegend: true,
        showLabel: false,
        colorScheme: 'default',
        unit: '',
        horizontal: false,
      }
    case 'LINE':
      return {
        title: '折线图',
        showLegend: true,
        smooth: true,
        area: false,
        colorScheme: 'default',
        unit: '',
      }
    case 'PIE':
      return {
        title: '饼图',
        showLegend: true,
        donut: false,
        showLabel: true,
        colorScheme: 'default',
        unit: '',
      }
    case 'TABLE':
      return { title: '表格', stripe: true, pageSize: 10, showHeader: true }
    case 'TEXT':
      return { content: '双击右侧属性面板可编辑文本内容', fontSize: 20, color: '#ffffff', bold: false, align: 'left' }
    case 'IMAGE':
      return { url: '', fit: 'cover' }
    case 'STAT':
      return { title: '指标卡', unit: '', precision: 0, color: '#36cfc9', prefix: '' }
    default:
      return {}
  }
}

/** 创建组件的可选参数 */
export interface CreateComponentOptions {
  x?: number
  y?: number
  zIndex?: number
  /** 同名组件序号（>0 时追加到名称后） */
  index?: number
  existingUids?: readonly string[]
}

/** 创建默认组件实例（尺寸取自组件库，数据绑定为空） */
export function createComponent(
  type: ComponentType,
  options: CreateComponentOptions = {},
): PageComponent {
  const meta = componentMeta(type)
  const index = options.index ?? 0
  return {
    uid: createUid(options.existingUids),
    compType: type,
    name: index > 0 ? `${meta.label} ${index}` : meta.label,
    x: options.x ?? 40,
    y: options.y ?? 40,
    w: meta.width,
    h: meta.height,
    zIndex: options.zIndex ?? 1,
    props: createDefaultProps(type),
    data: meta.bindable
      ? { datasetId: null, dimensionField: '', metrics: [], limit: 100 }
      : null,
  }
}

/** 下一个可用层级（当前最大值 + 1） */
export function nextZIndex(components: readonly PageComponent[]): number {
  return components.reduce((max, item) => Math.max(max, item.zIndex), 0) + 1
}

/**
 * 新增组件时的默认插入位置。
 * 按已有组件数量阶梯错开（每层 32px，8 层循环），避免多次添加后组件完全重叠、难以选中。
 */
export function defaultInsertPosition(count: number): { x: number; y: number } {
  const step = (Math.max(0, Math.trunc(count)) % 8) * 32
  return { x: 60 + step, y: 60 + step }
}

/** 组件已绑定的数据集 id 列表（去重，忽略未绑定与文本/图片） */
export function collectDatasetIds(
  components: readonly PageComponent[],
): number[] {
  const ids = new Set<number>()
  for (const component of components) {
    const datasetId = component.data?.datasetId
    if (typeof datasetId === 'number' && datasetId > 0) {
      ids.add(datasetId)
    }
  }
  return [...ids]
}

/* ------------------------------ 坐标与缩放 ------------------------------ */

export interface Rect {
  x: number
  y: number
  w: number
  h: number
}

export interface CanvasSize {
  width: number
  height: number
}

/** 八向缩放手柄 */
export type ResizeHandle = 'nw' | 'n' | 'ne' | 'e' | 'se' | 's' | 'sw' | 'w'

/** 吸附到栅格（四舍五入） */
export function snapValue(value: number, grid = GRID_SIZE): number {
  return Math.round(value / grid) * grid
}

/** 通用区间约束 */
export function clampValue(value: number, min: number, max: number): number {
  if (max < min) {
    return min
  }
  return Math.min(Math.max(value, min), max)
}

/** 拖拽移动：位移吸附到栅格，并保证组件完整留在画布内 */
export function moveRect(
  rect: Rect,
  dx: number,
  dy: number,
  canvas: CanvasSize,
  grid = GRID_SIZE,
): Rect {
  const w = clampValue(rect.w, MIN_COMPONENT_WIDTH, canvas.width)
  const h = clampValue(rect.h, MIN_COMPONENT_HEIGHT, canvas.height)
  const x = clampValue(
    snapValue(rect.x + dx, grid),
    0,
    Math.max(0, canvas.width - w),
  )
  const y = clampValue(
    snapValue(rect.y + dy, grid),
    0,
    Math.max(0, canvas.height - h),
  )
  return { x, y, w, h }
}

/**
 * 缩放：按手柄方向调整对应边，边吸附到栅格；
 * 保证不越过最小尺寸与画布边界（拖过边界时保持对边固定）。
 */
export function resizeRect(
  rect: Rect,
  handle: ResizeHandle,
  dx: number,
  dy: number,
  canvas: CanvasSize,
  grid = GRID_SIZE,
): Rect {
  let left = rect.x
  let top = rect.y
  let right = rect.x + rect.w
  let bottom = rect.y + rect.h

  if (handle.includes('w')) {
    left = snapValue(rect.x + dx, grid)
  }
  if (handle.includes('e')) {
    right = snapValue(rect.x + rect.w + dx, grid)
  }
  if (handle.includes('n')) {
    top = snapValue(rect.y + dy, grid)
  }
  if (handle.includes('s')) {
    bottom = snapValue(rect.y + rect.h + dy, grid)
  }

  // 最小尺寸：向拖拽方向的那条边让位，保持对边不动
  if (right - left < MIN_COMPONENT_WIDTH) {
    if (handle.includes('w')) {
      left = right - MIN_COMPONENT_WIDTH
    } else {
      right = left + MIN_COMPONENT_WIDTH
    }
  }
  if (bottom - top < MIN_COMPONENT_HEIGHT) {
    if (handle.includes('n')) {
      top = bottom - MIN_COMPONENT_HEIGHT
    } else {
      bottom = top + MIN_COMPONENT_HEIGHT
    }
  }

  // 画布边界约束
  left = clampValue(left, 0, canvas.width - MIN_COMPONENT_WIDTH)
  top = clampValue(top, 0, canvas.height - MIN_COMPONENT_HEIGHT)
  right = clampValue(right, left + MIN_COMPONENT_WIDTH, canvas.width)
  bottom = clampValue(bottom, top + MIN_COMPONENT_HEIGHT, canvas.height)

  return { x: left, y: top, w: right - left, h: bottom - top }
}

/* -------------------------------- 数据聚合 -------------------------------- */

/** 将任意单元格值转成数字：数字 / 数字字符串有效，其余（含 null、空串）返回 null */
export function toNumber(value: unknown): number | null {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null
  }
  if (typeof value === 'string') {
    const text = value.trim()
    if (!text) {
      return null
    }
    const parsed = Number(text)
    return Number.isFinite(parsed) ? parsed : null
  }
  return null
}

/**
 * 单指标聚合：
 * - COUNT 统计非空值个数（不限数字）
 * - SUM/AVG/MAX/MIN 只统计可转数字的值
 * - NONE 取第一个可转数字的值（用于「不聚合」展示）
 * 无有效值时统一返回 0。
 */
export function aggregateValues(
  values: readonly unknown[],
  agg: MetricAgg,
): number {
  if (agg === 'COUNT') {
    return values.filter(
      (value) =>
        value !== null &&
        value !== undefined &&
        !(typeof value === 'string' && value.trim() === ''),
    ).length
  }

  const numeric = values
    .map((value) => toNumber(value))
    .filter((value): value is number => value !== null)

  if (numeric.length === 0) {
    return 0
  }

  switch (agg) {
    case 'SUM':
      return numeric.reduce((total, value) => total + value, 0)
    case 'AVG':
      return (
        numeric.reduce((total, value) => total + value, 0) / numeric.length
      )
    case 'MAX':
      return numeric.reduce((max, value) => Math.max(max, value), numeric[0])
    case 'MIN':
      return numeric.reduce((min, value) => Math.min(min, value), numeric[0])
    case 'NONE':
    default:
      return numeric[0]
  }
}

/** 聚合后的一组数据（EMCharts series 的数据源） */
export interface AggregatedSeries {
  field: string
  label: string
  agg: MetricAgg
  data: number[]
}

/** 聚合结果：分类轴 + 每个指标的数值序列 */
export interface AggregatedResult {
  categories: string[]
  series: AggregatedSeries[]
}

/** 分类值格式化：空值统一显示「空值」，日期只取 yyyy-MM-dd */
export function formatCategory(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '空值'
  }
  if (value instanceof Date) {
    return value.toISOString().slice(0, 10)
  }
  return String(value)
}

/** 按维度字段分组，再按指标聚合；返回分类与各指标序列（保持首次出现顺序） */
export function aggregateRows(
  rows: readonly Record<string, unknown>[],
  dimensionField: string,
  metrics: readonly MetricConfig[],
): AggregatedResult {
  if (!dimensionField || metrics.length === 0) {
    return { categories: [], series: [] }
  }

  const groups = new Map<string, Record<string, unknown>[]>()
  for (const row of rows) {
    const key = formatCategory(row[dimensionField])
    const bucket = groups.get(key)
    if (bucket) {
      bucket.push(row)
    } else {
      groups.set(key, [row])
    }
  }

  const categories = [...groups.keys()]
  const series = metrics.map((metric) => ({
    field: metric.field,
    label: metric.label || metric.field,
    agg: metric.agg,
    data: categories.map((category) =>
      aggregateValues(
        (groups.get(category) ?? []).map((row) => row[metric.field]),
        metric.agg,
      ),
    ),
  }))

  return { categories, series }
}

/** 指标卡取值：对全部行按指标聚合 */
export function computeStatValue(
  rows: readonly Record<string, unknown>[],
  metric: MetricConfig,
): number {
  return aggregateValues(
    rows.map((row) => row[metric.field]),
    metric.agg,
  )
}

/** 指标卡数值格式化：四舍五入到指定小数位，并加千分位 */
export function formatStatValue(value: number, precision = 0): string {
  const digits = Math.max(0, Math.min(6, Math.round(precision)))
  const fixed = value.toFixed(digits)
  const [integer, decimal] = fixed.split('.')
  const grouped = integer.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  return decimal ? `${grouped}.${decimal}` : grouped
}

/* ------------------------------ ECharts option ------------------------------ */

/** 配色方案：默认 / 暖色 / 冷色 / 深色 */
export const COLOR_SCHEMES: Record<string, readonly string[]> = {
  default: ['#3b82f6', '#36cfc9', '#f59e0b', '#a855f7', '#ef4444', '#22c55e'],
  warm: ['#f97316', '#ef4444', '#f59e0b', '#ec4899', '#fb7185', '#facc15'],
  cool: ['#38bdf8', '#22d3ee', '#818cf8', '#34d399', '#a78bfa', '#2dd4bf'],
  dark: ['#60a5fa', '#2dd4bf', '#c084fc', '#f472b6', '#fbbf24', '#4ade80'],
}

/** 取配色数组（未知方案回退 default） */
export function paletteOf(colorScheme?: string): string[] {
  const scheme = colorScheme && COLOR_SCHEMES[colorScheme] ? colorScheme : 'default'
  return [...COLOR_SCHEMES[scheme]]
}

/** 图表通用标题配置（无标题时返回 undefined，避免出现空标题占位） */
function buildTitle(
  title: string,
): EChartsOption['title'] {
  if (!title) {
    return undefined
  }
  return {
    text: title,
    left: 'center',
    top: 8,
    textStyle: { color: '#eaf2ff', fontSize: 14, fontWeight: 500 },
  }
}

/** 构建柱状图 option（支持 horizontal 横向条形图） */
export function buildBarOption(
  props: ComponentProps,
  result: AggregatedResult,
): EChartsOption {
  const title = readString(props, 'title', '')
  const showLegend = readBoolean(props, 'showLegend', true)
  const showLabel = readBoolean(props, 'showLabel', false)
  const unit = readString(props, 'unit', '')
  const horizontal = readBoolean(props, 'horizontal', false)
  const palette = paletteOf(readString(props, 'colorScheme', 'default'))

  const series = result.series.map((item, index) => ({
    name: item.label,
    type: 'bar' as const,
    barMaxWidth: 42,
    itemStyle: { color: palette[index % palette.length] },
    label: {
      show: showLabel,
      position: (horizontal ? 'right' : 'top') as 'right' | 'top',
    },
    data: item.data,
  }))

  const categoryAxis = {
    type: 'category' as const,
    data: result.categories,
    axisLabel: { color: '#c9d6ea' },
    axisLine: { lineStyle: { color: '#2c4160' } },
  }
  const valueAxis = {
    type: 'value' as const,
    name: unit,
    nameTextStyle: { color: '#8ea6c8' },
    axisLabel: { color: '#c9d6ea' },
    splitLine: { lineStyle: { color: 'rgba(120, 150, 190, 0.18)' } },
  }

  return {
    backgroundColor: 'transparent',
    title: buildTitle(title),
    tooltip: { trigger: 'axis' },
    legend: {
      show: showLegend,
      top: 6,
      right: 12,
      textStyle: { color: '#c9d6ea' },
    },
    grid: { left: 52, right: 28, top: title ? 56 : 36, bottom: 40 },
    xAxis: horizontal ? valueAxis : categoryAxis,
    yAxis: horizontal ? categoryAxis : valueAxis,
    series,
  }
}

/** 构建折线图 option（smooth / area 开关） */
export function buildLineOption(
  props: ComponentProps,
  result: AggregatedResult,
): EChartsOption {
  const title = readString(props, 'title', '')
  const showLegend = readBoolean(props, 'showLegend', true)
  const smooth = readBoolean(props, 'smooth', true)
  const area = readBoolean(props, 'area', false)
  const unit = readString(props, 'unit', '')
  const palette = paletteOf(readString(props, 'colorScheme', 'default'))

  const series = result.series.map((item, index) => ({
    name: item.label,
    type: 'line' as const,
    smooth,
    symbol: 'circle' as const,
    symbolSize: 6,
    lineStyle: { width: 2, color: palette[index % palette.length] },
    itemStyle: { color: palette[index % palette.length] },
    areaStyle: area
      ? { opacity: 0.18, color: palette[index % palette.length] }
      : undefined,
    data: item.data,
  }))

  return {
    backgroundColor: 'transparent',
    title: buildTitle(title),
    tooltip: { trigger: 'axis' },
    legend: {
      show: showLegend,
      top: 6,
      right: 12,
      textStyle: { color: '#c9d6ea' },
    },
    grid: { left: 52, right: 28, top: title ? 56 : 36, bottom: 40 },
    xAxis: {
      type: 'category',
      data: result.categories,
      boundaryGap: false,
      axisLabel: { color: '#c9d6ea' },
      axisLine: { lineStyle: { color: '#2c4160' } },
    },
    yAxis: {
      type: 'value',
      name: unit,
      nameTextStyle: { color: '#8ea6c8' },
      axisLabel: { color: '#c9d6ea' },
      splitLine: { lineStyle: { color: 'rgba(120, 150, 190, 0.18)' } },
    },
    series,
  }
}

/** 构建饼图 option（donut 控制环形；取第一个指标作为数值） */
export function buildPieOption(
  props: ComponentProps,
  result: AggregatedResult,
): EChartsOption {
  const title = readString(props, 'title', '')
  const showLegend = readBoolean(props, 'showLegend', true)
  const donut = readBoolean(props, 'donut', false)
  const showLabel = readBoolean(props, 'showLabel', true)
  const unit = readString(props, 'unit', '')
  const palette = paletteOf(readString(props, 'colorScheme', 'default'))
  const first = result.series[0]
  const data = result.categories.map((name, index) => ({
    name,
    value: first ? first.data[index] ?? 0 : 0,
  }))

  return {
    backgroundColor: 'transparent',
    color: palette,
    title: buildTitle(title),
    tooltip: {
      trigger: 'item',
      valueFormatter: (value) => `${String(value)}${unit}`,
    },
    legend: {
      show: showLegend,
      bottom: 6,
      textStyle: { color: '#c9d6ea' },
    },
    series: [
      {
        name: first?.label || title || '数值',
        type: 'pie',
        radius: donut ? ['42%', '68%'] : '66%',
        center: ['50%', '52%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: DEFAULT_CANVAS.background, borderWidth: 2 },
        label: { show: showLabel, color: '#eaf2ff' },
        emphasis: { label: { show: true } },
        data,
      },
    ],
  }
}

/** 按组件类型构建图表 option（非图表类型返回 null） */
export function buildChartOption(
  type: ComponentType,
  props: ComponentProps,
  result: AggregatedResult,
): EChartsOption | null {
  switch (type) {
    case 'BAR':
      return buildBarOption(props, result)
    case 'LINE':
      return buildLineOption(props, result)
    case 'PIE':
      return buildPieOption(props, result)
    default:
      return null
  }
}

/** 预览结果列 → 表格列（直接复用 label，缺省用 name） */
export function buildTableColumns(
  columns: readonly DatasetPreviewColumn[],
): Array<{ prop: string; label: string }> {
  return columns.map((column) => ({
    prop: column.name,
    label: column.label || column.name,
  }))
}
