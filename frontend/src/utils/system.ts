import type {
  DictTagType,
  MenuNodeVO,
  PageResult,
} from '@/types/api'

/**
 * 系统管理（P0 五期）相关的纯函数：
 * 日志时间范围格式化、字典 tagType 映射、菜单树选中收集等。
 *
 * 全部为无副作用的纯函数，便于在 node 环境的 vitest 中直接断言。
 */

/* ------------------------------ 时间范围 ------------------------------ */

/** el-date-picker 的 range 值：字符串（value-format）或 Date，可能为空 */
export type TimeRangeValue =
  | readonly (string | Date)[]
  | null
  | undefined

const DATE_TIME_PATTERN = /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/

function pad2(value: number): string {
  return value < 10 ? `0${value}` : String(value)
}

/** Date → 本地时间 yyyy-MM-dd HH:mm:ss（与后端 JacksonConfig 一致） */
export function formatDateTime(value: Date): string {
  return [
    `${value.getFullYear()}-${pad2(value.getMonth() + 1)}-${pad2(value.getDate())}`,
    `${pad2(value.getHours())}:${pad2(value.getMinutes())}:${pad2(value.getSeconds())}`,
  ].join(' ')
}

/** 单个时间值归一化；无法识别时返回空串 */
function toDateTimeText(value: string | Date | null | undefined): string {
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? '' : formatDateTime(value)
  }
  if (typeof value !== 'string') {
    return ''
  }
  const text = value.trim()
  if (!text) {
    return ''
  }
  // 已是 yyyy-MM-dd HH:mm:ss，直接复用
  if (DATE_TIME_PATTERN.test(text)) {
    return text
  }
  // ISO 形式（2026-11-23T20:10:00）转成本地风格
  const parsed = new Date(text)
  if (Number.isNaN(parsed.getTime())) {
    return ''
  }
  return formatDateTime(parsed)
}

/**
 * 日志时间范围格式化：
 * 把日期选择器的值转成后端需要的 beginTime / endTime（yyyy-MM-dd HH:mm:ss）。
 * 缺失或非法的一侧不会出现在结果里，避免向后端传空字符串。
 */
export function formatLogTimeRange(
  range: TimeRangeValue,
): { beginTime?: string; endTime?: string } {
  if (!range || range.length < 2) {
    return {}
  }
  const beginTime = toDateTimeText(range[0])
  const endTime = toDateTimeText(range[1])
  const result: { beginTime?: string; endTime?: string } = {}
  if (beginTime) {
    result.beginTime = beginTime
  }
  if (endTime) {
    result.endTime = endTime
  }
  return result
}

/**
 * 把时间范围合并进查询参数（返回新对象，不修改入参）：
 * 没选时间时不带 beginTime / endTime，让后端按无条件查询处理。
 */
export function withLogTimeRange<
  Q extends { beginTime?: string; endTime?: string },
>(query: Q, range: TimeRangeValue): Q {
  const next = { ...query }
  delete next.beginTime
  delete next.endTime
  return Object.assign(next, formatLogTimeRange(range))
}

/* ------------------------------ tagType 映射 ------------------------------ */

/** el-tag 的 type 取值 */
export type ElTagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

const TAG_TYPES: readonly ElTagType[] = [
  'primary',
  'success',
  'info',
  'warning',
  'danger',
]

/**
 * 字典 tagType → el-tag type：
 * 空值或非法值回落 primary（Element Plus 中 primary 即默认蓝色），保证标签始终可渲染。
 */
export function toElTagType(tagType: DictTagType | string | null | undefined): ElTagType {
  const value = typeof tagType === 'string' ? tagType.trim().toLowerCase() : ''
  if (!value) {
    return 'primary'
  }
  return (TAG_TYPES as readonly string[]).includes(value) ? (value as ElTagType) : 'primary'
}

/* ------------------------------ 菜单树 ------------------------------ */

/**
 * 合并 el-tree 的选中结果：
 * getCheckedKeys() 只包含完全选中的节点，父节点半选时不会出现在其中，
 * 因此保存授权时必须把 getHalfCheckedKeys() 一起提交，否则后端拿不到父菜单。
 */
export function mergeMenuIds(
  checkedIds: readonly number[],
  halfCheckedIds: readonly number[],
): number[] {
  const merged = new Set<number>()
  for (const id of [...checkedIds, ...halfCheckedIds]) {
    if (typeof id === 'number' && Number.isFinite(id)) {
      merged.add(id)
    }
  }
  return [...merged].sort((a, b) => a - b)
}

/** 在菜单树中按 id 查找节点（深度优先） */
export function findMenuNode(
  tree: readonly MenuNodeVO[],
  id: number,
): MenuNodeVO | null {
  for (const node of tree) {
    if (node.id === id) {
      return node
    }
    if (node.children && node.children.length > 0) {
      const found = findMenuNode(node.children, id)
      if (found) {
        return found
      }
    }
  }
  return null
}

/**
 * 收集菜单树中选中节点及其全部祖先 id（纯函数版本，便于单测）：
 * 与 el-tree 的 getCheckedKeys + getHalfCheckedKeys 结果等价，
 * 用于「已知选中集合、需要补齐父节点」的场景。
 */
export function collectMenuIdsFromTree(
  tree: readonly MenuNodeVO[],
  checkedIds: readonly number[],
): number[] {
  const selected = new Set<number>(checkedIds.filter((id) => typeof id === 'number'))
  const result = new Set<number>()

  const walk = (nodes: readonly MenuNodeVO[], ancestors: readonly number[]): void => {
    for (const node of nodes) {
      const path = [...ancestors, node.id]
      const ownSelected = selected.has(node.id)
      const childSelected = collectDescendantIds(node).some((id) => selected.has(id))
      if (ownSelected || childSelected) {
        for (const id of path) {
          result.add(id)
        }
      }
      if (node.children && node.children.length > 0) {
        walk(node.children, path)
      }
    }
  }

  walk(tree, [])
  return [...result].sort((a, b) => a - b)
}

/** 递归收集节点自身的所有后代 id（含按钮节点） */
function collectDescendantIds(node: MenuNodeVO): number[] {
  const ids: number[] = []
  if (!node.children) {
    return ids
  }
  for (const child of node.children) {
    ids.push(child.id, ...collectDescendantIds(child))
  }
  return ids
}

/** 菜单树节点显示文本：按钮节点带 [按钮] 前缀，有权限码时附在括号里 */
export function menuNodeLabel(node: MenuNodeVO): string {
  const type = String(node.type ?? '').toUpperCase()
  const prefix = type === 'BUTTON' ? '[按钮] ' : ''
  const suffix = node.permission ? `（${node.permission}）` : ''
  return `${prefix}${node.name}${suffix}`
}

/** 是否为按钮节点（按钮节点在树里只用于勾选权限，不展示为页面） */
export function isButtonMenu(node: MenuNodeVO): boolean {
  return String(node.type ?? '').toUpperCase() === 'BUTTON'
}

/* ------------------------------ 其他 ------------------------------ */

/**
 * 分页结果取列表：兼容后端 PageResult 的 records 字段
 * 以及契约文档里写过的 list 字段，避免接口字段调整时整页空白。
 */
export function pickPageRecords<T>(
  page: PageResult<T> | { records?: T[]; list?: T[] } | null | undefined,
): T[] {
  if (!page) {
    return []
  }
  if (Array.isArray((page as { records?: T[] }).records)) {
    return (page as { records?: T[] }).records as T[]
  }
  if (Array.isArray((page as { list?: T[] }).list)) {
    return (page as { list?: T[] }).list as T[]
  }
  return []
}

/** 日志状态文案：0 成功 / 1 失败 */
export function formatLogStatus(status: number | null | undefined): string {
  return status === 0 ? '成功' : '失败'
}
