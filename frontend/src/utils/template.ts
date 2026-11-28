import type {
  CanvasConfig,
  PageComponent,
  TemplateMetaPayload,
  TemplateSnapshot,
  TemplateType,
  TemplateVO,
  UnresolvedBinding,
} from '@/types/api'

/**
 * 模板市场纯函数（P1）：标签解析、类型过滤、卡片预览裁剪、未绑定摘要、
 * 收藏乐观更新、未绑定信息在 sessionStorage 中的存取。
 * 全部为纯函数 / 显式依赖注入，便于在 node 环境单测（不依赖 DOM）。
 */

/** 标签数量上限（契约：最多 5 个） */
export const MAX_TEMPLATE_TAGS = 5

/** 市场卡片预览缩放比例（1920×1080 画布按 0.15 缩放为 288×162） */
export const CARD_PREVIEW_SCALE = 0.15

/** 详情抽屉预览缩放比例（0.4） */
export const DETAIL_PREVIEW_SCALE = 0.4

/** 卡片最多渲染的组件数，其余用「+N」表示 */
export const CARD_MAX_COMPONENTS = 3

/** 模板快照结构版本（与后端一致） */
export const TEMPLATE_SCHEMA_VERSION = 1

/** 可注入的最小存储接口（sessionStorage / 内存实现均可） */
export interface TemplateStorage {
  getItem(key: string): string | null
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

/**
 * 解析标签字符串：支持英文逗号、中文逗号、顿号、换行与分号分隔。
 * 去空白、去空项、去重（保持首次出现顺序）、截断到 max 个。
 */
export function splitTags(input: string | null | undefined, max = MAX_TEMPLATE_TAGS): string[] {
  if (!input) {
    return []
  }
  const parts = input
    .split(/[,，、;\n\r]+/)
    .map((item) => item.trim())
    .filter((item) => item.length > 0)
  const result: string[] = []
  for (const part of parts) {
    if (!result.includes(part)) {
      result.push(part)
    }
    if (result.length >= max) {
      break
    }
  }
  return result
}

/** 标签数组 → 后端存储格式（英文逗号连接，去重、截断） */
export function joinTags(tags: readonly string[] | null | undefined, max = MAX_TEMPLATE_TAGS): string {
  if (!tags || tags.length === 0) {
    return ''
  }
  return splitTags(tags.join(','), max).join(',')
}

/** 按类型过滤（ALL / 空串表示不过滤） */
export function filterByType<T extends { type: string }>(
  templates: readonly T[],
  type: string,
): T[] {
  if (!type || type === 'ALL') {
    return [...templates]
  }
  return templates.filter((item) => item.type === type)
}

/**
 * 卡片预览组件裁剪：按 zIndex 升序取前 max 个，返回被隐藏的组件数量。
 * 不修改入参。
 */
export function previewComponents(
  components: readonly PageComponent[],
  max = CARD_MAX_COMPONENTS,
): { components: PageComponent[]; hidden: number } {
  const sorted = [...components].sort((a, b) => a.zIndex - b.zIndex)
  const limit = Math.max(0, max)
  return {
    components: sorted.slice(0, limit),
    hidden: Math.max(0, sorted.length - limit),
  }
}

/** 未绑定数据集名称摘要：「区域销售额、门店销售额」或「区域销售额 等 3 个数据集」 */
export function summarizeBindings(bindings: readonly UnresolvedBinding[], limit = 3): string {
  const names: string[] = []
  for (const binding of bindings) {
    const name = binding.datasetName?.trim() || binding.reason?.trim() || '未知数据集'
    if (!names.includes(name)) {
      names.push(name)
    }
  }
  if (names.length === 0) {
    return ''
  }
  if (names.length <= limit) {
    return names.join('、')
  }
  return `${names.slice(0, limit).join('、')} 等 ${names.length} 个数据集`
}

/** 未绑定提示文案：「有 2 个组件未匹配到数据集（区域销售额），请重新绑定」 */
export function unresolvedBannerText(bindings: readonly UnresolvedBinding[]): string {
  if (bindings.length === 0) {
    return ''
  }
  const summary = summarizeBindings(bindings)
  return summary
    ? `有 ${bindings.length} 个组件未匹配到数据集（${summary}），请重新绑定`
    : `有 ${bindings.length} 个组件未匹配到数据集，请重新绑定`
}

/** 收藏状态乐观更新：返回带新 favorite 的副本（不修改入参） */
export function favoriteToggled<T extends { favorite: boolean }>(template: T, favorite: boolean): T {
  return { ...template, favorite }
}

/** 模板类型中文名 */
export function templateTypeLabel(type: TemplateType | string): string {
  if (type === 'PAGE') {
    return '整页模板'
  }
  if (type === 'COMPONENT') {
    return '组件模板'
  }
  return '模板'
}

/** 模板元信息修改请求体：空字符串归为 null，标签统一格式化 */
export function buildMetaPayload(input: {
  name?: string
  categoryId?: number | null
  description?: string
  tags?: readonly string[]
  status?: number
}): TemplateMetaPayload {
  const payload: TemplateMetaPayload = {}
  if (typeof input.name === 'string') {
    payload.name = input.name.trim()
  }
  if (input.categoryId !== undefined) {
    payload.categoryId = input.categoryId ?? null
  }
  if (typeof input.description === 'string') {
    const description = input.description.trim()
    payload.description = description ? description : null
  }
  if (input.tags !== undefined) {
    const tags = joinTags(input.tags)
    payload.tags = tags ? tags : null
  }
  if (input.status !== undefined) {
    payload.status = input.status
  }
  return payload
}

/** 构造模板快照：深拷贝组件，剔除组件 id（与契约保持一致） */
export function buildTemplateSnapshot(
  page: { name: string; description?: string | null; canvas: CanvasConfig },
  components: readonly PageComponent[],
): TemplateSnapshot {
  return {
    schemaVersion: TEMPLATE_SCHEMA_VERSION,
    page: {
      name: page.name,
      description: page.description ?? null,
      canvas: { ...page.canvas },
    },
    components: components.map((component) => ({
      uid: component.uid,
      compType: component.compType,
      name: component.name,
      x: component.x,
      y: component.y,
      w: component.w,
      h: component.h,
      zIndex: component.zIndex,
      props: { ...component.props },
      data: component.data
        ? {
            ...component.data,
            metrics: component.data.metrics.map((metric) => ({ ...metric })),
          }
        : null,
    })),
  }
}

/**
 * 过滤仍然缺失数据集的未绑定项：
 * 组件已删除或已重新绑定 datasetId 的条目不再提示。
 */
export function remainingBindings(
  bindings: readonly UnresolvedBinding[],
  components: readonly PageComponent[],
): UnresolvedBinding[] {
  const map = new Map(components.map((component) => [component.uid, component]))
  return bindings.filter((binding) => {
    const component = map.get(binding.uid)
    return Boolean(component) && !component?.data?.datasetId
  })
}

/**
 * 从组件状态推断「待重新绑定」的组件：
 * `data` 已存在但没有 `datasetId`，说明模板实例化时数据集丢失；
 * `data` 为 null 的组件是尚未配置数据的新组件，不应提示。
 */
export function pendingRebindBindings(
  components: readonly PageComponent[],
): UnresolvedBinding[] {
  return components
    .filter((component) => component.data && !component.data.datasetId)
    .map((component) => ({
      uid: component.uid,
      compType: component.compType,
      datasetName: '未匹配数据集',
      reason: '数据集已被删除或未授权，请重新绑定',
    }))
}

/** sessionStorage 键：按页面 id 隔离，避免多个页面互相污染 */
export function unresolvedStorageKey(pageId: number): string {
  return `lowcode_unresolved_bindings_${pageId}`
}

/** 读取页面未绑定信息（解析失败返回空数组） */
export function readUnresolvedBindings(
  pageId: number,
  storage: TemplateStorage | undefined = globalThis.sessionStorage,
): UnresolvedBinding[] {
  if (!storage) {
    return []
  }
  try {
    const raw = storage.getItem(unresolvedStorageKey(pageId))
    if (!raw) {
      return []
    }
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) {
      return []
    }
    return parsed
      .filter((item): item is UnresolvedBinding => {
        return (
          typeof item === 'object' &&
          item !== null &&
          typeof (item as UnresolvedBinding).uid === 'string' &&
          (item as UnresolvedBinding).uid.length > 0
        )
      })
      .map((item) => ({
        uid: item.uid,
        compType: item.compType || 'BAR',
        datasetName: item.datasetName || '',
        reason: item.reason || '',
      }))
  } catch {
    return []
  }
}

/** 写入页面未绑定信息；空数组视为清除 */
export function saveUnresolvedBindings(
  pageId: number,
  bindings: readonly UnresolvedBinding[],
  storage: TemplateStorage | undefined = globalThis.sessionStorage,
): void {
  if (!storage) {
    return
  }
  try {
    if (bindings.length === 0) {
      storage.removeItem(unresolvedStorageKey(pageId))
      return
    }
    storage.setItem(unresolvedStorageKey(pageId), JSON.stringify(bindings))
  } catch {
    // 隐私模式等场景下写入失败不影响主流程
  }
}

/** 清除页面的未绑定信息 */
export function clearUnresolvedBindings(
  pageId: number,
  storage: TemplateStorage | undefined = globalThis.sessionStorage,
): void {
  if (!storage) {
    return
  }
  try {
    storage.removeItem(unresolvedStorageKey(pageId))
  } catch {
    // 同上，忽略存储异常
  }
}

/** 是否处于「从模板新建」模式（/template?pick=1） */
export function isPickMode(query: Record<string, unknown>): boolean {
  const pick = query.pick
  if (Array.isArray(pick)) {
    return pick[0] === '1' || pick[0] === 1
  }
  return pick === '1' || pick === 1
}

/** 页面名称校验（用于「使用此模板」弹窗）：必填、≤64 */
export function validatePageName(name: string): string | null {
  const value = name.trim()
  if (!value) {
    return '请输入页面名称'
  }
  if (value.length > 64) {
    return '页面名称不能超过 64 个字符'
  }
  return null
}

/** 模板名称校验：必填、≤64 */
export function validateTemplateName(name: string): string | null {
  const value = name.trim()
  if (!value) {
    return '请输入模板名称'
  }
  if (value.length > 64) {
    return '模板名称不能超过 64 个字符'
  }
  return null
}

/** 模板描述校验：≤255 */
export function validateTemplateDescription(description: string): string | null {
  if (description.trim().length > 255) {
    return '模板描述不能超过 255 个字符'
  }
  return null
}

/** 是否为内置模板（不可编辑 / 删除） */
export function isBuiltinTemplate(template: Pick<TemplateVO, 'builtin'>): boolean {
  return Boolean(template.builtin)
}
