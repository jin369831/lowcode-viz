<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import ComponentRenderer from '@/components/designer/ComponentRenderer.vue'
import type { CanvasConfig, DatasetPreviewColumn, PageComponent } from '@/types/api'
import { useWheelZoom } from '@/composables/useWheelZoom'
import { computeFitScale } from '@/utils/view'
import { previewCacheKey } from '@/utils/componentFilter'

/**
 * 只读页面渲染器（P0 四期 + P1 缩放）：公开查看端 / 大屏预览 / 版本快照共用。
 * - 画布按设计稿尺寸（默认 1920×1080）绝对定位，外层按容器等比缩放；
 * - 传入 zoomable 后支持滚轮缩放（10% ~ 300%），以光标为锚点；
 * - 组件只读渲染，复用设计器的 ComponentRenderer（ECharts option 构建不重复实现）；
 * - 没有组件时显示「该页面暂无内容」占位。
 */
const props = withDefaults(
  defineProps<{
    /** 画布配置 */
    canvas: CanvasConfig
    /** 页面组件（只读） */
    components: readonly PageComponent[]
    /** 取数缓存键（`datasetId` 或 `datasetId|过滤签名`）-> 行数据；缺省时组件显示「数据加载中…」 */
    rows?: Record<string, Record<string, unknown>[]> | undefined
    /** 取数缓存键 -> 列定义（表格组件用） */
    columns?: Record<string, DatasetPreviewColumn[]> | undefined
    /** 是否正在取数（用于区分「加载中」与「暂无数据」） */
    loading?: boolean
    /** 空态文案 */
    emptyText?: string
    /** 额外留白（px） */
    padding?: number
    /** 是否启用滚轮缩放（查看端 / 大屏开启） */
    zoomable?: boolean
  }>(),
  {
    rows: undefined,
    columns: undefined,
    loading: false,
    emptyText: '该页面暂无内容',
    padding: 0,
    zoomable: false,
  },
)

const emit = defineEmits<{
  /** 实际缩放比例变化（0.1 ~ 3），供查看页显示百分比 */
  'scale-change': [scale: number]
}>()

const wrapRef = ref<HTMLElement | null>(null)
const viewport = ref({ width: 0, height: 0 })
let observer: ResizeObserver | null = null

/** 适应窗口比例：只缩小不放大，保证画布完整可见 */
const fitScale = computed(() => computeFitScale(props.canvas, viewport.value))

/** 滚轮缩放：基础比例取适应窗口比例，范围 10% ~ 300% */
const wheel = useWheelZoom({ getBaseScale: () => fitScale.value })

/** 当前实际比例：开启缩放时取滚轮缩放比例，否则固定适应窗口 */
const scale = computed(() => (props.zoomable ? wheel.scale.value : fitScale.value))

/** 外层占位尺寸（缩放后的画布大小），用于居中 */
const stageStyle = computed(() => ({
  width: `${Math.max(1, props.canvas.width * scale.value)}px`,
  height: `${Math.max(1, props.canvas.height * scale.value)}px`,
}))

/** 画布本体：按设计稿尺寸渲染，再用 transform 缩放 */
const canvasStyle = computed(() => ({
  width: `${props.canvas.width}px`,
  height: `${props.canvas.height}px`,
  background: props.canvas.background,
  transform: `scale(${scale.value})`,
}))

watch(scale, (value) => emit('scale-change', value), { immediate: true })

function itemStyle(component: PageComponent): Record<string, string> {
  return {
    left: `${component.x}px`,
    top: `${component.y}px`,
    width: `${component.w}px`,
    height: `${component.h}px`,
    zIndex: String(component.zIndex),
  }
}

/**
 * 组件取数键：P1 组件过滤后同一数据集可能有多种过滤条件，
 * 用「数据集 + 过滤签名」定位缓存；未带过滤时键为 `${id}|`。
 */
/**
 * 组件的取数缓存键候选：
 * - 公开查看端按组件 uid 取数（服务端按快照过滤），缓存键为 `${datasetId}|uid:${uid}`
 * - 登录态按「数据集 + 过滤签名」缓存，同数据集不同条件互不覆盖
 * 渲染时按优先级取第一个已加载的键。
 */
function cacheKeysOf(component: PageComponent): string[] {
  const datasetId = component.data?.datasetId
  if (!datasetId) {
    return []
  }
  const keys: string[] = []
  if (component.uid) {
    keys.push(`${datasetId}|uid:${component.uid}`)
  }
  keys.push(previewCacheKey(datasetId, component.data?.filters))
  keys.push(String(datasetId))
  return keys
}

/** 组件的数据行：未绑定时给 undefined（渲染器内部会忽略） */
function rowsFor(component: PageComponent): Record<string, unknown>[] | undefined {
  const keys = cacheKeysOf(component)
  if (keys.length === 0) {
    return undefined
  }
  for (const key of keys) {
    const loaded = props.rows?.[key]
    if (loaded) {
      return loaded
    }
  }
  // 取数尚未完成时保持「加载中」；完成后即使为空也返回空数组，显示「暂无数据」
  return props.loading ? undefined : []
}

function columnsFor(component: PageComponent): DatasetPreviewColumn[] {
  for (const key of cacheKeysOf(component)) {
    const loaded = props.columns?.[key]
    if (loaded) {
      return loaded
    }
  }
  return []
}

function measure(): void {
  const el = wrapRef.value
  if (!el) {
    return
  }
  const rect = el.getBoundingClientRect()
  viewport.value = { width: rect.width, height: rect.height }
}

/** 恢复适应窗口（查看页点击百分比时调用） */
function resetZoom(): void {
  wheel.reset()
}

/** 缩放到指定比例（例如 100%） */
function zoomTo(scaleValue: number): void {
  wheel.zoomTo(scaleValue)
}

/** 挂载 / 卸载滚轮监听（仅在 zoomable 时） */
function syncWheelListener(): void {
  if (props.zoomable) {
    wheel.attach(wrapRef.value)
  } else {
    wheel.detach()
  }
}

watch(
  () => props.zoomable,
  () => syncWheelListener(),
)

onMounted(() => {
  measure()
  if (typeof ResizeObserver !== 'undefined' && wrapRef.value) {
    observer = new ResizeObserver((entries) => {
      const rect = entries[0]?.contentRect
      if (rect) {
        viewport.value = { width: rect.width, height: rect.height }
      }
    })
    observer.observe(wrapRef.value)
  }
  syncWheelListener()
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
})

defineExpose({ resetZoom, zoomTo })
</script>

<template>
  <div
    ref="wrapRef"
    class="page-renderer"
    :class="{ 'page-renderer--zoomable': props.zoomable }"
    :style="{ padding: `${props.padding}px` }"
  >
    <div class="page-renderer__shell">
      <div class="page-renderer__stage" :style="stageStyle">
        <div class="page-renderer__canvas" :style="canvasStyle">
          <div
            v-for="component in props.components"
            :key="component.uid"
            class="page-renderer__item"
            :style="itemStyle(component)"
          >
            <ComponentRenderer
              :component="component"
              :rows="rowsFor(component)"
              :columns="columnsFor(component)"
            />
          </div>
          <div v-if="props.components.length === 0" class="page-renderer__empty">
            {{ props.emptyText }}
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page-renderer {
  box-sizing: border-box;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  overflow: hidden;
}

/* 开启缩放后允许滚动：内容比视口大时可拖动滚动条查看 */
.page-renderer--zoomable {
  overflow: auto;
  scrollbar-width: thin;
}

.page-renderer__shell {
  display: flex;
  align-items: center;
  justify-content: center;
  margin: auto;
}

.page-renderer__stage {
  position: relative;
  flex: none;
  overflow: hidden;
}

.page-renderer__canvas {
  position: absolute;
  top: 0;
  left: 0;
  transform-origin: top left;
  overflow: hidden;
}

.page-renderer__item {
  position: absolute;
}

.page-renderer__empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(255, 255, 255, 0.55);
  font-size: 14px;
  letter-spacing: 1px;
}
</style>
