<script setup lang="ts">
import { computed } from 'vue'
import type { DatasetPreviewColumn, PageComponent } from '@/types/api'
import { aggregateRows } from '@/utils/designer'
import { getRenderer } from './renderers'

/**
 * 组件渲染器：只做「按 compType 分发」与空态展示。
 * 具体绘制逻辑在 renderers/ 目录下，按类型一一对应。
 * 设计器画布、预览页、查看端共用。
 */
const props = withDefaults(
  defineProps<{
    component: PageComponent
    /** 该组件绑定数据集的预览行；undefined 表示尚未加载 */
    rows?: Record<string, unknown>[]
    /** 该组件绑定数据集的预览列 */
    columns?: DatasetPreviewColumn[]
  }>(),
  { rows: undefined, columns: () => [] },
)

/** 数据绑定是否完整（图表/表格需要维度，指标卡只需指标） */
const hasBinding = computed(() => {
  const data = props.component.data
  if (!data || !data.datasetId || data.metrics.length === 0) {
    return false
  }
  if (props.component.compType === 'STAT') {
    return true
  }
  return Boolean(data.dimensionField)
})

const dataReady = computed(() => Array.isArray(props.rows))

const chartHasData = computed(() => {
  const data = props.component.data
  if (!hasBinding.value || !data || !props.rows) {
    return false
  }
  return aggregateRows(props.rows, data.dimensionField, data.metrics).categories.length > 0
})

const isChart = computed(
  () =>
    props.component.compType === 'BAR' ||
    props.component.compType === 'LINE' ||
    props.component.compType === 'PIE',
)

/** 是否需要渲染具体组件；false 时显示占位文案 */
const renderable = computed(() => {
  const type = props.component.compType
  if (isChart.value) {
    return chartHasData.value
  }
  if (type === 'TABLE') {
    return (
      hasBinding.value &&
      (props.columns?.length ?? 0) > 0 &&
      (props.rows?.length ?? 0) > 0
    )
  }
  if (type === 'TEXT' || type === 'IMAGE') {
    return true
  }
  if (type === 'STAT') {
    return hasBinding.value && dataReady.value
  }
  return false
})

const renderer = computed(() => (renderable.value ? getRenderer(props.component.compType) : null))

const placeholderText = computed(() => {
  if (props.component.compType === 'TEXT' || props.component.compType === 'IMAGE') {
    return ''
  }
  if (!hasBinding.value) {
    return '未绑定数据'
  }
  if (!dataReady.value) {
    return '数据加载中…'
  }
  return '暂无数据'
})
</script>

<template>
  <div class="renderer">
    <component
      :is="renderer"
      v-if="renderer"
      :component="component"
      :rows="rows"
      :columns="columns"
    />
    <div v-else-if="placeholderText" class="renderer__placeholder">
      <span class="renderer__placeholder-text">{{ placeholderText }}</span>
    </div>
  </div>
</template>

<style scoped>
.renderer {
  width: 100%;
  height: 100%;
  min-width: 0;
  min-height: 0;
  position: relative;
  overflow: hidden;
  box-sizing: border-box;
}

.renderer__placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px dashed rgba(120, 150, 190, 0.35);
  border-radius: 4px;
  box-sizing: border-box;
}

.renderer__placeholder-text {
  color: #7f93b3;
  font-size: 12px;
}
</style>
