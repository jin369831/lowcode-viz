import { ref, type Ref } from 'vue'
import { datasetOptions as fetchDatasetOptions, getDataset, previewSavedDataset } from '@/api/dataset'
import type {
  DatasetField,
  DatasetOption,
  DatasetPreviewColumn,
  PageComponent,
} from '@/types/api'

/**
 * 设计器的数据集数据缓存：
 * - 下拉选项；
 * - 每个数据集的字段（属性面板的维度 / 指标下拉）；
 * - 每个数据集的预览行 / 列（画布渲染用）。
 *
 * 全部按数据集 id 缓存，失败时回退为空数组，不阻塞设计器编辑。
 */
export interface DesignerDatasetStore {
  options: Ref<DatasetOption[]>
  /** datasetId -> 字段列表 */
  fields: Ref<Record<number, DatasetField[]>>
  /** datasetId -> 预览行 */
  rows: Ref<Record<number, Record<string, unknown>[]>>
  /** datasetId -> 预览列 */
  columns: Ref<Record<number, DatasetPreviewColumn[]>>
  /** 加载数据集下拉选项 */
  loadOptions: () => Promise<void>
  /** 确保某数据集的字段与预览数据已加载（已缓存则跳过） */
  ensure: (datasetId: number, force?: boolean) => Promise<void>
  /** 确保当前所有组件绑定的数据集都已加载 */
  ensureForComponents: (components: readonly PageComponent[]) => Promise<void>
  /** 强制刷新预览数据（数据集参数变化后使用） */
  refresh: (datasetId: number) => Promise<void>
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
  const rows = ref<Record<number, Record<string, unknown>[]>>({})
  const columns = ref<Record<number, DatasetPreviewColumn[]>>({})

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

  async function loadRows(datasetId: number, force = false): Promise<void> {
    if (!force && rows.value[datasetId]) {
      return
    }
    if (force) {
      delete rows.value[datasetId]
      delete columns.value[datasetId]
    }
    try {
      const preview = await previewSavedDataset(datasetId, { params: {} })
      rows.value[datasetId] = preview.rows
      columns.value[datasetId] = preview.columns
    } catch {
      // 数据加载失败时组件显示「暂无数据」，不阻塞整页编辑
      rows.value[datasetId] = []
      columns.value[datasetId] = []
    }
  }

  async function ensure(datasetId: number, force = false): Promise<void> {
    await loadFields(datasetId)
    await loadRows(datasetId, force)
  }

  async function ensureForComponents(components: readonly PageComponent[]): Promise<void> {
    const ids = new Set<number>()
    for (const component of components) {
      const datasetId = componentDatasetId(component)
      if (datasetId !== null) {
        ids.add(datasetId)
      }
    }
    for (const datasetId of ids) {
      await ensure(datasetId)
    }
  }

  async function refresh(datasetId: number): Promise<void> {
    await loadRows(datasetId, true)
  }

  function fieldsFor(datasetId: number | null | undefined): DatasetField[] {
    if (typeof datasetId !== 'number' || datasetId <= 0) {
      return []
    }
    return fields.value[datasetId] ?? []
  }

  function rowsFor(component: PageComponent): Record<string, unknown>[] | undefined {
    const datasetId = componentDatasetId(component)
    return datasetId === null ? undefined : rows.value[datasetId]
  }

  function columnsFor(component: PageComponent): DatasetPreviewColumn[] {
    const datasetId = componentDatasetId(component)
    return datasetId === null ? [] : (columns.value[datasetId] ?? [])
  }

  return {
    options,
    fields,
    rows,
    columns,
    loadOptions,
    ensure,
    ensureForComponents,
    refresh,
    fieldsFor,
    rowsFor,
    columnsFor,
  }
}
