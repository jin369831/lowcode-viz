<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import ComponentRenderer from '@/components/designer/ComponentRenderer.vue'
import type { CanvasConfig, DatasetPreviewColumn, PageComponent } from '@/types/api'
import { computeFitScale } from '@/utils/view'

/**
 * 只读页面渲染器（P0 四期）：公开查看端 / 大屏预览 / 版本快照共用。
 * - 画布按设计稿尺寸（默认 1920×1080）绝对定位，外层按容器等比缩放并居中；
 * - 组件只读渲染，复用设计器的 ComponentRenderer（ECharts option 构建不重复实现）；
 * - 没有组件时显示「该页面暂无内容」占位。
 */
const props = withDefaults(
  defineProps<{
    /** 画布配置 */
    canvas: CanvasConfig
    /** 页面组件（只读） */
    components: readonly PageComponent[]
    /** 数据集 id -> 行数据；缺省时组件显示「数据加载中…」 */
    rows?: Record<number, Record<string, unknown>[]> | undefined
    /** 数据集 id -> 列定义（表格组件用） */
    columns?: Record<number, DatasetPreviewColumn[]> | undefined
    /** 是否正在取数（用于区分「加载中」与「暂无数据」） */
    loading?: boolean
    /** 空态文案 */
    emptyText?: string
    /** 额外留白（px） */
    padding?: number
  }>(),
  {
    rows: undefined,
    columns: undefined,
    loading: false,
    emptyText: '该页面暂无内容',
    padding: 0,
  },
)

const wrapRef = ref<HTMLElement | null>(null)
const viewport = ref({ width: 0, height: 0 })
let observer: ResizeObserver | null = null

/** 等比缩放比例：只缩小不放大，保证画布完整可见 */
const scale = computed(() => computeFitScale(props.canvas, viewport.value))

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

function itemStyle(component: PageComponent): Record<string, string> {
  return {
    left: `${component.x}px`,
    top: `${component.y}px`,
    width: `${component.w}px`,
    height: `${component.h}px`,
    zIndex: String(component.zIndex),
  }
}

/** 组件的数据行：未绑定时给 undefined（渲染器内部会忽略） */
function rowsFor(component: PageComponent): Record<string, unknown>[] | undefined {
  const datasetId = component.data?.datasetId
  if (!datasetId) {
    return undefined
  }
  const loaded = props.rows?.[datasetId]
  if (loaded) {
    return loaded
  }
  // 取数尚未完成时保持「加载中」；完成后即使为空也返回空数组，显示「暂无数据」
  return props.loading ? undefined : []
}

function columnsFor(component: PageComponent): DatasetPreviewColumn[] {
  const datasetId = component.data?.datasetId
  if (!datasetId) {
    return []
  }
  return props.columns?.[datasetId] ?? []
}

function measure(): void {
  const el = wrapRef.value
  if (!el) {
    return
  }
  const rect = el.getBoundingClientRect()
  viewport.value = { width: rect.width, height: rect.height }
}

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
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
})
</script>

<template>
  <div ref="wrapRef" class="page-renderer" :style="{ padding: `${props.padding}px` }">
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

.page-renderer__shell {
  display: flex;
  align-items: center;
  justify-content: center;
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
