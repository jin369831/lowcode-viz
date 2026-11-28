<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Back,
  Check,
  Collection,
  FullScreen,
  RefreshLeft,
  RefreshRight,
  Setting,
  View,
} from '@element-plus/icons-vue'
import DesignerCanvas from '@/components/designer/DesignerCanvas.vue'
import DesignerLibrary from '@/components/designer/DesignerLibrary.vue'
import DesignerPropertyPanel from '@/components/designer/DesignerPropertyPanel.vue'
import DesignerSettingsDialog from '@/components/designer/DesignerSettingsDialog.vue'
import TemplateSaveDialog from '@/components/template/TemplateSaveDialog.vue'
import { createPage, getPage, isPageVersionConflict, updatePage } from '@/api/page'
import { useCanvasPointer } from '@/composables/useCanvasPointer'
import { useWheelZoom } from '@/composables/useWheelZoom'
import { useDesignerDataset } from '@/composables/useDesignerDataset'
import { useDesignerHistory } from '@/composables/useDesignerHistory'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import {
  clearUnresolvedBindings,
  readUnresolvedBindings,
  remainingBindings,
  pendingRebindBindings,
  saveUnresolvedBindings,
  unresolvedBannerText,
} from '@/utils/template'
import {
  DEFAULT_CANVAS,
  MAX_HISTORY,
  collectDatasetIds,
  createComponent,
  defaultInsertPosition,
  nextZIndex,
  snapValue,
} from '@/utils/designer'
import '@/styles/designer.css'
import type {
  CanvasConfig,
  ComponentType,
  PageComponent,
  PagePayload,
  UnresolvedBinding,
} from '@/types/api'

/**
 * 可视化设计器页面。
 *
 * 业务逻辑按职责拆到四个 composable：
 * - useDesignerHistory：撤销 / 重做 / 脏标记；
 * - useDesignerDataset：数据集选项、字段与预览数据缓存；
 * - useCanvasPointer：缩放换算、拖拽 / 缩放、吸附与微调；
 * - useComponentEditor：（在属性面板内部）读写选中组件属性。
 *
 * 本文件只负责页面状态装配、组件增删层级、保存加载与离开确认。
 */

interface PageState {
  name: string
  description: string
  status: number
  canvas: CanvasConfig
  components: PageComponent[]
}

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const routeId = computed(() => String(route.params.id ?? ''))
const currentId = ref<number | null>(null)
const isNew = computed(() => currentId.value === null)

const name = ref('未命名页面')
const description = ref('')
const status = ref(1)
const canvas = ref<CanvasConfig>({ ...DEFAULT_CANVAS })
const components = ref<PageComponent[]>([])
/** 乐观锁版本号：保存时回传，后端不一致会返回 409 */
const version = ref<number | undefined>(undefined)

const selectedUid = ref<string | null>(null)
const selected = computed(
  () => components.value.find((item) => item.uid === selectedUid.value) ?? null,
)
const sortedComponents = computed(() =>
  [...components.value].sort((a, b) => a.zIndex - b.zIndex),
)

const loading = ref(false)
const saving = ref(false)
const settingsVisible = ref(false)

const canSave = computed(() =>
  isNew.value
    ? hasPerm(userStore.permissions, 'page:add')
    : hasPerm(userStore.permissions, 'page:edit'),
)
const canPreview = computed(() => hasPerm(userStore.permissions, 'page:list'))
/** 存为模板：需要 template:add，且页面已保存（模板从服务端页面内容生成） */
const canUseTemplate = computed(() => hasPerm(userStore.permissions, 'template:add'))

/* --------------------------- 模板与未绑定提示 --------------------------- */

const templateVisible = ref(false)
/** 组件模板的来源 uid；null 表示整页模板 */
const templateComponentUid = ref<string | null>(null)
/** 从模板实例化后写入 sessionStorage 的未绑定组件 */
const unresolvedBindings = ref<UnresolvedBinding[]>([])

/** 仍然缺失数据集的组件（重新绑定或删除组件后自动消失） */
const unresolved = computed(() => remainingBindings(unresolvedBindings.value, components.value))
const unresolvedUids = computed(() => unresolved.value.map((item) => item.uid))
const unresolvedText = computed(() => unresolvedBannerText(unresolved.value))
const templateComponentName = computed(() => {
  const uid = templateComponentUid.value
  if (!uid) {
    return null
  }
  return components.value.find((item) => item.uid === uid)?.name ?? null
})

/** 读取当前页面模板实例化时留下的未绑定信息 */
function loadUnresolvedBindings(pageId: number): void {
  unresolvedBindings.value = readUnresolvedBindings(pageId)
}

/**
 * 未绑定信息持久化：随重新绑定 / 删除组件实时收缩，全部解决后清除。
 * 只监听 uid 序列（而不是整个数组），避免每次组件变化都触发一次写入，
 * 也避免「清空后再写空数组」造成的自触发循环。
 */
watch(
  () => unresolvedUids.value.join(','),
  () => {
    const pageId = currentId.value
    if (pageId === null) {
      return
    }
    if (unresolved.value.length === 0) {
      if (unresolvedBindings.value.length === 0) {
        return
      }
      clearUnresolvedBindings(pageId)
      unresolvedBindings.value = []
      return
    }
    saveUnresolvedBindings(pageId, unresolved.value)
  },
)

/** 打开存为模板弹窗（整页） */
function openPageTemplate(): void {
  if (!canUseTemplate.value) {
    return
  }
  if (currentId.value === null) {
    ElMessage.warning('请先保存页面，再存为模板')
    return
  }
  templateComponentUid.value = null
  templateVisible.value = true
}

/** 打开存为组件模板弹窗 */
function openComponentTemplate(): void {
  if (!canUseTemplate.value) {
    return
  }
  if (!selected.value) {
    ElMessage.warning('请先选中要保存的组件')
    return
  }
  if (currentId.value === null) {
    ElMessage.warning('请先保存页面，再存为组件模板')
    return
  }
  templateComponentUid.value = selected.value.uid
  templateVisible.value = true
}

/** 用户手动关闭未绑定提示：清空提示与存储（组件绑定状态不变） */
function dismissUnresolved(): void {
  unresolvedBindings.value = []
  if (currentId.value !== null) {
    clearUnresolvedBindings(currentId.value)
  }
}

/* ------------------------------ 历史记录 ------------------------------ */

const { canUndo, canRedo, isDirty, pushHistory, undo, redo, resetHistory, markClean } =
  useDesignerHistory<PageState>({
    getState: () => ({
      name: name.value,
      description: description.value,
      status: status.value,
      canvas: { ...canvas.value },
      components: components.value,
    }),
    applyState: (state) => {
      name.value = state.name
      description.value = state.description
      status.value = state.status
      canvas.value = { ...state.canvas }
      // 深拷贝，避免历史快照与当前对象共享引用
      components.value = state.components.map((item) => ({
        ...item,
        props: { ...item.props },
        data: item.data
          ? {
              ...item.data,
              metrics: item.data.metrics.map((metric) => ({ ...metric })),
            }
          : null,
      }))
      selectedUid.value = null
    },
    limit: MAX_HISTORY,
  })

/** 记录一次可撤销的变更 */
function commit(): void {
  pushHistory()
}

/* ------------------------------ 数据集缓存 ------------------------------ */

const dataset = useDesignerDataset()

// 组件绑定的数据集集合变化时，预加载字段与预览数据
watch(
  () => collectDatasetIds(components.value).join(','),
  () => {
    void dataset.ensureForComponents(components.value)
  },
)

/* ------------------------------ 画布交互 ------------------------------ */

const pointer = useCanvasPointer({
  canvasSize: () => canvas.value,
  canvasBackground: () => canvas.value.background,
  commit,
  findComponent: (uid) => components.value.find((item) => item.uid === uid),
  onSelect: (uid) => {
    selectedUid.value = uid
  },
  // 滚轮缩放后的实际比例（10% ~ 300%），拖拽 / 键盘微调都按它换算
  scale: () => zoom.scale.value,
})

/** 滚轮缩放：基础比例取「适应窗口」比例，缩放范围 10% ~ 300% */
const zoom = useWheelZoom({ getBaseScale: () => pointer.fitScale.value })

/** 画布滚动容器（既用于计算适应窗口比例，也用于锚点缩放） */
const canvasWrapEl = ref<HTMLElement | null>(null)

/** 当前缩放百分比文案（供工具栏显示） */
const zoomPercent = computed(() => Math.round(zoom.scale.value * 100))

/** 画布容器就绪：开始监听尺寸变化，并记录容器用于锚点滚动 */
function handleCanvasReady(element: HTMLElement): void {
  canvasWrapEl.value = element
  attach(element)
  zoom.attach(element)
}

/** 恢复适应窗口 */
function resetZoom(): void {
  zoom.reset()
}

/** 缩放到 100% */
function zoomToHundred(): void {
  zoom.zoomTo(1)
}

const {
  stageStyle,
  canvasStyle,
  resizeHandles,
  beginMove,
  beginResize,
  dropPoint,
  nudge,
  itemStyle,
  attach,
  detach,
} = pointer

/* ------------------------------ 组件增删与层级 ------------------------------ */

/** 组件库点击添加 */
function addComponent(type: ComponentType, point?: { x: number; y: number }): void {
  if (!canSave.value) {
    ElMessage.warning('当前账号没有编辑页面的权限')
    return
  }
  const sameTypeCount = components.value.filter((item) => item.compType === type).length
  const fallback = defaultInsertPosition(components.value.length)
  const item = createComponent(type, {
    x: snapValue(point?.x ?? fallback.x),
    y: snapValue(point?.y ?? fallback.y),
    zIndex: nextZIndex(components.value),
    index: sameTypeCount,
    existingUids: components.value.map((entry) => entry.uid),
  })
  // 默认尺寸可能超出画布边界，这里按画布范围修正一次
  item.x = Math.min(item.x, Math.max(0, canvas.value.width - item.w))
  item.y = Math.min(item.y, Math.max(0, canvas.value.height - item.h))
  components.value.push(item)
  selectedUid.value = item.uid
  commit()
  if (item.data?.datasetId) {
    void dataset.ensure(item.data.datasetId)
  }
}

/** 组件库拖拽开始 */
function onLibraryDragStart(event: DragEvent, type: ComponentType): void {
  event.dataTransfer?.setData('application/x-viz-component', type)
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'copy'
  }
}

/** 拖拽到画布落点创建组件 */
function onCanvasDrop(event: DragEvent): void {
  const type = event.dataTransfer?.getData('application/x-viz-component')
  if (!type) {
    return
  }
  const point = dropPoint(event)
  addComponent(type as ComponentType, point ?? undefined)
}

function clearSelection(): void {
  selectedUid.value = null
}

function normalizeZ(): void {
  const sorted = [...components.value].sort((a, b) => a.zIndex - b.zIndex)
  sorted.forEach((item, index) => {
    item.zIndex = index + 1
  })
}

function selectComponent(uid: string | null): void {
  selectedUid.value = uid
}

function bringToFront(): void {
  if (!selected.value) {
    return
  }
  selected.value.zIndex = nextZIndex(components.value)
  normalizeZ()
  commit()
}

function sendToBack(): void {
  if (!selected.value) {
    return
  }
  const minZ = components.value.reduce((min, item) => Math.min(min, item.zIndex), Infinity)
  selected.value.zIndex = Math.max(0, minZ - 1)
  normalizeZ()
  commit()
}

function duplicateSelected(): void {
  const source = selected.value
  if (!source || !canSave.value) {
    return
  }
  const copy: PageComponent = {
    ...source,
    uid: createComponent(source.compType, {
      existingUids: components.value.map((item) => item.uid),
    }).uid,
    name: `${source.name} 副本`,
    x: source.x + 20,
    y: source.y + 20,
    zIndex: nextZIndex(components.value),
    props: { ...source.props },
    data: source.data
      ? { ...source.data, metrics: source.data.metrics.map((metric) => ({ ...metric })) }
      : null,
  }
  copy.x = Math.min(copy.x, Math.max(0, canvas.value.width - copy.w))
  copy.y = Math.min(copy.y, Math.max(0, canvas.value.height - copy.h))
  components.value.push(copy)
  selectedUid.value = copy.uid
  commit()
}

function removeSelected(): void {
  if (!selected.value || !canSave.value) {
    return
  }
  components.value = components.value.filter((item) => item.uid !== selected.value?.uid)
  selectedUid.value = null
  commit()
}

/* ------------------------------ 键盘快捷键 ------------------------------ */

function isEditableTarget(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) {
    return false
  }
  return (
    target.tagName === 'INPUT' ||
    target.tagName === 'TEXTAREA' ||
    target.isContentEditable
  )
}

function handleKeyDown(event: KeyboardEvent): void {
  if (isEditableTarget(event.target)) {
    return
  }
  const ctrl = event.ctrlKey || event.metaKey
  if (ctrl && event.key.toLowerCase() === 'z') {
    event.preventDefault()
    if (event.shiftKey) {
      redo()
    } else {
      undo()
    }
    return
  }
  if (ctrl && event.key.toLowerCase() === 'y') {
    event.preventDefault()
    redo()
    return
  }
  if (ctrl && event.key.toLowerCase() === 'd') {
    event.preventDefault()
    duplicateSelected()
    return
  }
  if (event.key === 'Delete' || event.key === 'Backspace') {
    if (!selected.value) {
      return
    }
    event.preventDefault()
    removeSelected()
    return
  }
  if (event.key === 'Escape') {
    clearSelection()
    return
  }
  const item = selected.value
  if (!item) {
    return
  }
  const step = event.shiftKey ? 10 : 1
  let handled = true
  if (event.key === 'ArrowLeft') {
    nudge(item, -step, 0)
  } else if (event.key === 'ArrowRight') {
    nudge(item, step, 0)
  } else if (event.key === 'ArrowUp') {
    nudge(item, 0, -step)
  } else if (event.key === 'ArrowDown') {
    nudge(item, 0, step)
  } else {
    handled = false
  }
  if (handled) {
    event.preventDefault()
  }
}

/* ------------------------------ 页面设置 ------------------------------ */

function openSettings(): void {
  settingsVisible.value = true
}

function applySettings(value: {
  name: string
  description: string
  status: number
  canvas: CanvasConfig
}): void {
  name.value = value.name || name.value
  description.value = value.description
  status.value = value.status
  canvas.value = { ...value.canvas }
  // 画布缩小后把越界组件拉回可视范围
  for (const item of components.value) {
    item.x = Math.min(item.x, Math.max(0, canvas.value.width - item.w))
    item.y = Math.min(item.y, Math.max(0, canvas.value.height - item.h))
  }
  commit()
}

/* ------------------------------ 加载与保存 ------------------------------ */

/** 解析路由中的页面 id；非法 id 回到列表页 */
function parsePageId(): number | null {
  if (routeId.value === 'new') {
    return null
  }
  const parsed = Number(routeId.value)
  if (!Number.isInteger(parsed) || parsed <= 0) {
    ElMessage.error('页面 id 不合法')
    void router.replace('/page')
    return null
  }
  return parsed
}

async function loadPage(id: number): Promise<void> {
  loading.value = true
  try {
    const detail = await getPage(id)
    currentId.value = detail.id
    name.value = detail.name
    description.value = detail.description ?? ''
    status.value = detail.status
    canvas.value = { ...detail.canvas }
    components.value = detail.components.map((item) => ({
      ...item,
      props: { ...item.props },
      data: item.data
        ? { ...item.data, metrics: item.data.metrics.map((metric) => ({ ...metric })) }
        : null,
    }))
    version.value = detail.version
    selectedUid.value = null
    resetHistory()
    markClean()
    // 模板实例化留下的未绑定提示（无则空数组）
    loadUnresolvedBindings(detail.id)
    // 兜底：若提示已丢失（换浏览器/清缓存），仍按「data 存在但没有 datasetId」推断待重绑组件
    if (unresolvedBindings.value.length === 0) {
      const pending = pendingRebindBindings(components.value)
      if (pending.length > 0) {
        unresolvedBindings.value = pending
        saveUnresolvedBindings(detail.id, pending)
      }
    }
    void dataset.loadOptions()
    void dataset.ensureForComponents(components.value)
  } finally {
    loading.value = false
  }
}

function validateBeforeSave(): string | null {
  if (!name.value.trim()) {
    return '请输入页面名称'
  }
  if (name.value.trim().length > 64) {
    return '页面名称不能超过 64 个字符'
  }
  if (description.value.length > 255) {
    return '页面备注不能超过 255 个字符'
  }
  const uids = new Set<string>()
  for (const item of components.value) {
    if (uids.has(item.uid)) {
      return `组件编号重复：${item.uid}`
    }
    uids.add(item.uid)
  }
  for (const item of components.value) {
    const data = item.data
    if (!data || !data.datasetId) {
      continue
    }
    if (item.compType !== 'STAT' && !data.dimensionField) {
      return `组件「${item.name}」请选择维度字段`
    }
    if (data.metrics.length === 0) {
      return `组件「${item.name}」请至少添加一个指标`
    }
  }
  return null
}

function buildPayload(): PagePayload {
  return {
    name: name.value.trim(),
    description: description.value.trim() ? description.value.trim() : null,
    status: status.value,
    canvas: { ...canvas.value },
    components: components.value.map((item, index) => ({
      uid: item.uid,
      compType: item.compType,
      name: item.name,
      x: Math.round(item.x),
      y: Math.round(item.y),
      w: Math.round(item.w),
      h: Math.round(item.h),
      zIndex: index + 1,
      props: item.props,
      data: item.data,
    })),
    version: version.value,
  }
}

/** 409 冲突：询问是否放弃本地编辑并刷新 */
async function handleVersionConflict(): Promise<void> {
  try {
    await ElMessageBox.confirm(
      '页面已被其他人修改，是否刷新？刷新会丢失当前未保存的修改。',
      '保存冲突',
      {
        confirmButtonText: '刷新页面',
        cancelButtonText: '保留本地编辑',
        type: 'warning',
      },
    )
    if (currentId.value !== null) {
      await loadPage(currentId.value)
      ElMessage.success('已刷新为最新版本')
    }
  } catch {
    // 用户选择保留本地编辑：不刷新，提示可手动复制内容后合并
    ElMessage.info('已保留本地编辑，请复制需要的内容后手动合并')
  }
}

async function handleSave(): Promise<void> {
  if (!canSave.value) {
    ElMessage.warning('当前账号没有保存页面的权限')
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
      const detail = await createPage(buildPayload())
      currentId.value = detail.id
      version.value = detail.version
      components.value = detail.components.map((item) => ({
        ...item,
        props: { ...item.props },
        data: item.data
          ? { ...item.data, metrics: item.data.metrics.map((metric) => ({ ...metric })) }
          : null,
      }))
      selectedUid.value = null
      // 先更新基线再切换路由，避免离开守卫把「新建成功」当成未保存修改
      resetHistory()
      markClean()
      await router.replace(`/designer/${detail.id}`)
      ElMessage.success('页面已创建')
    } else {
      const detail = await updatePage(currentId.value as number, buildPayload())
      if (detail && typeof detail.version === 'number') {
        version.value = detail.version
      }
      markClean()
      ElMessage.success('保存成功')
    }
  } catch (error) {
    if (isPageVersionConflict(error)) {
      await handleVersionConflict()
    }
  } finally {
    saving.value = false
  }
}

function goBack(): void {
  void router.push('/page')
}

function goPreview(): void {
  if (isDirty.value) {
    ElMessage.warning('请先保存页面后再预览')
    return
  }
  if (currentId.value === null) {
    ElMessage.warning('请先保存页面后再预览')
    return
  }
  void router.push(`/designer/${currentId.value}/preview`)
}

/* ------------------------------ 生命周期 ------------------------------ */

let keyboardBound = false

onMounted(() => {
  const id = parsePageId()
  if (id !== null) {
    void loadPage(id)
  } else {
    void dataset.loadOptions()
    unresolvedBindings.value = []
    resetHistory()
    markClean()
  }
  window.addEventListener('keydown', handleKeyDown)
  keyboardBound = true
})

onBeforeUnmount(() => {
  detach()
  if (keyboardBound) {
    window.removeEventListener('keydown', handleKeyDown)
    keyboardBound = false
  }
})

onBeforeRouteLeave(async () => {
  if (!isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm('当前页面有未保存的修改，确定离开吗？', '提示', {
      confirmButtonText: '离开',
      cancelButtonText: '继续编辑',
      type: 'warning',
    })
    return true
  } catch {
    return false
  }
})
</script>

<template>
  <div v-loading="loading" class="designer">
    <header class="designer__toolbar">
      <div class="designer__toolbar-group">
        <el-button :icon="Back" @click="goBack">返回列表</el-button>
        <el-input v-model="name" class="designer__name-input" maxlength="64" placeholder="页面名称" />
        <el-tag :type="isDirty ? 'warning' : 'success'" size="small" disable-transitions>
          {{ isDirty ? '未保存' : '已保存' }}
        </el-tag>
        <el-button :icon="Setting" @click="openSettings">页面设置</el-button>
      </div>
      <div class="designer__toolbar-group">
        <button type="button" class="designer__scale" title="点击恢复适应窗口" @click="resetZoom">
          <el-icon><FullScreen /></el-icon>
          <span>{{ zoomPercent }}%</span>
        </button>
        <el-button size="small" @click="resetZoom">适应窗口</el-button>
        <el-button size="small" @click="zoomToHundred">100%</el-button>
        <el-button :icon="RefreshLeft" :disabled="!canUndo" @click="undo">撤销</el-button>
        <el-button :icon="RefreshRight" :disabled="!canRedo" @click="redo">重做</el-button>
        <el-button v-if="canUseTemplate" :icon="Collection" @click="openPageTemplate">
          存为模板
        </el-button>
        <el-button :icon="View" :disabled="!canPreview" @click="goPreview">预览</el-button>
        <el-button type="primary" :icon="Check" :loading="saving" :disabled="!canSave" @click="handleSave">
          保存
        </el-button>
      </div>
    </header>

    <!-- 从模板创建页面后，未匹配到数据集的组件提示（重新绑定后自动消失） -->
    <el-alert
      v-if="unresolved.length > 0"
      class="designer__unresolved"
      type="warning"
      show-icon
      :title="unresolvedText"
      @close="dismissUnresolved"
    >
      <template #default>
        <span class="designer__unresolved-extra">
          红点标记的组件需要重新选择数据集；选择后将自动更新绑定并移除提示。
        </span>
      </template>
    </el-alert>

    <div class="designer__body">
      <DesignerLibrary @pick="addComponent" @dragstart="onLibraryDragStart" />

      <DesignerCanvas
        :components="sortedComponents"
        :selected-uid="selectedUid"
        :stage-style="stageStyle"
        :canvas-style="canvasStyle"
        :resize-handles="resizeHandles"
        :item-style="itemStyle"
        :rows-for="dataset.rowsFor"
        :columns-for="dataset.columnsFor"
        :unresolved-uids="unresolvedUids"
        @ready="handleCanvasReady"
        @select-none="clearSelection"
        @select="selectComponent"
        @move-start="beginMove"
        @resize-start="beginResize"
        @drop="onCanvasDrop"
      />

      <DesignerPropertyPanel
        :selected="selected"
        :canvas="canvas"
        :dataset-options="dataset.options.value"
        :fields-for="dataset.fieldsFor"
        :rows-for="dataset.rowsFor"
        :ensure-dataset="dataset.ensure"
        :refresh-dataset="dataset.refresh"
        :commit="commit"
        :can-save-template="canUseTemplate"
        @front="bringToFront"
        @back="sendToBack"
        @duplicate="duplicateSelected"
        @remove="removeSelected"
        @save-template="openComponentTemplate"
      />
    </div>

    <DesignerSettingsDialog
      v-model="settingsVisible"
      :name="name"
      :description="description"
      :status="status"
      :canvas="canvas"
      @apply="applySettings"
    />

    <!-- 存为模板（整页 / 选中组件） -->
    <TemplateSaveDialog
      v-model="templateVisible"
      :page-id="currentId"
      :page-name="name"
      :component-uid="templateComponentUid"
      :component-name="templateComponentName"
    />
  </div>
</template>
