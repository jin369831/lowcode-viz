import { ref } from 'vue'
import type { Ref } from 'vue'
import { previewSavedDataset } from '@/api/dataset'
import { previewCacheKey } from '@/utils/componentFilter'
import type {
  ComponentFilter,
  DatasetPreview,
  DatasetPreviewColumn,
} from '@/types/api'

/**
 * 只读渲染（预览页 / 大屏 / 版本快照 / 公开查看端）共用的数据集取数逻辑：
 * 按「数据集 + 过滤条件签名」调预览接口并缓存，供 PageRenderer 按组件取用。
 *
 * P1 组件过滤：同一数据集下不同过滤条件的组件各自请求、各自缓存，
 * 缓存键 = `${datasetId}|${filtersSignature(filters)}`，互不覆盖。
 * 公开查看端按组件取数时，缓存键使用组件 uid（由调用方传入 componentUid）。
 */

/** 一次取数请求：数据集 + 组件过滤条件（公开查看端改用 componentUid） */
export interface DatasetPreviewRequest {
  datasetId: number
  /** 组件级过滤条件（登录态预览使用） */
  filters?: ComponentFilter[]
  /** 公开查看端按组件取数时传组件 uid（此时忽略 filters） */
  componentUid?: string
}

/** 单次取数实现（可替换为公开查看端的按组件取数） */
export type DatasetPreviewLoader = (
  request: DatasetPreviewRequest,
) => Promise<DatasetPreview | null>

/** 缓存键：公开查看端按组件 uid，登录态按数据集 + 过滤签名 */
export function datasetRequestKey(request: DatasetPreviewRequest): string {
  if (request.componentUid && request.componentUid.trim()) {
    return `${request.datasetId}|uid:${request.componentUid.trim()}`
  }
  return previewCacheKey(request.datasetId, request.filters)
}

/** 默认取数：走后端已保存数据集预览（需要登录态），带组件过滤条件 */
export const defaultPreviewLoader: DatasetPreviewLoader = async ({ datasetId, filters }) => {
  try {
    const componentFilters = filters && filters.length > 0 ? filters : undefined
    return await previewSavedDataset(datasetId, { params: {}, componentFilters })
  } catch {
    // 单个数据集失败不应影响整页渲染，返回 null 让组件显示占位
    return null
  }
}

export interface DatasetPreviewResult {
  /** 缓存键 -> 行数据 */
  rows: Ref<Record<string, Record<string, unknown>[]>>
  /** 缓存键 -> 列定义（表格组件用） */
  columns: Ref<Record<string, DatasetPreviewColumn[]>>
  /** 是否有取数请求进行中 */
  loading: Ref<boolean>
  /** 按需加载（已加载过的跳过；force 强制刷新）；数字参数等价于不带过滤 */
  load: (
    requests: readonly (number | DatasetPreviewRequest)[],
    options?: { force?: boolean },
  ) => Promise<void>
}

function normalizeRequest(item: number | DatasetPreviewRequest): DatasetPreviewRequest {
  return typeof item === 'number' ? { datasetId: item } : item
}

export function useDatasetPreview(
  loader: DatasetPreviewLoader = defaultPreviewLoader,
): DatasetPreviewResult {
  const rows = ref<Record<string, Record<string, unknown>[]>>({})
  const columns = ref<Record<string, DatasetPreviewColumn[]>>({})
  const loading = ref(false)

  async function load(
    requests: readonly (number | DatasetPreviewRequest)[],
    options: { force?: boolean } = {},
  ): Promise<void> {
    const force = options.force === true
    const pending = new Map<string, DatasetPreviewRequest>()
    for (const item of requests) {
      const request = normalizeRequest(item)
      if (!(request.datasetId > 0)) {
        continue
      }
      const key = datasetRequestKey(request)
      if (!force && rows.value[key] !== undefined) {
        continue
      }
      pending.set(key, request)
    }
    if (pending.size === 0) {
      return
    }
    loading.value = true
    try {
      await Promise.all(
        [...pending.entries()].map(async ([key, request]) => {
          const preview = await loader(request)
          const nextRows = preview?.rows ?? []
          const nextColumns = preview?.columns ?? []
          rows.value = { ...rows.value, [key]: nextRows }
          columns.value = { ...columns.value, [key]: nextColumns }
        }),
      )
    } finally {
      loading.value = false
    }
  }

  return { rows, columns, loading, load }
}
