/**
 * 数据集相关的纯函数（无副作用，便于单元测试）：
 * - SQL 摘要截断
 * - 参数名校验 / 重名校验
 * - 预览参数默认值回填与必填校验
 * - 由预览结果 columns 生成字段默认值（数据类型推测 number/date/string/boolean）
 * - 数据过滤规则：清洗、摘要、合法性判断
 */
import type {
  DatasetDataType,
  DatasetField,
  DatasetFieldFormat,
  DatasetFieldRole,
  DatasetFilterRule,
  DatasetParam,
  DatasetPreviewColumn,
} from '@/types/api'

/** SQL 摘要默认最大长度（超出部分以省略号结尾） */
export const SQL_SUMMARY_MAX_LENGTH = 80

/** 参数名规则：字母或下划线开头，后接字母/数字/下划线 */
export const PARAM_NAME_PATTERN = /^[A-Za-z_][A-Za-z0-9_]*$/

/** 数据过滤规则上限（契约 §2.1：最多 10 条） */
export const MAX_FILTER_RULES = 10

/** 过滤规则名称最大长度（契约 §2.1） */
export const FILTER_NAME_MAX_LENGTH = 50

/** 过滤规则表达式最大长度（契约 §2.1） */
export const FILTER_EXPRESSION_MAX_LENGTH = 500

/**
 * 生成列表页展示用的单行 SQL 摘要。
 * @param sqlText 原始 SQL（可含换行与多余空白）
 * @param maxLength 最长展示字符数，超出后追加省略号
 */
export function buildSqlSummary(
  sqlText: string,
  maxLength = SQL_SUMMARY_MAX_LENGTH,
): string {
  // 换行与连续空白压缩成单个空格，保证表格中单行展示
  const normalized = sqlText.replace(/\s+/g, ' ').trim()
  if (!normalized) {
    return ''
  }
  if (normalized.length <= maxLength) {
    return normalized
  }
  return `${normalized.slice(0, maxLength)}…`
}

/** 参数名是否合法（自动去除首尾空白） */
export function isValidParamName(name: string): boolean {
  return PARAM_NAME_PATTERN.test(name.trim())
}

/** 找出重复的参数名（忽略空名与首尾空白，返回去重后的重复项） */
export function findDuplicateParamNames(
  params: readonly Pick<DatasetParam, 'paramName'>[],
): string[] {
  const seen = new Set<string>()
  const duplicates = new Set<string>()
  for (const param of params) {
    const name = param.paramName.trim()
    if (!name) {
      continue
    }
    if (seen.has(name)) {
      duplicates.add(name)
    } else {
      seen.add(name)
    }
  }
  return [...duplicates]
}

/**
 * 校验参数列表：非空、命名规则、不重名。
 * @returns 错误提示文案；全部合法返回 null
 */
export function validateDatasetParams(
  params: readonly Pick<DatasetParam, 'paramName'>[],
): string | null {
  for (let index = 0; index < params.length; index += 1) {
    const name = params[index].paramName.trim()
    if (!name) {
      return `第 ${index + 1} 个参数：参数名不能为空`
    }
    if (!isValidParamName(name)) {
      return `参数名「${name}」不合法：只能由字母、数字、下划线组成，且不能以数字开头`
    }
  }

  const duplicates = findDuplicateParamNames(params)
  if (duplicates.length > 0) {
    return `参数名不能重复：${duplicates.join('、')}`
  }
  return null
}

/** 按参数列表生成预览参数的初始值（默认值回填，无默认值为空串） */
export function buildDefaultParamValues(
  params: readonly DatasetParam[],
): Record<string, string> {
  const values: Record<string, string> = {}
  for (const param of params) {
    const name = param.paramName.trim()
    if (!name) {
      continue
    }
    values[name] = param.defaultValue ?? ''
  }
  return values
}

/** 找出必填但未填写的参数名（用于预览前校验） */
export function findMissingRequiredParams(
  params: readonly DatasetParam[],
  values: Readonly<Record<string, string>>,
): string[] {
  const missing: string[] = []
  for (const param of params) {
    if (!param.required) {
      continue
    }
    const name = param.paramName.trim()
    if (!name) {
      continue
    }
    const value = values[name]
    if (value === undefined || String(value).trim() === '') {
      missing.push(name)
    }
  }
  return missing
}

/**
 * 由列的第一个非空值推测数据类型。
 * 用于后端未给出 dataType 时兜底（契约中 columns 一般已带 dataType）。
 */
export function inferDataType(values: readonly unknown[]): DatasetDataType {
  for (const value of values) {
    if (value === null || value === undefined || value === '') {
      continue
    }
    if (typeof value === 'boolean') {
      return 'boolean'
    }
    if (typeof value === 'number') {
      return 'number'
    }
    if (value instanceof Date) {
      return 'date'
    }
    if (typeof value === 'string') {
      const text = value.trim()
      if (/^-?\d+(\.\d+)?$/.test(text)) {
        return 'number'
      }
      if (/^\d{4}-\d{2}-\d{2}([ T]\d{2}:\d{2}(:\d{2})?)?/.test(text)) {
        return 'date'
      }
      return 'string'
    }
    return 'string'
  }
  return 'string'
}

/** 数据类型对应的默认字段角色：数字默认指标，其余默认维度 */
const ROLE_BY_TYPE: Record<DatasetDataType, DatasetFieldRole> = {
  number: 'MEASURE',
  date: 'DIMENSION',
  string: 'DIMENSION',
  boolean: 'DIMENSION',
}

/** 数据类型对应的默认格式化方式 */
const FORMAT_BY_TYPE: Record<DatasetDataType, DatasetFieldFormat | null> = {
  number: 'number',
  date: 'date',
  string: null,
  boolean: null,
}

/** 预览列（允许后端省略 label / dataType，交由前端兜底推测） */
export interface PreviewColumnLike {
  name: string
  label?: string
  dataType?: DatasetDataType
}

/**
 * 由预览结果的 columns 生成字段默认值：
 * 展示名默认同列名，数据类型按 columns 或首个非空值推测，角色/格式化按类型给默认值。
 */
export function buildDefaultFields(
  columns: readonly PreviewColumnLike[],
  rows: readonly Record<string, unknown>[] = [],
): Array<Omit<DatasetField, 'id'>> {
  return columns.map((column, index) => {
    const dataType =
      column.dataType ??
      inferDataType(rows.map((row) => row[column.name]))
    return {
      columnName: column.name,
      columnLabel: column.label?.trim() ? column.label : column.name,
      dataType,
      fieldRole: ROLE_BY_TYPE[dataType],
      format: FORMAT_BY_TYPE[dataType],
      sortNo: index + 1,
    }
  })
}

/**
 * 预览后同步字段列表：保留用户已改过的展示名（以及类型未变时的角色/格式化），
 * 新增列追加默认字段，预览中消失的列被移除，顺序与 columns 一致。
 */
export function syncFieldsFromPreview(
  existing: readonly DatasetField[],
  columns: readonly PreviewColumnLike[],
  rows: readonly Record<string, unknown>[] = [],
): DatasetField[] {
  const existingByName = new Map(existing.map((field) => [field.columnName, field]))
  const defaults = buildDefaultFields(columns, rows)

  return defaults.map((field, index) => {
    const old = existingByName.get(field.columnName)
    const sameType = old?.dataType === field.dataType
    return {
      ...field,
      columnLabel: old?.columnLabel?.trim() ? old.columnLabel : field.columnLabel,
      fieldRole: sameType && old ? old.fieldRole : field.fieldRole,
      format: sameType && old ? old.format : field.format,
      sortNo: index + 1,
    }
  })
}

/** 预览结果单元格展示文本：空值显示 '-'，对象序列化，其余转字符串 */
export function formatPreviewCell(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  if (value instanceof Date) {
    return value.toISOString()
  }
  if (typeof value === 'object') {
    return JSON.stringify(value)
  }
  return String(value)
}

/** 把 DatasetPreviewColumn 转为预览列兜底所需结构（保持顺序） */
export function toPreviewColumns(
  columns: readonly DatasetPreviewColumn[],
): PreviewColumnLike[] {
  return columns.map((column) => ({
    name: column.name,
    label: column.label,
    dataType: column.dataType,
  }))
}

/* ---------------------------- 数据过滤规则 ---------------------------- */

/** 过滤规则是否「有内容」：名称或表达式至少一项非空 */
function hasRuleContent(rule: DatasetFilterRule): boolean {
  return Boolean(rule.name?.trim()) || Boolean(rule.expression?.trim())
}

/**
 * 清洗过滤规则，返回可直接提交给后端的结构：
 * - 去掉名称与表达式都为空的空行；
 * - 名称 / 表达式去首尾空白；
 * - 名称超过 50、表达式超过 500 时截断；
 * - 最多保留 10 条（超出部分丢弃）。
 */
export function buildFilterRules(
  rules: readonly DatasetFilterRule[] | null | undefined,
): DatasetFilterRule[] {
  return (rules ?? [])
    .filter((rule) => hasRuleContent(rule))
    .slice(0, MAX_FILTER_RULES)
    .map((rule) => ({
      name: (rule.name ?? '').trim().slice(0, FILTER_NAME_MAX_LENGTH),
      expression: (rule.expression ?? '')
        .trim()
        .slice(0, FILTER_EXPRESSION_MAX_LENGTH),
      enabled: rule.enabled !== false,
    }))
}

/** 启用的过滤规则条数（列表页标记用） */
export function countEnabledFilters(
  rules: readonly DatasetFilterRule[] | null | undefined,
): number {
  return buildFilterRules(rules).filter((rule) => rule.enabled).length
}

/**
 * 规则摘要文案：
 * - 无规则（或全为空行）→ '未配置过滤'
 * - 有规则 → '2 条过滤' / '2 条过滤（1 条未启用）'
 */
export function summarizeFilters(
  rules: readonly DatasetFilterRule[] | null | undefined,
): string {
  const list = buildFilterRules(rules)
  if (list.length === 0) {
    return '未配置过滤'
  }
  const disabled = list.filter((rule) => !rule.enabled).length
  return disabled > 0
    ? `${list.length} 条过滤（${disabled} 条未启用）`
    : `${list.length} 条过滤`
}

/**
 * 是否存在不合法（填写不完整）的规则：
 * 有内容但名称或表达式为空 → true。
 * 完全空白的行视为未填写，不在此处报错（保存时由 buildFilterRules 丢弃）。
 */
export function hasInvalidRule(
  rules: readonly DatasetFilterRule[] | null | undefined,
): boolean {
  return (rules ?? []).some((rule) => {
    if (!hasRuleContent(rule)) {
      return false
    }
    return !rule.name?.trim() || !rule.expression?.trim()
  })
}

