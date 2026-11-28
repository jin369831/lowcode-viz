import type {
  CanvasConfig,
  ComponentData,
  ComponentType,
  MetricAgg,
  MetricConfig,
  PageComponent,
  ShareAccessMode,
  ViewPageVO,
} from '@/types/api'
import { buildComponentFilters, normalizeComponentFilter } from './componentFilter'
import { DEFAULT_CANVAS, MAX_PREVIEW_ROWS } from './designer'

/**
 * 公开查看端 / 大屏预览的纯函数集合（P0 四期）：
 * - 分享链接拼接与复制文案
 * - 查看端密码状态机（原文 → 需密码 → 带 ticket 重取 → 内容）
 * - 快照数据容错（canvasJson 解析、组件与数据绑定的宽松归一）
 * - 等比缩放铺满视口的比例计算
 *
 * 全部为无副作用函数，便于单元测试；真实请求与 DOM 操作在视图层完成。
 */

/* ------------------------------ 分享链接 ------------------------------ */

/**
 * 拼接公开查看链接：`${origin}/view/${token}`。
 * origin 末尾的斜杠会被去掉，避免出现 `//view` ；token 为空时返回空串。
 */
export function buildShareLink(token: string, origin: string): string {
  const cleanToken = String(token ?? '').trim()
  if (!cleanToken) {
    return ''
  }
  const base = String(origin ?? '').trim().replace(/\/+$/, '')
  return `${base}/view/${encodeURIComponent(cleanToken)}`
}

/**
 * 匿名查看端的图表取数地址：`/view/{token}/datasets/{id}/preview`。
 * 后端只放行分享快照里引用过的数据集；token 为空时返回空串。
 */
export function viewDatasetPreviewPath(token: string, datasetId: number): string {
  const cleanToken = String(token ?? '').trim()
  if (!cleanToken || !(datasetId > 0)) {
    return ''
  }
  return `/view/${encodeURIComponent(cleanToken)}/datasets/${Math.trunc(datasetId)}/preview`
}

/** 分享访问模式的中文名 */
export function formatShareAccessMode(mode: ShareAccessMode | string | null | undefined): string {
  return mode === 'PASSWORD' ? '密码访问' : '公开访问'
}

/**
 * 有效期展示：空值表示永久有效；ISO 字符串（含 T）转换为契约的 `yyyy-MM-dd HH:mm:ss` 风格。
 */
export function formatExpireAt(value: string | null | undefined): string {
  const text = String(value ?? '').trim()
  if (!text) {
    return '永久有效'
  }
  return text.replace('T', ' ').replace(/\.\d+$/, '')
}

/* ------------------------------ ticket 存取 ------------------------------ */

/** sessionStorage 的最小接口（便于在 node 环境用内存实现做单测） */
export interface ViewTicketStorage {
  getItem(key: string): string | null
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

/** 票据在 sessionStorage 中的键名（按 token 隔离，避免多个分享链接互相覆盖） */
export function viewTicketKey(token: string): string {
  return `lowcode_view_ticket_${String(token ?? '').trim()}`
}

/** 读取本地票据；不存在时返回 null */
export function readViewTicket(
  token: string,
  storage: ViewTicketStorage | null | undefined,
): string | null {
  if (!storage) {
    return null
  }
  const ticket = storage.getItem(viewTicketKey(token))
  return ticket && ticket.trim() ? ticket : null
}

/** 保存票据（校验通过后调用） */
export function saveViewTicket(
  token: string,
  ticket: string,
  storage: ViewTicketStorage | null | undefined,
): void {
  if (!storage) {
    return
  }
  const clean = String(ticket ?? '').trim()
  if (!clean) {
    return
  }
  storage.setItem(viewTicketKey(token), clean)
}

/** 清除票据（验证失败或链接失效时调用） */
export function clearViewTicket(
  token: string,
  storage: ViewTicketStorage | null | undefined,
): void {
  storage?.removeItem(viewTicketKey(token))
}

/* ---------------------------- 快照数据容错 ---------------------------- */

const COMPONENT_TYPES: readonly ComponentType[] = [
  'BAR',
  'LINE',
  'PIE',
  'TABLE',
  'TEXT',
  'IMAGE',
  'STAT',
]

const METRIC_AGGS: readonly MetricAgg[] = ['NONE', 'SUM', 'AVG', 'COUNT', 'MAX', 'MIN']

/** 是否为有限数字 */
function isFiniteNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value)
}

/** 取正数，非法时回退 */
function positiveOr(value: unknown, fallback: number): number {
  return isFiniteNumber(value) && value > 0 ? value : fallback
}

/** 取数字，非法时回退 */
function numberOr(value: unknown, fallback: number): number {
  return isFiniteNumber(value) ? value : fallback
}

/**
 * 解析 canvas_json（后端整体 PUT/快照里是字符串，公开查看接口也可能是已解析对象）。
 * 任何异常（JSON 语法错误、字段缺失）都回退到默认画布，保证查看端不白屏。
 */
export function parseCanvasJson(
  raw: string | Partial<CanvasConfig> | null | undefined,
): CanvasConfig {
  const fallback: CanvasConfig = { ...DEFAULT_CANVAS }
  let source: unknown = raw
  if (typeof raw === 'string') {
    const text = raw.trim()
    if (!text) {
      return fallback
    }
    try {
      source = JSON.parse(text) as unknown
    } catch {
      return fallback
    }
  }
  if (!source || typeof source !== 'object' || Array.isArray(source)) {
    return fallback
  }
  const record = source as Record<string, unknown>
  const background = record.background
  return {
    width: positiveOr(record.width, fallback.width),
    height: positiveOr(record.height, fallback.height),
    background:
      typeof background === 'string' && background.trim()
        ? background.trim()
        : fallback.background,
  }
}

/** 组件类型归一：未知类型退化为文本，避免渲染崩溃 */
function normalizeCompType(value: unknown): ComponentType {
  return COMPONENT_TYPES.includes(value as ComponentType) ? (value as ComponentType) : 'TEXT'
}

/** 聚合方式归一 */
function normalizeAgg(value: unknown): MetricAgg {
  return METRIC_AGGS.includes(value as MetricAgg) ? (value as MetricAgg) : 'SUM'
}

/**
 * 数据绑定归一：没有有效 datasetId 的绑定视为「未绑定」（返回 null），
 * 这样文本/图片组件或空绑定不会被误判为图表缺数据。
 */
export function normalizeComponentData(raw: unknown): ComponentData | null {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
    return null
  }
  const record = raw as Record<string, unknown>
  const datasetId = isFiniteNumber(record.datasetId) && record.datasetId > 0 ? record.datasetId : null
  if (datasetId === null) {
    return null
  }
  const metricsRaw = Array.isArray(record.metrics) ? record.metrics : []
  const metrics: MetricConfig[] = []
  for (const item of metricsRaw) {
    if (!item || typeof item !== 'object') {
      continue
    }
    const metric = item as Record<string, unknown>
    const field = typeof metric.field === 'string' ? metric.field.trim() : ''
    if (!field) {
      continue
    }
    metrics.push({
      field,
      label: typeof metric.label === 'string' && metric.label.trim() ? metric.label.trim() : field,
      agg: normalizeAgg(metric.agg),
    })
  }
  const limit = Math.min(
    MAX_PREVIEW_ROWS,
    Math.max(1, Math.round(numberOr(record.limit, MAX_PREVIEW_ROWS))),
  )
  // 组件级过滤条件随快照下发给只读渲染，取数时按同一签名命中缓存
  const filters = buildComponentFilters(
    Array.isArray(record.filters) ? record.filters.map((item) => normalizeComponentFilter(item)) : [],
  )
  return {
    datasetId,
    dimensionField:
      typeof record.dimensionField === 'string' ? record.dimensionField.trim() : '',
    metrics,
    limit,
    ...(filters.length > 0 ? { filters } : {}),
  }
}

/**
 * 快照组件归一：补齐位置尺寸与 zIndex 的默认值，保证只读渲染稳定。
 * 后端组件 VO 使用 zIndex 驼峰字段，快照 JSON 与之保持一致。
 */
export function normalizeSnapshotComponents(
  raw: readonly PageComponent[] | null | undefined,
): PageComponent[] {
  if (!Array.isArray(raw)) {
    return []
  }
  return raw.map((item, index) => {
    const record = (item ?? {}) as Partial<PageComponent>
    const uid = typeof record.uid === 'string' && record.uid.trim() ? record.uid : `c-${index + 1}`
    const props =
      record.props && typeof record.props === 'object' && !Array.isArray(record.props)
        ? record.props
        : {}
    return {
      uid,
      compType: normalizeCompType(record.compType),
      name: typeof record.name === 'string' && record.name.trim() ? record.name : uid,
      x: numberOr(record.x, 0),
      y: numberOr(record.y, 0),
      w: Math.max(1, numberOr(record.w, 200)),
      h: Math.max(1, numberOr(record.h, 120)),
      zIndex: numberOr(record.zIndex, index + 1),
      props,
      data: normalizeComponentData(record.data),
    }
  })
}

/* ---------------------------- 查看端状态机 ---------------------------- */

/** 查看端页面阶段的展示状态 */
export type ViewStage = 'loading' | 'need-password' | 'ready' | 'error'

/** 查看端下一步动作 */
export type ViewStep =
  | 'wait'
  | 'request'
  | 'request-with-ticket'
  | 'ask-password'
  | 'show-content'
  | 'show-error'

/** 状态机输入：请求中 / 错误 / 已拿到数据 / 本地是否已有 ticket */
export interface ViewFlowState {
  loading: boolean
  error: string | null
  data: Pick<ViewPageVO, 'needPassword'> | null
  hasTicket: boolean
}

/**
 * 密码模式状态机：
 * 首次请求（无 ticket）→ needPassword 为真且无 ticket 时展示密码框 →
 * 校验成功后写入 ticket → 带 X-View-Ticket 重新请求 → 返回完整内容。
 */
export function nextViewStep(state: ViewFlowState): ViewStep {
  if (state.loading) {
    return 'wait'
  }
  if (state.error) {
    return 'show-error'
  }
  if (!state.data) {
    return state.hasTicket ? 'request-with-ticket' : 'request'
  }
  if (state.data.needPassword) {
    // 已带 ticket 仍是 needPassword：说明 ticket 已失效（30 分钟），需要重新校验
    return state.hasTicket ? 'request-with-ticket' : 'ask-password'
  }
  return 'show-content'
}

/** 由请求结果推导页面阶段（视图层直接用这个渲染） */
export function resolveViewStage(input: {
  loading: boolean
  error: string | null
  data: ViewPageVO | null
}): ViewStage {
  if (input.loading) {
    return 'loading'
  }
  if (input.error) {
    return 'error'
  }
  if (!input.data) {
    return 'loading'
  }
  return input.data.needPassword ? 'need-password' : 'ready'
}

/* ------------------------------ 缩放换算 ------------------------------ */

export interface ViewSize {
  width: number
  height: number
}

export interface FitScaleOptions {
  /** 最小缩放比例（默认 0.05） */
  min?: number
  /** 最大缩放比例（默认 1，只缩小不放大） */
  max?: number
}

/**
 * 等比缩放比例：取宽高两个方向比例的较小值，保证画布完整可见。
 * 画布尺寸非法时返回 1；视口尚未测量（宽或高为 0）时返回 max。
 */
export function computeFitScale(
  canvas: ViewSize,
  viewport: ViewSize,
  options: FitScaleOptions = {},
): number {
  const min = options.min ?? 0.05
  const max = options.max ?? 1
  if (!(canvas.width > 0) || !(canvas.height > 0)) {
    return 1
  }
  if (!(viewport.width > 0) || !(viewport.height > 0)) {
    return max
  }
  const scale = Math.min(viewport.width / canvas.width, viewport.height / canvas.height)
  if (!Number.isFinite(scale) || scale <= 0) {
    return min
  }
  return Math.min(max, Math.max(min, scale))
}

/* ------------------------------ 错误文案 ------------------------------ */

/**
 * 查看端错误文案：404 统一为契约要求的口径「分享链接不存在或已失效」。
 */
export function formatViewError(
  status?: number,
  message?: string | null,
): string {
  const serverMessage = String(message ?? '').trim()
  switch (status) {
    case 404:
      return '分享链接不存在或已失效'
    case 403:
      return '分享链接已停用，无法访问'
    case 401:
      return '访问凭证已失效，请重新验证密码'
    case 400:
      return serverMessage || '请求参数有误'
    default:
      return serverMessage || '页面加载失败，请稍后重试'
  }
}

/* ------------------------------ 其他工具 ------------------------------ */

/** 剪贴板写入的最长等待时间（部分浏览器在无手势/被策略拦截时 Promise 会一直挂起） */
const CLIPBOARD_TIMEOUT_MS = 800

/**
 * 复制文本到剪贴板：
 * 优先 navigator.clipboard，超时或失败时回退 textarea + execCommand；
 * 返回是否复制成功，调用方据此提示成功/失败。
 */
export async function copyText(text: string): Promise<boolean> {
  const value = String(text ?? '')
  if (!value) {
    return false
  }
  if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
    try {
      await Promise.race([
        navigator.clipboard.writeText(value),
        new Promise<never>((_, reject) => {
          setTimeout(() => reject(new Error('clipboard timeout')), CLIPBOARD_TIMEOUT_MS)
        }),
      ])
      return true
    } catch {
      // 继续走 textarea 回退
    }
  }
  if (typeof document === 'undefined') {
    return false
  }
  try {
    const textarea = document.createElement('textarea')
    textarea.value = value
    textarea.setAttribute('readonly', 'readonly')
    textarea.style.position = 'fixed'
    textarea.style.top = '-1000px'
    textarea.style.opacity = '0'
    document.body.appendChild(textarea)
    textarea.select()
    const ok = document.execCommand('copy')
    document.body.removeChild(textarea)
    return ok
  } catch {
    return false
  }
}
