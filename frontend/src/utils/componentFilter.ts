import { COMPONENT_FILTER_OPS } from '@/types/api'
import type { ComponentFilter, ComponentFilterOp, PageComponent } from '@/types/api'

/**
 * P1 组件级数据过滤的纯函数（契约 §1、§3）：
 * - filtersSignature：生成稳定的取数缓存签名；
 * - summarizeComponentFilters：属性面板的摘要文案；
 * - validateComponentFilter：单条条件的必填 / 长度 / IN 数量校验；
 * - buildComponentFilters：保存与取数前清洗草稿数据。
 */

/** 单个组件最多 10 条过滤条件 */
export const MAX_COMPONENT_FILTERS = 10
/** 字段名最大长度 */
export const MAX_FILTER_FIELD_LENGTH = 64
/** 过滤值最大长度 */
export const MAX_FILTER_VALUE_LENGTH = 200
/** IN 条件最多 20 个值（英文逗号分隔） */
export const MAX_IN_VALUES = 20

const OP_VALUES: ReadonlySet<string> = new Set(COMPONENT_FILTER_OPS.map((item) => item.value))

/** 该操作符是否需要填写值（IS_NULL / NOT_NULL 不需要） */
export function isValueLessOp(op: string): boolean {
  return op === 'IS_NULL' || op === 'NOT_NULL'
}

/** 操作符是否合法 */
export function isComponentFilterOp(op: string): op is ComponentFilterOp {
  return OP_VALUES.has(op)
}

/** 操作符的中文 label（未知操作符回退原值） */
export function componentFilterOpLabel(op: string): string {
  return COMPONENT_FILTER_OPS.find((item) => item.value === op)?.label ?? op
}

/** 清洗单条过滤条件：trim 字段与值，无值操作符的值统一为空串 */
export function normalizeComponentFilter(filter: ComponentFilter): ComponentFilter {
  const field = String(filter.field ?? '').trim()
  const op = isComponentFilterOp(filter.op) ? filter.op : 'EQ'
  const value = isValueLessOp(op) ? '' : String(filter.value ?? '').trim()
  return { field, op, value }
}

/**
 * 清洗过滤条件列表（保存 / 取数前调用）：
 * 丢掉字段为空的未填写行，最多保留 10 条。
 */
export function buildComponentFilters(
  filters: readonly ComponentFilter[] | null | undefined,
): ComponentFilter[] {
  if (!Array.isArray(filters)) {
    return []
  }
  return filters
    .map(normalizeComponentFilter)
    .filter((filter) => filter.field.length > 0)
    .slice(0, MAX_COMPONENT_FILTERS)
}

/**
 * 稳定签名：按顺序拼接 `field|op|value`，用于取数缓存键。
 * 空条件返回空串（等价于不过滤）。
 */
export function filtersSignature(filters: readonly ComponentFilter[] | null | undefined): string {
  const list = buildComponentFilters(filters)
  if (list.length === 0) {
    return ''
  }
  return list.map((filter) => `${filter.field}|${filter.op}|${filter.value}`).join('&')
}

/** 取数缓存键：datasetId + '|' + 过滤签名（同数据集不同过滤条件互不覆盖） */
export function previewCacheKey(
  datasetId: number,
  filters?: readonly ComponentFilter[] | null,
): string {
  return `${datasetId}|${filtersSignature(filters)}`
}

/** 属性面板摘要：`2 个条件`，无条件返回空串 */
export function summarizeComponentFilters(
  filters: readonly ComponentFilter[] | null | undefined,
): string {
  const count = buildComponentFilters(filters).length
  return count > 0 ? `${count} 个条件` : ''
}

/** IN 条件解析（英文逗号分隔，忽略空项） */
export function parseInValues(value: string): string[] {
  return String(value ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter((item) => item.length > 0)
}

/**
 * 校验单条条件，返回错误文案；通过返回 null。
 * 与后端契约保持一致：field 非空、op 合法、value 必填（无值操作符除外）、
 * value ≤200、field ≤64、IN 最多 20 个值。
 */
export function validateComponentFilter(filter: ComponentFilter): string | null {
  const field = String(filter.field ?? '').trim()
  if (!field) {
    return '请选择过滤字段'
  }
  if (field.length > MAX_FILTER_FIELD_LENGTH) {
    return `过滤字段不能超过 ${MAX_FILTER_FIELD_LENGTH} 个字符`
  }
  if (!isComponentFilterOp(filter.op)) {
    return '过滤操作符不合法'
  }
  if (isValueLessOp(filter.op)) {
    return null
  }
  const value = String(filter.value ?? '').trim()
  if (!value) {
    return '请填写过滤值'
  }
  if (value.length > MAX_FILTER_VALUE_LENGTH) {
    return `过滤值不能超过 ${MAX_FILTER_VALUE_LENGTH} 个字符`
  }
  if (filter.op === 'IN' && parseInValues(value).length > MAX_IN_VALUES) {
    return `IN 条件的值最多 ${MAX_IN_VALUES} 个`
  }
  return null
}

/**
 * 只读渲染取数请求：数据集 + 组件过滤条件（按条件签名去重）。
 * 登录态（预览 / 大屏 / 版本快照）使用。
 */
export interface ComponentPreviewRequest {
  datasetId: number
  filters?: ComponentFilter[]
}

/** 从组件列表收集登录态取数请求（同数据集同条件只请求一次） */
export function buildComponentPreviewRequests(
  components: readonly PageComponent[] | null | undefined,
): ComponentPreviewRequest[] {
  const requests = new Map<string, ComponentPreviewRequest>()
  for (const component of components ?? []) {
    const datasetId = component.data?.datasetId
    if (!(typeof datasetId === 'number' && datasetId > 0)) {
      continue
    }
    const filters = buildComponentFilters(component.data?.filters)
    const key = previewCacheKey(datasetId, filters)
    if (!requests.has(key)) {
      requests.set(key, filters.length > 0 ? { datasetId, filters } : { datasetId })
    }
  }
  return [...requests.values()]
}

/** 公开查看端取数请求：按组件 uid 让服务端读取快照中的过滤条件 */
export interface ViewPreviewRequest {
  datasetId: number
  componentUid: string
}

/** 从组件列表收集公开查看端取数请求（同一组件只请求一次） */
export function buildViewPreviewRequests(
  components: readonly PageComponent[] | null | undefined,
): ViewPreviewRequest[] {
  const requests = new Map<string, ViewPreviewRequest>()
  for (const component of components ?? []) {
    const datasetId = component.data?.datasetId
    const uid = String(component.uid ?? '').trim()
    if (!(typeof datasetId === 'number' && datasetId > 0) || !uid) {
      continue
    }
    const key = `${datasetId}|uid:${uid}`
    if (!requests.has(key)) {
      requests.set(key, { datasetId, componentUid: uid })
    }
  }
  return [...requests.values()]
}

/** 校验整组条件，返回第一条错误（含下标）；全部通过返回 null */
export function findInvalidComponentFilter(
  filters: readonly ComponentFilter[] | null | undefined,
): { index: number; message: string } | null {
  if (!Array.isArray(filters)) {
    return null
  }
  for (let index = 0; index < filters.length; index += 1) {
    const message = validateComponentFilter(filters[index])
    if (message) {
      return { index, message }
    }
  }
  return null
}
