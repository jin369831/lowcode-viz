import { ref, type Ref } from 'vue'
import { datasetOptions as fetchDatasetOptions, getDataset, previewSavedDataset } from '@/api/dataset'
import { buildComponentFilters, previewCacheKey } from '@/utils/componentFilter'
import type {
  ComponentFilter,
  DatasetField,
  DatasetOption,
  DatasetPreviewColumn,
  PageComponent,
} from '@/types/api'

/**
 * 设计器的数据集数据缓存：
 * - 下拉选项；
 * - 每个数据集的字段（属性面板的维度 / 指标下拉）；
 * - 预览行 / 列（画布渲染用），按「数据集 + 组件过滤签名」缓存：
 *   同一数据集上两个组件配置不同过滤条件时互不覆盖（P1 组件过滤）。
 *
 * 字段只与数据集有关；行数据失败时回退为空数组，不阻塞设计器编辑。
 */
export interface DesignerDatasetStore {
  options: Ref<DatasetOption[]>
  /** datasetId -> 字段列表 */
  fields: Ref<Record<number, DatasetField[]>>
  /** 取数缓存键（`datasetId|过滤签名`）-> 预览行 */
  rows: Ref<Record<string, Record<string, unknown>[]>>
  /** 取数缓存键 -> 预览列 */
  columns: Ref<Record<string, DatasetPreviewColumn[]>>
  /** 加载数据集下拉选项 */
  loadOptions: () => Promise<void>
  /** 确保某数据集的字段与无过滤预览数据已加载（已缓存则跳过） */
  ensure: (datasetId: number, force?: boolean) => Promise<void>
  /** 确保单个组件的字段与带过滤的预览数据已加载 */
  ensureComponent: (component: PageComponent, force?: boolean) => Promise<void>
  /** 确保当前所有组件绑定的数据集都已加载 */
  ensureForComponents: (components: readonly PageComponent[]) => Promise<void>
  /** 强制刷新预览数据（可带组件过滤条件） */
  refresh: (datasetId: number, filters?: readonly ComponentFilter[]) => Promise<void>
  fieldsFor: (datasetId: number | null | undefined) => DatasetField[]
  rowsFor: (component: PageComponent) => Record<string, unknown>[] | undefined
  columnsFor: (component: PageComponent) => DatasetPreviewColumn[]
}

/** 读取组件绑定的数据集 id（未绑定返回 null） */
function componentDatasetId(component: PageComponent): number | null {
  const datasetId = component.data?.datasetId
  return typeof datasetId === 'number' && datasetId > 0 ? datasetId : null
}

export function useDesignerDataset(): DesignerDatasetStore {
  const options = ref<DatasetOption[]>([])
  const fields = ref<Record<number, DatasetField[]>>({})
  const rows = ref<Record<string, Record<string, unknown>[]>>({})
  const columns = ref<Record<string, DatasetPreviewColumn[]>>({})

  async function loadOptions(): Promise<void> {
    try {
      options.value = await fetchDatasetOptions()
    } catch {
      // 选项加载失败不影响设计器基本编辑，错误提示由拦截器统一处理
    }
  }

  async function loadFields(datasetId: number): Promise<void> {
    if (fields.value[datasetId]) {
      return
    }
    try {
      const detail = await getDataset(datasetId)
      fields.value[datasetId] = detail.fields
    } catch {
      fields.value[datasetId] = []
    }
  }

  async function loadRows(
    datasetId: number,
    filters?: readonly ComponentFilter[],
    force = false,
  ): Promise<void> {
    const cleaned = buildComponentFilters(filters)
    const key = previewCacheKey(datasetId, cleaned)
    if (!force && rows.value[key]) {
      return
    }
    if (force) {
      delete rows.value[key]
      delete columns.value[key]
    }
    try {
      const preview = await previewSavedDataset(datasetId, {
        params: {},
        componentFilters: cleaned.length > 0 ? cleaned : undefined,
      })
      rows.value[key] = preview.rows
      columns.value[key] = preview.columns
    } catch {
      // 数据加载失败时组件显示「暂无数据」，不阻塞整页编辑
      rows.value[key] = []
      columns.value[key] = []
    }
  }

  async function ensure(datasetId: number, force = false): Promise<void> {
    await loadFields(datasetId)
    await loadRows(datasetId, undefined, force)
  }

  async function ensureComponent(component: PageComponent, force = false): Promise<void> {
    const datasetId = componentDatasetId(component)
    if (datasetId === null) {
      return
    }
    await loadFields(datasetId)
    await loadRows(datasetId, component.data?.filters, force)
  }

  async function ensureForComponents(components: readonly PageComponent[]): Promise<void> {
    const seen = new Set<string>()
    for (const component of components) {
      const datasetId = componentDatasetId(component)
      if (datasetId === null) {
        continue
      }
      const key = previewCacheKey(datasetId, component.data?.filters)
      if (seen.has(key)) {
        continue
      }
      seen.add(key)
      await ensureComponent(component)
    }
  }

  async function refresh(
    datasetId: number,
    filters?: readonly ComponentFilter[],
  ): Promise<void> {
    await loadRows(datasetId, filters, true)
  }

  function fieldsFor(datasetId: number | null | undefined): DatasetField[] {
    if (typeof datasetId !== 'number' || datasetId <= 0) {
      return []
    }
    return fields.value[datasetId] ?? []
  }

  function rowsFor(component: PageComponent): Record<string, unknown>[] | undefined {
    const datasetId = componentDatasetId(component)
    if (datasetId === null) {
      return undefined
    }
    return rows.value[previewCacheKey(datasetId, component.data?.filters)]
  }

  function columnsFor(component: PageComponent): DatasetPreviewColumn[] {
    const datasetId = componentDatasetId(component)
    if (datasetId === null) {
      return []
    }
    return columns.value[previewCacheKey(datasetId, component.data?.filters)] ?? []
  }

  return {
    options,
    fields,
    rows,
    columns,
    loadOptions,
    ensure,
    ensureComponent,
    ensureForComponents,
    refresh,
    fieldsFor,
    rowsFor,
    columnsFor,
  }
}
