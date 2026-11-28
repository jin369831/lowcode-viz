import { computed, type ComputedRef } from 'vue'
import { ElMessage } from 'element-plus'
import {
  MAX_PREVIEW_ROWS,
  MIN_COMPONENT_HEIGHT,
  MIN_COMPONENT_WIDTH,
  aggregateValues,
  clampValue,
  readBoolean,
  readNumber,
  readString,
  type CanvasSize,
} from '@/utils/designer'
import type { ComponentFilter, DatasetField, MetricAgg, PageComponent } from '@/types/api'

/**
 * 选中组件的属性读写：
 * - 通用 props（字符串 / 数字 / 布尔）；
 * - 基础几何（x/y/w/h/zIndex）；
 * - 数据绑定（数据集、维度、指标增删改、行数上限）；
 * - 指标卡的聚合预览值。
 */
export interface ComponentEditorDeps {
  /** 当前选中组件（未选中为 undefined） */
  selected: () => PageComponent | undefined
  canvasSize: () => CanvasSize
  /** 记录一次历史 */
  commit: () => void
  /** 确保数据集字段已加载 */
  ensureDataset: (datasetId: number) => Promise<void>
  /** 强制刷新数据集预览数据（可带组件过滤条件） */
  refreshDataset: (datasetId: number, filters?: readonly ComponentFilter[]) => Promise<void>
  /** 读取数据集字段 */
  fieldsFor: (datasetId: number | null | undefined) => DatasetField[]
  /** 读取组件绑定的预览行（用于指标卡预览值） */
  rowsFor: (component: PageComponent) => Record<string, unknown>[] | undefined
}

export interface ComponentEditorController {
  selPropString: (key: string, fallback?: string) => string
  selPropNumber: (key: string, fallback?: number) => number
  selPropBoolean: (key: string, fallback?: boolean) => boolean
  setProp: (key: string, value: unknown) => void
  setBase: (
    key: 'x' | 'y' | 'w' | 'h' | 'zIndex',
    value: number | undefined | null,
  ) => void
  selectedFields: ComputedRef<DatasetField[]>
  selectedStatPreview: ComputedRef<number | null>
  fieldLabel: (columnName: string) => string
  setDatasetId: (value: number | '' | undefined | null) => void
  setDimensionField: (value: string) => void
  addMetric: () => void
  setMetricField: (index: number, field: string) => void
  setMetricAgg: (index: number, agg: string) => void
  setName: (value: string) => void
  setMetricLabel: (index: number, label: string) => void
  removeMetric: (index: number) => void
  setLimit: (value: number | undefined | null) => void
  refreshSelectedData: () => Promise<void>
}

export function useComponentEditor(deps: ComponentEditorDeps): ComponentEditorController {
  function selPropString(key: string, fallback = ''): string {
    const item = deps.selected()
    return item ? readString(item.props, key, fallback) : fallback
  }

  function selPropNumber(key: string, fallback = 0): number {
    const item = deps.selected()
    return item ? readNumber(item.props, key, fallback) : fallback
  }

  function selPropBoolean(key: string, fallback = false): boolean {
    const item = deps.selected()
    return item ? readBoolean(item.props, key, fallback) : fallback
  }

  function setProp(key: string, value: unknown): void {
    const item = deps.selected()
    if (!item) {
      return
    }
    item.props[key] = value
    deps.commit()
  }

  function setBase(
    key: 'x' | 'y' | 'w' | 'h' | 'zIndex',
    value: number | undefined | null,
  ): void {
    const item = deps.selected()
    if (!item || typeof value !== 'number' || !Number.isFinite(value)) {
      return
    }
    const canvas = deps.canvasSize()
    const rounded = Math.round(value)
    if (key === 'w') {
      item.w = clampValue(rounded, MIN_COMPONENT_WIDTH, canvas.width - item.x)
    } else if (key === 'h') {
      item.h = clampValue(rounded, MIN_COMPONENT_HEIGHT, canvas.height - item.y)
    } else if (key === 'x') {
      item.x = clampValue(rounded, 0, canvas.width - item.w)
    } else if (key === 'y') {
      item.y = clampValue(rounded, 0, canvas.height - item.h)
    } else {
      item.zIndex = Math.max(0, rounded)
    }
    deps.commit()
  }

  /** 当前选中组件可用的字段列表 */
  const selectedFields = computed<DatasetField[]>(() => {
    const datasetId = deps.selected()?.data?.datasetId
    return deps.fieldsFor(datasetId)
  })

  function fieldLabel(columnName: string): string {
    const field = selectedFields.value.find((item) => item.columnName === columnName)
    return field ? field.columnLabel || field.columnName : columnName
  }

  function setDatasetId(value: number | '' | undefined | null): void {
    const item = deps.selected()
    if (!item) {
      return
    }
    // 模板实例化后未匹配到数据集的组件没有 data，选中数据集时补一个空绑定再写入
    if (!item.data) {
      item.data = { datasetId: null, dimensionField: '', metrics: [], limit: 50 }
    }
    item.data.datasetId = typeof value === 'number' && value > 0 ? value : null
    item.data.dimensionField = ''
    item.data.metrics = []
    // 换数据集后列名可能变化，清空组件过滤条件避免残留无效字段
    item.data.filters = []
    if (item.data.datasetId) {
      void deps.ensureDataset(item.data.datasetId)
    }
    deps.commit()
  }

  function setDimensionField(value: string): void {
    const item = deps.selected()
    if (!item || !item.data) {
      return
    }
    item.data.dimensionField = value
    deps.commit()
  }

  function addMetric(): void {
    const item = deps.selected()
    if (!item || !item.data) {
      return
    }
    item.data.metrics.push({ field: '', label: '', agg: 'SUM' })
    deps.commit()
  }

  function setMetricField(index: number, field: string): void {
    const metric = deps.selected()?.data?.metrics[index]
    if (!metric) {
      return
    }
    metric.field = field
    metric.label = fieldLabel(field)
    deps.commit()
  }

  function setMetricAgg(index: number, agg: string): void {
    const metric = deps.selected()?.data?.metrics[index]
    if (!metric) {
      return
    }
    metric.agg = agg as MetricAgg
    deps.commit()
  }

  function setName(value: string): void {
    const item = deps.selected()
    if (!item) {
      return
    }
    item.name = value
    deps.commit()
  }

  function setMetricLabel(index: number, label: string): void {
    const metric = deps.selected()?.data?.metrics[index]
    if (!metric) {
      return
    }
    metric.label = label
    deps.commit()
  }

  function removeMetric(index: number): void {
    const metrics = deps.selected()?.data?.metrics
    if (!metrics) {
      return
    }
    metrics.splice(index, 1)
    deps.commit()
  }

  function setLimit(value: number | undefined | null): void {
    const data = deps.selected()?.data
    if (!data || typeof value !== 'number' || !Number.isFinite(value)) {
      return
    }
    data.limit = clampValue(Math.round(value), 1, MAX_PREVIEW_ROWS)
    deps.commit()
  }

  async function refreshSelectedData(): Promise<void> {
    const datasetId = deps.selected()?.data?.datasetId
    if (typeof datasetId !== 'number' || datasetId <= 0) {
      ElMessage.warning('请先选择数据集')
      return
    }
    await deps.refreshDataset(datasetId, deps.selected()?.data?.filters)
    ElMessage.success('数据已刷新')
  }

  /** 指标卡的聚合预览值（属性面板展示用） */
  const selectedStatPreview = computed<number | null>(() => {
    const item = deps.selected()
    if (!item || !item.data || item.data.metrics.length === 0) {
      return null
    }
    const rows = deps.rowsFor(item)
    if (!rows) {
      return null
    }
    const field = item.data.metrics[0]?.field ?? ''
    return aggregateValues(
      rows.map((row) => row[field]),
      item.data.metrics[0].agg,
    )
  })

  return {
    selPropString,
    selPropNumber,
    selPropBoolean,
    setProp,
    setBase,
    selectedFields,
    selectedStatPreview,
    fieldLabel,
    setDatasetId,
    setDimensionField,
    addMetric,
    setMetricField,
    setMetricAgg,
    setName,
    setMetricLabel,
    removeMetric,
    setLimit,
    refreshSelectedData,
  }
}
