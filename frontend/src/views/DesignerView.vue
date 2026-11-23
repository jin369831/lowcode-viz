<script setup lang="ts">
import {
  computed,
  onBeforeUnmount,
  onMounted,
  ref,
  watch,
} from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Back,
  Bottom,
  Check,
  CopyDocument,
  Delete,
  Refresh,
  RefreshLeft,
  RefreshRight,
  Setting,
  Top,
  View,
} from '@element-plus/icons-vue'
import ComponentRenderer from '@/components/designer/ComponentRenderer.vue'
import { createPage, getPage, updatePage } from '@/api/page'
import {
  datasetOptions as fetchDatasetOptions,
  getDataset,
  previewSavedDataset,
} from '@/api/dataset'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import {
  COMPONENT_LIBRARY,
  DEFAULT_CANVAS,
  MAX_HISTORY,
  MAX_PREVIEW_ROWS,
  METRIC_AGG_OPTIONS,
  MIN_COMPONENT_HEIGHT,
  MIN_COMPONENT_WIDTH,
  aggregateValues,
  clampValue,
  collectDatasetIds,
  componentMeta,
  createComponent,
  defaultInsertPosition,
  moveRect,
  nextZIndex,
  readBoolean,
  readNumber,
  readString,
  resizeRect,
  snapValue,
  type CanvasSize,
  type ResizeHandle,
} from '@/utils/designer'
import type {
  CanvasConfig,
  ComponentType,
  DatasetField,
  DatasetOption,
  DatasetPreviewColumn,
  PageComponent,
  PagePayload,
  MetricAgg,
} from '@/types/api'

/**
 * 可视化设计器（/designer/:id，id=new 为新建）
 * 布局：左侧组件库 / 中间画布（1920×1080 逻辑尺寸，按容器宽度等比缩放）/ 右侧属性面板。
 * 交互：Pointer Events 拖拽移动、八向缩放、10px 吸附、键盘微调、撤销重做（上限 50 步）。
 */
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const routeId = computed(() => String(route.params.id ?? ''))
const currentId = ref<number | null>(null)
const isNew = computed(() => currentId.value === null)
const canSave = computed(() =>
  hasPerm(userStore.permissions, isNew.value ? 'page:add' : 'page:edit'),
)
const canPreview = computed(() => hasPerm(userStore.permissions, 'page:list'))

/* ------------------------------ 页面状态 ------------------------------ */
const name = ref('')
const description = ref('')
const status = ref(1)
const canvas = ref<CanvasConfig>({ ...DEFAULT_CANVAS })
const components = ref<PageComponent[]>([])
const selectedUid = ref<string | null>(null)
const selected = computed(
  () => components.value.find((item) => item.uid === selectedUid.value) ?? null,
)
const sortedComponents = computed(() =>
  [...components.value].sort((a, b) => a.zIndex - b.zIndex),
)
const saving = ref(false)
const loading = ref(false)
const settingsVisible = ref(false)
const activeTab = ref<'style' | 'data'>('style')

/** 设计器里按 zIndex 升序渲染，便于选中高亮压在正确层级 */
function itemStyle(item: PageComponent): Record<string, string> {
  return {
    left: `${item.x}px`,
    top: `${item.y}px`,
    width: `${item.w}px`,
    height: `${item.h}px`,
    zIndex: String(item.zIndex),
  }
}

/* ------------------------------ 历史记录 ------------------------------ */
const history = ref<string[]>([])
const historyIndex = ref(-1)
let applyingHistory = false

function snapshot(): string {
  return JSON.stringify({
    name: name.value,
    description: description.value,
    status: status.value,
    canvas: canvas.value,
    components: components.value,
  })
}

const baselineSnapshot = ref('')
const isDirty = computed(() => snapshot() !== baselineSnapshot.value)

function pushHistory(): void {
  if (applyingHistory) {
    return
  }
  const current = snapshot()
  if (history.value[historyIndex.value] === current) {
    return
  }
  history.value = history.value.slice(0, historyIndex.value + 1)
  history.value.push(current)
  if (history.value.length > MAX_HISTORY + 1) {
    history.value.shift()
  }
  historyIndex.value = history.value.length - 1
}

function resetHistory(): void {
  history.value = [snapshot()]
  historyIndex.value = 0
}

const canUndo = computed(() => historyIndex.value > 0)
const canRedo = computed(() => historyIndex.value < history.value.length - 1)

interface PageState {
  name: string
  description: string
  status: number
  canvas: CanvasConfig
  components: PageComponent[]
}

function restoreSnapshot(json: string): void {
  const state = JSON.parse(json) as PageState
  applyingHistory = true
  name.value = state.name
  description.value = state.description
  status.value = state.status
  canvas.value = { ...DEFAULT_CANVAS, ...state.canvas }
  components.value = state.components.map((item) => ({
    ...item,
    props: { ...item.props },
    data: item.data
      ? { ...item.data, metrics: item.data.metrics.map((metric) => ({ ...metric })) }
      : null,
  }))
  selectedUid.value = null
  applyingHistory = false
}

function undo(): void {
  if (!canUndo.value) {
    return
  }
  historyIndex.value -= 1
  restoreSnapshot(history.value[historyIndex.value])
}

function redo(): void {
  if (!canRedo.value) {
    return
  }
  historyIndex.value += 1
  restoreSnapshot(history.value[historyIndex.value])
}

/** 一次会话级变更（移动/缩放/属性修改/增删）结束后记录历史 */
function commit(): void {
  pushHistory()
}

/* ------------------------------ 画布缩放 ------------------------------ */
const canvasWrapRef = ref<HTMLElement | null>(null)
const wrapWidth = ref(0)
let wrapObserver: ResizeObserver | null = null

const scale = computed(() =>
  clampValue(wrapWidth.value > 0 ? wrapWidth.value / canvas.value.width : 0.5, 0.1, 1),
)

const stageStyle = computed(() => ({
  width: `${canvas.value.width * scale.value}px`,
  height: `${canvas.value.height * scale.value}px`,
}))

const canvasStyle = computed(() => ({
  width: `${canvas.value.width}px`,
  height: `${canvas.value.height}px`,
  background: canvas.value.background,
  transform: `scale(${scale.value})`,
}))

const canvasSize = computed<CanvasSize>(() => ({
  width: canvas.value.width,
  height: canvas.value.height,
}))

/* ------------------------------ 组件库 ------------------------------ */
const LIBRARY_GROUPS: ReadonlyArray<{ name: string; items: typeof COMPONENT_LIBRARY }> = [
  { name: '图表', items: COMPONENT_LIBRARY.filter((item) => item.group === '图表') },
  { name: '基础', items: COMPONENT_LIBRARY.filter((item) => item.group === '基础') },
  { name: '其他', items: COMPONENT_LIBRARY.filter((item) => item.group === '其他') },
]

function addComponent(
  type: ComponentType,
  point?: { x: number; y: number },
): void {
  const sameTypeCount = components.value.filter((item) => item.compType === type).length
  // 未指定落点时按已有组件数量阶梯错开，避免新组件完全重叠在同一个位置
  const fallback = defaultInsertPosition(components.value.length)
  const component = createComponent(type, {
    x: snapValue(point?.x ?? fallback.x),
    y: snapValue(point?.y ?? fallback.y),
    zIndex: nextZIndex(components.value),
    index: sameTypeCount,
    existingUids: components.value.map((item) => item.uid),
  })
  const rect = moveRect(component, 0, 0, canvasSize.value)
  component.x = rect.x
  component.y = rect.y
  components.value.push(component)
  selectedUid.value = component.uid
  activeTab.value = 'style'
  commit()
  void ensureComponentDataset(component)
}

function onLibraryDragStart(event: DragEvent, type: ComponentType): void {
  event.dataTransfer?.setData('application/x-viz-component', type)
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'copy'
  }
}

function onCanvasDrop(event: DragEvent): void {
  const raw = event.dataTransfer?.getData('application/x-viz-component') ?? ''
  if (!raw || !COMPONENT_LIBRARY.some((item) => item.type === raw)) {
    return
  }
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect()
  const x = (event.clientX - rect.left) / scale.value
  const y = (event.clientY - rect.top) / scale.value
  addComponent(raw as ComponentType, { x, y })
}

function selectNone(): void {
  selectedUid.value = null
}

/* ------------------------------ 拖拽 / 缩放 ------------------------------ */
const RESIZE_HANDLES: ReadonlyArray<ResizeHandle> = [
  'nw',
  'n',
  'ne',
  'e',
  'se',
  's',
  'sw',
  'w',
]

type PointerState =
  | {
      kind: 'move'
      uid: string
      startX: number
      startY: number
      originX: number
      originY: number
    }
  | {
      kind: 'resize'
      uid: string
      handle: ResizeHandle
      startX: number
      startY: number
      origin: { x: number; y: number; w: number; h: number }
    }

let pointerState: PointerState | null = null

function beginMove(event: PointerEvent, item: PageComponent): void {
  if (event.button !== 0) {
    return
  }
  selectedUid.value = item.uid
  pointerState = {
    kind: 'move',
    uid: item.uid,
    startX: event.clientX,
    startY: event.clientY,
    originX: item.x,
    originY: item.y,
  }
  window.addEventListener('pointermove', handlePointerMove)
  window.addEventListener('pointerup', handlePointerUp)
  event.preventDefault()
}

function beginResize(
  event: PointerEvent,
  handle: ResizeHandle,
  item: PageComponent,
): void {
  if (event.button !== 0) {
    return
  }
  selectedUid.value = item.uid
  pointerState = {
    kind: 'resize',
    uid: item.uid,
    handle,
    startX: event.clientX,
    startY: event.clientY,
    origin: { x: item.x, y: item.y, w: item.w, h: item.h },
  }
  window.addEventListener('pointermove', handlePointerMove)
  window.addEventListener('pointerup', handlePointerUp)
  event.preventDefault()
}

function handlePointerMove(event: PointerEvent): void {
  const state = pointerState
  if (!state) {
    return
  }
  const target = components.value.find((item) => item.uid === state.uid)
  if (!target) {
    return
  }
  // 屏幕像素 → 设计稿坐标系（除以缩放比例）
  const dx = (event.clientX - state.startX) / scale.value
  const dy = (event.clientY - state.startY) / scale.value

  if (state.kind === 'move') {
    const rect = moveRect(
      { x: state.originX, y: state.originY, w: target.w, h: target.h },
      dx,
      dy,
      canvasSize.value,
    )
    target.x = rect.x
    target.y = rect.y
  } else {
    const rect = resizeRect(
      state.origin,
      state.handle,
      dx,
      dy,
      canvasSize.value,
    )
    target.x = rect.x
    target.y = rect.y
    target.w = rect.w
    target.h = rect.h
  }
}

function handlePointerUp(): void {
  window.removeEventListener('pointermove', handlePointerMove)
  window.removeEventListener('pointerup', handlePointerUp)
  if (pointerState) {
    pointerState = null
    commit()
  }
}

/* ------------------------------ 图层 / 复制 / 删除 ------------------------------ */
function normalizeZ(): void {
  const sorted = [...components.value].sort((a, b) => a.zIndex - b.zIndex)
  sorted.forEach((item, index) => {
    item.zIndex = index + 1
  })
}

function bringToFront(): void {
  const item = selected.value
  if (!item) {
    return
  }
  item.zIndex = nextZIndex(components.value)
  normalizeZ()
  commit()
}

function sendToBack(): void {
  const item = selected.value
  if (!item) {
    return
  }
  item.zIndex = -1
  normalizeZ()
  commit()
}

function removeSelected(): void {
  const item = selected.value
  if (!item) {
    return
  }
  components.value = components.value.filter((current) => current.uid !== item.uid)
  selectedUid.value = null
  commit()
}

function duplicateSelected(): void {
  const item = selected.value
  if (!item) {
    return
  }
  const copy: PageComponent = {
    ...item,
    uid: createComponent(item.compType, {
      existingUids: components.value.map((current) => current.uid),
    }).uid,
    name: `${item.name} 副本`,
    x: snapValue(item.x + 20),
    y: snapValue(item.y + 20),
    zIndex: nextZIndex(components.value),
    props: { ...item.props },
    data: item.data
      ? { ...item.data, metrics: item.data.metrics.map((metric) => ({ ...metric })) }
      : null,
  }
  components.value.push(copy)
  selectedUid.value = copy.uid
  commit()
  void ensureComponentDataset(copy)
}

/* ------------------------------ 键盘快捷键 ------------------------------ */
function nudgeSelected(dx: number, dy: number): void {
  const item = selected.value
  if (!item) {
    return
  }
  const rect = moveRect(item, dx, dy, canvasSize.value, 1)
  item.x = rect.x
  item.y = rect.y
  commit()
}

function handleKeyDown(event: KeyboardEvent): void {
  const target = event.target as HTMLElement | null
  const tag = target?.tagName?.toLowerCase()
  const editing =
    tag === 'input' || tag === 'textarea' || target?.isContentEditable === true
  const key = event.key.toLowerCase()

  if ((event.ctrlKey || event.metaKey) && key === 'z' && !event.shiftKey) {
    if (!editing) {
      event.preventDefault()
      undo()
    }
    return
  }
  if (
    (event.ctrlKey || event.metaKey) &&
    (key === 'y' || (key === 'z' && event.shiftKey))
  ) {
    if (!editing) {
      event.preventDefault()
      redo()
    }
    return
  }
  if ((event.ctrlKey || event.metaKey) && key === 'd') {
    if (!editing && selectedUid.value) {
      event.preventDefault()
      duplicateSelected()
    }
    return
  }
  if (editing) {
    return
  }
  if (event.key === 'Delete' || event.key === 'Backspace') {
    if (selectedUid.value) {
      event.preventDefault()
      removeSelected()
    }
    return
  }
  if (event.key === 'Escape') {
    selectedUid.value = null
    return
  }
  const step = event.shiftKey ? 10 : 1
  if (event.key === 'ArrowLeft') {
    event.preventDefault()
    nudgeSelected(-step, 0)
  } else if (event.key === 'ArrowRight') {
    event.preventDefault()
    nudgeSelected(step, 0)
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    nudgeSelected(0, -step)
  } else if (event.key === 'ArrowDown') {
    event.preventDefault()
    nudgeSelected(0, step)
  }
}

/* ------------------------------ 数据集数据 ------------------------------ */
const datasetOptions = ref<DatasetOption[]>([])
const datasetFields = ref<Record<number, DatasetField[]>>({})
const datasetRows = ref<Record<number, Record<string, unknown>[]>>({})
const datasetColumns = ref<Record<number, DatasetPreviewColumn[]>>({})

async function loadDatasetOptions(): Promise<void> {
  try {
    datasetOptions.value = await fetchDatasetOptions()
  } catch {
    // 选项加载失败不影响设计器基本编辑，错误提示由拦截器统一处理
  }
}

async function loadDatasetDetail(datasetId: number): Promise<void> {
  if (datasetFields.value[datasetId]) {
    return
  }
  try {
    const detail = await getDataset(datasetId)
    datasetFields.value[datasetId] = detail.fields
  } catch {
    datasetFields.value[datasetId] = []
  }
}

async function loadDatasetRows(datasetId: number, force = false): Promise<void> {
  if (!force && datasetRows.value[datasetId]) {
    return
  }
  if (force) {
    delete datasetRows.value[datasetId]
    delete datasetColumns.value[datasetId]
  }
  try {
    const preview = await previewSavedDataset(datasetId, { params: {} })
    datasetRows.value[datasetId] = preview.rows
    datasetColumns.value[datasetId] = preview.columns
  } catch {
    // 数据加载失败时组件显示「暂无数据」，不阻塞整页编辑
    datasetRows.value[datasetId] = []
    datasetColumns.value[datasetId] = []
  }
}

async function ensureDataset(datasetId: number, force = false): Promise<void> {
  await loadDatasetDetail(datasetId)
  await loadDatasetRows(datasetId, force)
}

async function ensureComponentDataset(component: PageComponent): Promise<void> {
  const datasetId = component.data?.datasetId
  if (typeof datasetId === 'number' && datasetId > 0) {
    await ensureDataset(datasetId)
  }
}

function rowsFor(component: PageComponent): Record<string, unknown>[] | undefined {
  const datasetId = component.data?.datasetId
  if (typeof datasetId !== 'number' || datasetId <= 0) {
    return undefined
  }
  return datasetRows.value[datasetId]
}

function columnsFor(component: PageComponent): DatasetPreviewColumn[] {
  const datasetId = component.data?.datasetId
  if (typeof datasetId !== 'number' || datasetId <= 0) {
    return []
  }
  return datasetColumns.value[datasetId] ?? []
}

// 绑定关系变化时预加载对应数据集（去重后逐个加载）
watch(
  () => collectDatasetIds(components.value).join(','),
  () => {
    for (const datasetId of collectDatasetIds(components.value)) {
      void ensureDataset(datasetId)
    }
  },
)

/* ------------------------------ 属性面板 ------------------------------ */
function selPropString(key: string, fallback = ''): string {
  return selected.value ? readString(selected.value.props, key, fallback) : fallback
}

function selPropNumber(key: string, fallback = 0): number {
  return selected.value ? readNumber(selected.value.props, key, fallback) : fallback
}

function selPropBoolean(key: string, fallback = false): boolean {
  return selected.value ? readBoolean(selected.value.props, key, fallback) : fallback
}

function setProp(key: string, value: unknown): void {
  const item = selected.value
  if (!item) {
    return
  }
  item.props[key] = value
  commit()
}

function setBase(key: 'x' | 'y' | 'w' | 'h' | 'zIndex', value: number | undefined | null): void {
  const item = selected.value
  if (!item || typeof value !== 'number' || !Number.isFinite(value)) {
    return
  }
  const rounded = Math.round(value)
  if (key === 'w') {
    item.w = clampValue(
      rounded,
      MIN_COMPONENT_WIDTH,
      canvasSize.value.width - item.x,
    )
  } else if (key === 'h') {
    item.h = clampValue(
      rounded,
      MIN_COMPONENT_HEIGHT,
      canvasSize.value.height - item.y,
    )
  } else if (key === 'x') {
    item.x = clampValue(rounded, 0, canvasSize.value.width - item.w)
  } else if (key === 'y') {
    item.y = clampValue(rounded, 0, canvasSize.value.height - item.h)
  } else {
    item.zIndex = Math.max(0, rounded)
  }
  commit()
}

/** 当前选中组件可用的字段列表 */
const selectedFields = computed<DatasetField[]>(() => {
  const datasetId = selected.value?.data?.datasetId
  if (typeof datasetId !== 'number' || datasetId <= 0) {
    return []
  }
  return datasetFields.value[datasetId] ?? []
})

function fieldLabel(columnName: string): string {
  const field = selectedFields.value.find((item) => item.columnName === columnName)
  return field ? field.columnLabel || field.columnName : columnName
}

function setDatasetId(value: number | '' | undefined | null): void {
  const item = selected.value
  if (!item || !item.data) {
    return
  }
  item.data.datasetId = typeof value === 'number' && value > 0 ? value : null
  item.data.dimensionField = ''
  item.data.metrics = []
  if (item.data.datasetId) {
    void ensureDataset(item.data.datasetId)
  }
  commit()
}

function setDimensionField(value: string): void {
  const item = selected.value
  if (!item || !item.data) {
    return
  }
  item.data.dimensionField = value
  commit()
}

function addMetric(): void {
  const item = selected.value
  if (!item || !item.data) {
    return
  }
  item.data.metrics.push({ field: '', label: '', agg: 'SUM' })
  commit()
}

function setMetricField(index: number, field: string): void {
  const item = selected.value
  const metric = item?.data?.metrics[index]
  if (!metric) {
    return
  }
  metric.field = field
  metric.label = fieldLabel(field)
  commit()
}

function setMetricAgg(index: number, agg: string): void {
  const metric = selected.value?.data?.metrics[index]
  if (!metric) {
    return
  }
  metric.agg = agg as MetricAgg
  commit()
}

function setName(value: string): void {
  const item = selected.value
  if (!item) {
    return
  }
  item.name = value
  commit()
}

function setMetricLabel(index: number, label: string): void {
  const metric = selected.value?.data?.metrics[index]
  if (!metric) {
    return
  }
  metric.label = label
  commit()
}

function removeMetric(index: number): void {
  const metrics = selected.value?.data?.metrics
  if (!metrics) {
    return
  }
  metrics.splice(index, 1)
  commit()
}

function setLimit(value: number | undefined | null): void {
  const data = selected.value?.data
  if (!data || typeof value !== 'number' || !Number.isFinite(value)) {
    return
  }
  data.limit = clampValue(Math.round(value), 1, MAX_PREVIEW_ROWS)
  commit()
}

async function refreshSelectedData(): Promise<void> {
  const datasetId = selected.value?.data?.datasetId
  if (typeof datasetId !== 'number' || datasetId <= 0) {
    ElMessage.warning('请先选择数据集')
    return
  }
  await loadDatasetRows(datasetId, true)
  ElMessage.success('数据已刷新')
}

/** 指标卡的聚合预览值（属性面板展示用） */
const selectedStatPreview = computed(() => {
  const item = selected.value
  const rows = item ? rowsFor(item) : undefined
  if (!item || !rows || !item.data || item.data.metrics.length === 0) {
    return null
  }
  return aggregateValues(
    rows.map((row) => row[item.data?.metrics[0]?.field ?? '']),
    item.data.metrics[0].agg,
  )
})

/* ------------------------------ 页面设置 ------------------------------ */
const settingsCanvasWidth = ref(canvas.value.width)
const settingsCanvasHeight = ref(canvas.value.height)

function openSettings(): void {
  settingsCanvasWidth.value = canvas.value.width
  settingsCanvasHeight.value = canvas.value.height
  settingsVisible.value = true
}

function applySettings(): void {
  canvas.value = {
    width: clampValue(Math.round(settingsCanvasWidth.value) || DEFAULT_CANVAS.width, 640, 3840),
    height: clampValue(Math.round(settingsCanvasHeight.value) || DEFAULT_CANVAS.height, 360, 2160),
    background: canvas.value.background,
  }
  // 画布缩小后，把越界组件拉回可视区域
  for (const item of components.value) {
    const rect = moveRect(item, 0, 0, canvasSize.value)
    const resized = resizeRect(
      { x: rect.x, y: rect.y, w: item.w, h: item.h },
      'se',
      0,
      0,
      canvasSize.value,
    )
    item.x = resized.x
    item.y = resized.y
    item.w = resized.w
    item.h = resized.h
  }
  settingsVisible.value = false
  commit()
}

/* ------------------------------ 加载 / 保存 ------------------------------ */
function parsePageId(): number | null {
  if (routeId.value === 'new') {
    return null
  }
  if (!/^\d+$/.test(routeId.value) || Number(routeId.value) <= 0) {
    ElMessage.error('页面 id 不合法，已返回列表')
    void router.replace('/page')
    return null
  }
  return Number(routeId.value)
}

async function loadPage(id: number): Promise<void> {
  loading.value = true
  try {
    const detail = await getPage(id)
    currentId.value = detail.id
    name.value = detail.name
    description.value = detail.description ?? ''
    status.value = detail.status
    canvas.value = { ...DEFAULT_CANVAS, ...detail.canvas }
    components.value = (detail.components ?? []).map((item) => ({
      ...item,
      props: { ...item.props },
      data: item.data
        ? { ...item.data, metrics: item.data.metrics ?? [] }
        : null,
    }))
    baselineSnapshot.value = snapshot()
    resetHistory()
    await loadDatasetOptions()
    for (const datasetId of collectDatasetIds(components.value)) {
      void ensureDataset(datasetId)
    }
  } catch {
    // 加载失败：错误提示由拦截器统一处理
  } finally {
    loading.value = false
  }
}

/** 保存前校验：名称、uid 唯一、数据绑定完整性 */
function validateBeforeSave(): string | null {
  if (!name.value.trim()) {
    return '请填写页面名称'
  }
  if (name.value.trim().length > 64) {
    return '页面名称不能超过 64 个字符'
  }
  if (description.value.length > 255) {
    return '备注不能超过 255 个字符'
  }
  const uids = components.value.map((item) => item.uid)
  if (new Set(uids).size !== uids.length) {
    return '组件 uid 重复，请删除重复组件后重试'
  }
  for (const item of components.value) {
    const data = item.data
    if (!data || data.datasetId === null) {
      continue
    }
    if (item.compType !== 'STAT' && !data.dimensionField) {
      return `组件「${item.name}」已绑定数据集，请选择维度字段`
    }
    if (data.metrics.length === 0) {
      return `组件「${item.name}」已绑定数据集，请至少配置一个指标`
    }
    if (data.metrics.some((metric) => !metric.field)) {
      return `组件「${item.name}」存在未选择字段的指标`
    }
  }
  return null
}

function buildPayload(): PagePayload {
  return {
    name: name.value.trim(),
    description: description.value.trim() || null,
    canvas: { ...canvas.value },
    status: status.value,
    components: components.value.map((item) => ({
      uid: item.uid,
      compType: item.compType,
      name: item.name,
      x: item.x,
      y: item.y,
      w: item.w,
      h: item.h,
      zIndex: item.zIndex,
      props: { ...item.props },
      data: item.data
        ? {
            datasetId: item.data.datasetId,
            dimensionField: item.data.dimensionField,
            metrics: item.data.metrics.map((metric) => ({ ...metric })),
            limit: item.data.limit,
          }
        : null,
    })),
  }
}

async function handleSave(): Promise<void> {
  if (!canSave.value) {
    ElMessage.warning('无保存权限')
    return
  }
  const error = validateBeforeSave()
  if (error) {
    ElMessage.warning(error)
    return
  }
  saving.value = true
  try {
    if (isNew.value) {
      const created = await createPage(buildPayload())
      if (created && typeof created.id === 'number') {
        currentId.value = created.id
        baselineSnapshot.value = snapshot()
        resetHistory()
        ElMessage.success('保存成功')
        await router.replace(`/designer/${created.id}`)
        await loadDatasetOptions()
      } else {
        ElMessage.success('保存成功')
        await router.replace('/page')
      }
    } else if (currentId.value !== null) {
      await updatePage(currentId.value, buildPayload())
      baselineSnapshot.value = snapshot()
      ElMessage.success('保存成功')
    }
  } catch {
    // 错误提示由拦截器统一处理
  } finally {
    saving.value = false
  }
}

function goBack(): void {
  void router.push('/page')
}

function goPreview(): void {
  if (isNew.value || isDirty.value) {
    ElMessage.warning('请先保存页面后再预览')
    return
  }
  if (currentId.value !== null) {
    void router.push(`/designer/${currentId.value}/preview`)
  }
}

onMounted(async () => {
  const el = canvasWrapRef.value
  if (el) {
    wrapWidth.value = el.clientWidth
    wrapObserver = new ResizeObserver(() => {
      wrapWidth.value = el.clientWidth
    })
    wrapObserver.observe(el)
  }

  const id = parsePageId()
  if (id === null) {
    // 新建：初始化空状态与历史
    baselineSnapshot.value = snapshot()
    resetHistory()
    await loadDatasetOptions()
  } else {
    await loadPage(id)
  }

  window.addEventListener('keydown', handleKeyDown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleKeyDown)
  window.removeEventListener('pointermove', handlePointerMove)
  window.removeEventListener('pointerup', handlePointerUp)
  wrapObserver?.disconnect()
  wrapObserver = null
})

// 离开设计器前提示未保存修改
onBeforeRouteLeave(async () => {
  if (!isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm('当前页面有未保存的修改，确定离开吗？', '未保存提示', {
      type: 'warning',
      confirmButtonText: '离开',
      cancelButtonText: '继续编辑',
    })
    return true
  } catch {
    return false
  }
})

const componentMetaOf = componentMeta
</script>

<template>
  <div v-loading="loading" class="designer">
    <!-- 顶部工具栏 -->
    <div class="designer__toolbar">
      <div class="designer__toolbar-group">
        <el-button :icon="Back" @click="goBack">返回列表</el-button>
        <el-input
          v-model="name"
          class="designer__name-input"
          maxlength="64"
          placeholder="请输入页面名称"
          @change="commit"
        />
        <el-tag :type="isDirty ? 'warning' : 'success'" size="small">
          {{ isDirty ? '未保存' : '已保存' }}
        </el-tag>
        <el-button :icon="Setting" @click="openSettings">页面设置</el-button>
      </div>
      <div class="designer__toolbar-group">
        <span class="designer__scale">缩放 {{ Math.round(scale * 100) }}%</span>
        <el-button :icon="RefreshLeft" :disabled="!canUndo" @click="undo">
          撤销
        </el-button>
        <el-button :icon="RefreshRight" :disabled="!canRedo" @click="redo">
          重做
        </el-button>
        <el-button :icon="View" :disabled="!canPreview" @click="goPreview">
          预览
        </el-button>
        <el-button
          v-if="canSave"
          type="primary"
          :icon="Check"
          :loading="saving"
          @click="handleSave"
        >
          保存
        </el-button>
      </div>
    </div>

    <div class="designer__body">
      <!-- 左侧组件库 -->
      <aside class="designer__side designer__library">
        <div class="designer__side-title">组件库</div>
        <div v-for="group in LIBRARY_GROUPS" :key="group.name" class="designer__lib-group">
          <div class="designer__lib-group-title">{{ group.name }}</div>
          <div
            v-for="item in group.items"
            :key="item.type"
            class="designer__lib-item"
            draggable="true"
            @dragstart="onLibraryDragStart($event, item.type)"
            @click="addComponent(item.type)"
          >
            <el-icon class="designer__lib-icon">
              <component :is="item.icon" />
            </el-icon>
            <span>{{ item.label }}</span>
          </div>
        </div>
        <div class="designer__lib-hint">点击或拖拽到画布添加组件</div>
      </aside>

      <!-- 中间画布 -->
      <main ref="canvasWrapRef" class="designer__canvas-wrap">
        <div class="designer__stage" :style="stageStyle">
          <div
            class="designer__canvas"
            :style="canvasStyle"
            @dragover.prevent
            @drop="onCanvasDrop"
            @pointerdown.self="selectNone"
          >
            <div
              v-for="item in sortedComponents"
              :key="item.uid"
              class="designer__item"
              :class="{ 'is-selected': item.uid === selectedUid }"
              :style="itemStyle(item)"
              @pointerdown="beginMove($event, item)"
            >
              <ComponentRenderer
                :component="item"
                :rows="rowsFor(item)"
                :columns="columnsFor(item)"
              />
              <template v-if="item.uid === selectedUid">
                <span
                  v-for="handle in RESIZE_HANDLES"
                  :key="handle"
                  class="designer__handle"
                  :class="`designer__handle--${handle}`"
                  @pointerdown.stop="beginResize($event, handle, item)"
                />
              </template>
            </div>
            <div v-if="components.length === 0" class="designer__canvas-empty">
              从左侧组件库点击或拖拽组件到画布，开始设计大屏页面
            </div>
          </div>
        </div>
      </main>

      <!-- 右侧属性面板 -->
      <aside class="designer__side designer__props">
        <div class="designer__side-title">
          属性
          <span v-if="selected" class="designer__side-subtitle">
            {{ componentMetaOf(selected.compType).label }}
          </span>
        </div>

        <el-empty v-if="!selected" description="选中画布中的组件后，在此配置属性" :image-size="72" />

        <template v-else>
          <div class="designer__props-toolbar">
            <el-button-group>
              <el-button size="small" :icon="Top" title="置于顶层" @click="bringToFront" />
              <el-button size="small" :icon="Bottom" title="置于底层" @click="sendToBack" />
              <el-button size="small" :icon="CopyDocument" title="复制组件" @click="duplicateSelected" />
              <el-button size="small" :icon="Delete" title="删除组件" @click="removeSelected" />
            </el-button-group>
          </div>

          <el-form label-position="top" size="small" class="designer__form">
            <div class="designer__form-row">
              <el-form-item label="名称">
                <el-input
                  :model-value="selected.name"
                  maxlength="64"
                  @update:model-value="setName"
                />
              </el-form-item>
            </div>
            <div class="designer__form-row designer__form-row--4">
              <el-form-item label="X">
                <el-input-number
                  :model-value="selected.x"
                  :min="0"
                  :controls="false"
                  @change="setBase('x', $event)"
                />
              </el-form-item>
              <el-form-item label="Y">
                <el-input-number
                  :model-value="selected.y"
                  :min="0"
                  :controls="false"
                  @change="setBase('y', $event)"
                />
              </el-form-item>
              <el-form-item label="宽">
                <el-input-number
                  :model-value="selected.w"
                  :min="MIN_COMPONENT_WIDTH"
                  :controls="false"
                  @change="setBase('w', $event)"
                />
              </el-form-item>
              <el-form-item label="高">
                <el-input-number
                  :model-value="selected.h"
                  :min="MIN_COMPONENT_HEIGHT"
                  :controls="false"
                  @change="setBase('h', $event)"
                />
              </el-form-item>
            </div>
            <div class="designer__form-row">
              <el-form-item label="层级 zIndex">
                <el-input-number
                  :model-value="selected.zIndex"
                  :min="0"
                  :controls="false"
                  @change="setBase('zIndex', $event)"
                />
              </el-form-item>
            </div>
          </el-form>

          <el-tabs v-model="activeTab" class="designer__tabs">
            <el-tab-pane label="样式" name="style">
              <el-form label-position="top" size="small" class="designer__form">
                <template v-if="selected.compType === 'BAR'">
                  <el-form-item label="标题">
                    <el-input
                      :model-value="selPropString('title')"
                      @update:model-value="setProp('title', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="图例 / 数值标签">
                    <div class="designer__switch-row">
                      <el-switch
                        :model-value="selPropBoolean('showLegend', true)"
                        @update:model-value="setProp('showLegend', $event)"
                      />
                      <span class="designer__switch-label">图例</span>
                      <el-switch
                        :model-value="selPropBoolean('showLabel', false)"
                        @update:model-value="setProp('showLabel', $event)"
                      />
                      <span class="designer__switch-label">标签</span>
                    </div>
                  </el-form-item>
                  <el-form-item label="横向条形">
                    <el-switch
                      :model-value="selPropBoolean('horizontal', false)"
                      @update:model-value="setProp('horizontal', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="配色">
                    <el-select
                      :model-value="selPropString('colorScheme', 'default')"
                      @update:model-value="setProp('colorScheme', $event)"
                    >
                      <el-option label="默认" value="default" />
                      <el-option label="暖色" value="warm" />
                      <el-option label="冷色" value="cool" />
                      <el-option label="深色" value="dark" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="单位">
                    <el-input
                      :model-value="selPropString('unit')"
                      @update:model-value="setProp('unit', $event)"
                    />
                  </el-form-item>
                </template>

                <template v-else-if="selected.compType === 'LINE'">
                  <el-form-item label="标题">
                    <el-input
                      :model-value="selPropString('title')"
                      @update:model-value="setProp('title', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="图例 / 平滑 / 面积">
                    <div class="designer__switch-row">
                      <el-switch
                        :model-value="selPropBoolean('showLegend', true)"
                        @update:model-value="setProp('showLegend', $event)"
                      />
                      <span class="designer__switch-label">图例</span>
                      <el-switch
                        :model-value="selPropBoolean('smooth', true)"
                        @update:model-value="setProp('smooth', $event)"
                      />
                      <span class="designer__switch-label">平滑</span>
                      <el-switch
                        :model-value="selPropBoolean('area', false)"
                        @update:model-value="setProp('area', $event)"
                      />
                      <span class="designer__switch-label">面积</span>
                    </div>
                  </el-form-item>
                  <el-form-item label="配色">
                    <el-select
                      :model-value="selPropString('colorScheme', 'default')"
                      @update:model-value="setProp('colorScheme', $event)"
                    >
                      <el-option label="默认" value="default" />
                      <el-option label="暖色" value="warm" />
                      <el-option label="冷色" value="cool" />
                      <el-option label="深色" value="dark" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="单位">
                    <el-input
                      :model-value="selPropString('unit')"
                      @update:model-value="setProp('unit', $event)"
                    />
                  </el-form-item>
                </template>

                <template v-else-if="selected.compType === 'PIE'">
                  <el-form-item label="标题">
                    <el-input
                      :model-value="selPropString('title')"
                      @update:model-value="setProp('title', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="图例 / 环形 / 标签">
                    <div class="designer__switch-row">
                      <el-switch
                        :model-value="selPropBoolean('showLegend', true)"
                        @update:model-value="setProp('showLegend', $event)"
                      />
                      <span class="designer__switch-label">图例</span>
                      <el-switch
                        :model-value="selPropBoolean('donut', false)"
                        @update:model-value="setProp('donut', $event)"
                      />
                      <span class="designer__switch-label">环形</span>
                      <el-switch
                        :model-value="selPropBoolean('showLabel', true)"
                        @update:model-value="setProp('showLabel', $event)"
                      />
                      <span class="designer__switch-label">标签</span>
                    </div>
                  </el-form-item>
                  <el-form-item label="配色">
                    <el-select
                      :model-value="selPropString('colorScheme', 'default')"
                      @update:model-value="setProp('colorScheme', $event)"
                    >
                      <el-option label="默认" value="default" />
                      <el-option label="暖色" value="warm" />
                      <el-option label="冷色" value="cool" />
                      <el-option label="深色" value="dark" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="单位">
                    <el-input
                      :model-value="selPropString('unit')"
                      @update:model-value="setProp('unit', $event)"
                    />
                  </el-form-item>
                </template>

                <template v-else-if="selected.compType === 'TABLE'">
                  <el-form-item label="标题">
                    <el-input
                      :model-value="selPropString('title')"
                      @update:model-value="setProp('title', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="斑马纹 / 表头">
                    <div class="designer__switch-row">
                      <el-switch
                        :model-value="selPropBoolean('stripe', true)"
                        @update:model-value="setProp('stripe', $event)"
                      />
                      <span class="designer__switch-label">斑马纹</span>
                      <el-switch
                        :model-value="selPropBoolean('showHeader', true)"
                        @update:model-value="setProp('showHeader', $event)"
                      />
                      <span class="designer__switch-label">表头</span>
                    </div>
                  </el-form-item>
                  <el-form-item label="每页行数">
                    <el-input-number
                      :model-value="selPropNumber('pageSize', 10)"
                      :min="1"
                      :max="100"
                      @change="setProp('pageSize', $event)"
                    />
                  </el-form-item>
                </template>

                <template v-else-if="selected.compType === 'TEXT'">
                  <el-form-item label="文本内容">
                    <el-input
                      type="textarea"
                      :rows="3"
                      :model-value="selPropString('content')"
                      @update:model-value="setProp('content', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="字号 / 颜色 / 加粗">
                    <div class="designer__switch-row">
                      <el-input-number
                        :model-value="selPropNumber('fontSize', 20)"
                        :min="10"
                        :max="96"
                        @change="setProp('fontSize', $event)"
                      />
                      <el-color-picker
                        :model-value="selPropString('color', '#ffffff')"
                        @update:model-value="setProp('color', $event)"
                      />
                      <el-switch
                        :model-value="selPropBoolean('bold', false)"
                        @update:model-value="setProp('bold', $event)"
                      />
                      <span class="designer__switch-label">加粗</span>
                    </div>
                  </el-form-item>
                  <el-form-item label="对齐">
                    <el-select
                      :model-value="selPropString('align', 'left')"
                      @update:model-value="setProp('align', $event)"
                    >
                      <el-option label="左对齐" value="left" />
                      <el-option label="居中" value="center" />
                      <el-option label="右对齐" value="right" />
                    </el-select>
                  </el-form-item>
                </template>

                <template v-else-if="selected.compType === 'IMAGE'">
                  <el-form-item label="图片地址">
                    <el-input
                      :model-value="selPropString('url')"
                      placeholder="https://..."
                      @update:model-value="setProp('url', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="填充方式">
                    <el-select
                      :model-value="selPropString('fit', 'cover')"
                      @update:model-value="setProp('fit', $event)"
                    >
                      <el-option label="铺满裁剪 cover" value="cover" />
                      <el-option label="完整显示 contain" value="contain" />
                    </el-select>
                  </el-form-item>
                </template>

                <template v-else-if="selected.compType === 'STAT'">
                  <el-form-item label="标题">
                    <el-input
                      :model-value="selPropString('title')"
                      @update:model-value="setProp('title', $event)"
                    />
                  </el-form-item>
                  <el-form-item label="前缀 / 单位 / 精度">
                    <div class="designer__switch-row">
                      <el-input
                        style="width: 72px"
                        :model-value="selPropString('prefix')"
                        placeholder="前缀"
                        @update:model-value="setProp('prefix', $event)"
                      />
                      <el-input
                        style="width: 72px"
                        :model-value="selPropString('unit')"
                        placeholder="单位"
                        @update:model-value="setProp('unit', $event)"
                      />
                      <el-input-number
                        :model-value="selPropNumber('precision', 0)"
                        :min="0"
                        :max="6"
                        @change="setProp('precision', $event)"
                      />
                    </div>
                  </el-form-item>
                  <el-form-item label="数值颜色">
                    <el-color-picker
                      :model-value="selPropString('color', '#36cfc9')"
                      @update:model-value="setProp('color', $event)"
                    />
                  </el-form-item>
                </template>
              </el-form>
            </el-tab-pane>

            <el-tab-pane v-if="selected.data" label="数据" name="data">
              <el-form label-position="top" size="small" class="designer__form">
                <el-form-item label="数据集">
                  <el-select
                    :model-value="selected.data.datasetId ?? ''"
                    placeholder="请选择数据集"
                    clearable
                    filterable
                    @update:model-value="setDatasetId($event)"
                  >
                    <el-option
                      v-for="item in datasetOptions"
                      :key="item.id"
                      :label="item.name"
                      :value="item.id"
                    />
                  </el-select>
                </el-form-item>

                <template v-if="selected.data.datasetId">
                  <el-form-item label="维度字段">
                    <el-select
                      :model-value="selected.data.dimensionField"
                      placeholder="请选择维度字段"
                      clearable
                      filterable
                      @update:model-value="setDimensionField($event ?? '')"
                    >
                      <el-option
                        v-for="field in selectedFields"
                        :key="field.columnName"
                        :label="`${field.columnLabel || field.columnName}（${field.columnName}）`"
                        :value="field.columnName"
                      />
                    </el-select>
                  </el-form-item>

                  <el-form-item label="指标（可多个）">
                    <div
                      v-for="(metric, index) in selected.data.metrics"
                      :key="index"
                      class="designer__metric-row"
                    >
                      <el-select
                        :model-value="metric.field"
                        placeholder="字段"
                        filterable
                        class="designer__metric-field"
                        @update:model-value="setMetricField(index, $event ?? '')"
                      >
                        <el-option
                          v-for="field in selectedFields"
                          :key="field.columnName"
                          :label="`${field.columnLabel || field.columnName}（${field.columnName}）`"
                          :value="field.columnName"
                        />
                      </el-select>
                      <el-select
                        :model-value="metric.agg"
                        class="designer__metric-agg"
                        @update:model-value="setMetricAgg(index, $event)"
                      >
                        <el-option
                          v-for="agg in METRIC_AGG_OPTIONS"
                          :key="agg.value"
                          :label="agg.label"
                          :value="agg.value"
                        />
                      </el-select>
                      <el-input
                        :model-value="metric.label"
                        placeholder="展示名"
                        class="designer__metric-label"
                        @update:model-value="setMetricLabel(index, $event)"
                      />
                      <el-button
                        :icon="Delete"
                        circle
                        size="small"
                        title="删除指标"
                        @click="removeMetric(index)"
                      />
                    </div>
                    <el-button :icon="Refresh" size="small" @click="addMetric">
                      添加指标
                    </el-button>
                  </el-form-item>

                  <el-form-item label="行数上限">
                    <el-input-number
                      :model-value="selected.data.limit"
                      :min="1"
                      :max="MAX_PREVIEW_ROWS"
                      @change="setLimit($event)"
                    />
                  </el-form-item>

                  <el-form-item>
                    <el-button size="small" :icon="Refresh" @click="refreshSelectedData">
                      刷新预览数据
                    </el-button>
                    <span
                      v-if="selectedStatPreview !== null"
                      class="designer__stat-preview"
                    >
                      聚合结果：{{ selectedStatPreview }}
                    </span>
                  </el-form-item>
                </template>

                <el-alert
                  v-else
                  type="info"
                  :closable="false"
                  show-icon
                  title="选择数据集后可配置维度与指标，画布会实时渲染预览数据"
                />
              </el-form>
            </el-tab-pane>
          </el-tabs>
        </template>
      </aside>
    </div>

    <!-- 页面设置对话框 -->
    <el-dialog v-model="settingsVisible" title="页面设置" width="460px">
      <el-form label-position="top">
        <el-form-item label="页面名称">
          <el-input v-model="name" maxlength="64" placeholder="请输入页面名称" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="description"
            type="textarea"
            :rows="2"
            maxlength="255"
            show-word-limit
            placeholder="页面用途说明"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch
            v-model="status"
            :active-value="1"
            :inactive-value="0"
            active-text="启用"
            inactive-text="停用"
          />
        </el-form-item>
        <el-form-item label="画布尺寸（逻辑像素）">
          <div class="designer__canvas-size">
            <el-input-number v-model="settingsCanvasWidth" :min="640" :max="3840" />
            <span class="designer__times">×</span>
            <el-input-number v-model="settingsCanvasHeight" :min="360" :max="2160" />
          </div>
        </el-form-item>
        <el-form-item label="画布背景色">
          <el-color-picker v-model="canvas.background" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="settingsVisible = false">取消</el-button>
        <el-button type="primary" @click="applySettings">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.designer {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: calc(100vh - 96px);
  min-height: 520px;
}

.designer__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 12px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  flex-wrap: wrap;
}

.designer__toolbar-group {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.designer__name-input {
  width: 220px;
}

.designer__scale {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.designer__body {
  flex: 1;
  min-height: 0;
  display: flex;
  gap: 12px;
}

.designer__side {
  width: 220px;
  flex: none;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  padding: 10px;
  overflow: auto;
  box-sizing: border-box;
}

.designer__props {
  width: 300px;
}

.designer__side-title {
  font-weight: 600;
  font-size: 14px;
  margin-bottom: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
}

.designer__side-subtitle {
  color: var(--el-text-color-secondary);
  font-weight: 400;
  font-size: 12px;
}

.designer__lib-group {
  margin-bottom: 12px;
}

.designer__lib-group-title {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 6px;
}

.designer__lib-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 10px;
  margin-bottom: 6px;
  border: 1px dashed var(--el-border-color);
  border-radius: 4px;
  cursor: grab;
  user-select: none;
  font-size: 13px;
  transition: all 0.15s;
}

.designer__lib-item:hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.designer__lib-icon {
  font-size: 16px;
}

.designer__lib-hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--el-text-color-placeholder);
  line-height: 1.5;
}

.designer__canvas-wrap {
  flex: 1;
  min-width: 0;
  min-height: 0;
  overflow: auto;
  background: #f2f4f8;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  padding: 16px;
  box-sizing: border-box;
}

.designer__stage {
  position: relative;
  overflow: hidden;
}

.designer__canvas {
  position: absolute;
  top: 0;
  left: 0;
  transform-origin: 0 0;
  background-image:
    linear-gradient(rgba(255, 255, 255, 0.035) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.035) 1px, transparent 1px),
    linear-gradient(rgba(255, 255, 255, 0.07) 1px, transparent 1px),
    linear-gradient(90deg, rgba(255, 255, 255, 0.07) 1px, transparent 1px);
  background-size: 10px 10px, 10px 10px, 100px 100px, 100px 100px;
  box-shadow: 0 8px 24px rgba(15, 30, 55, 0.25);
}

.designer__item {
  position: absolute;
  box-sizing: border-box;
  cursor: move;
}

.designer__item.is-selected {
  outline: 2px solid #409eff;
  outline-offset: 0;
}

.designer__handle {
  position: absolute;
  width: 8px;
  height: 8px;
  background: #ffffff;
  border: 1px solid #409eff;
  box-sizing: border-box;
  z-index: 9999;
}

.designer__handle--nw {
  left: -4px;
  top: -4px;
  cursor: nwse-resize;
}

.designer__handle--n {
  left: calc(50% - 4px);
  top: -4px;
  cursor: ns-resize;
}

.designer__handle--ne {
  right: -4px;
  top: -4px;
  cursor: nesw-resize;
}

.designer__handle--e {
  right: -4px;
  top: calc(50% - 4px);
  cursor: ew-resize;
}

.designer__handle--se {
  right: -4px;
  bottom: -4px;
  cursor: nwse-resize;
}

.designer__handle--s {
  left: calc(50% - 4px);
  bottom: -4px;
  cursor: ns-resize;
}

.designer__handle--sw {
  left: -4px;
  bottom: -4px;
  cursor: nesw-resize;
}

.designer__handle--w {
  left: -4px;
  top: calc(50% - 4px);
  cursor: ew-resize;
}

.designer__canvas-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(200, 215, 240, 0.55);
  font-size: 14px;
  pointer-events: none;
}

.designer__props-toolbar {
  margin-bottom: 10px;
}

.designer__form-row--4 {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.designer__form :deep(.el-form-item) {
  margin-bottom: 10px;
}

.designer__form-row .el-form-item {
  margin-bottom: 8px;
}

.designer__switch-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.designer__switch-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.designer__metric-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}

.designer__metric-field {
  flex: 1 1 110px;
  min-width: 90px;
}

.designer__metric-agg {
  width: 104px;
  flex: none;
}

.designer__metric-label {
  width: 80px;
  flex: none;
}

.designer__stat-preview {
  margin-left: 10px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.designer__canvas-size {
  display: flex;
  align-items: center;
  gap: 8px;
}

.designer__times {
  color: var(--el-text-color-secondary);
}
</style>
