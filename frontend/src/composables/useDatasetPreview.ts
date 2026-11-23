import { ref } from 'vue'
import type { Ref } from 'vue'
import { previewSavedDataset } from '@/api/dataset'
import type { DatasetPreview, DatasetPreviewColumn } from '@/types/api'

/**
 * 只读渲染（大屏预览 / 版本快照 / 公开查看端）共用的数据集取数逻辑：
 * 按数据集 id 调「已保存数据集预览」接口，把行数据与列定义缓存成 map，
 * 供 PageRenderer 按组件的 data.datasetId 取用。
 */

/** 单个数据集的取数实现（可替换为公开查看端的静默取数） */
export type DatasetPreviewLoader = (datasetId: number) => Promise<DatasetPreview | null>

/** 默认取数：走后端已保存数据集预览（需要登录态） */
export const defaultPreviewLoader: DatasetPreviewLoader = async (datasetId) => {
  try {
    return await previewSavedDataset(datasetId, { params: {} })
  } catch {
    // 单个数据集失败不应影响整页渲染，返回 null 让组件显示占位
    return null
  }
}

export interface DatasetPreviewResult {
  /** 数据集 id -> 行数据 */
  rows: Ref<Record<number, Record<string, unknown>[]>>
  /** 数据集 id -> 列定义（表格组件用） */
  columns: Ref<Record<number, DatasetPreviewColumn[]>>
  /** 是否有取数请求进行中 */
  loading: Ref<boolean>
  /** 按需加载（已加载过的跳过；force 强制刷新） */
  load: (ids: readonly number[], options?: { force?: boolean }) => Promise<void>
}

export function useDatasetPreview(loader: DatasetPreviewLoader = defaultPreviewLoader): DatasetPreviewResult {
  const rows = ref<Record<number, Record<string, unknown>[]>>({})
  const columns = ref<Record<number, DatasetPreviewColumn[]>>({})
  const loading = ref(false)

  async function load(
    ids: readonly number[],
    options: { force?: boolean } = {},
  ): Promise<void> {
    const force = options.force === true
    const targets = [...new Set(ids)].filter(
      (id) => typeof id === 'number' && id > 0 && (force || rows.value[id] === undefined),
    )
    if (targets.length === 0) {
      return
    }
    loading.value = true
    try {
      await Promise.all(
        targets.map(async (id) => {
          const preview = await loader(id)
          const nextRows = preview?.rows ?? []
          const nextColumns = preview?.columns ?? []
          rows.value = { ...rows.value, [id]: nextRows }
          columns.value = { ...columns.value, [id]: nextColumns }
        }),
      )
    } finally {
      loading.value = false
    }
  }

  return { rows, columns, loading, load }
}
