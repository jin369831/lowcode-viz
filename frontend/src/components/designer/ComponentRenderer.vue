<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { DatasetPreviewColumn, PageComponent } from '@/types/api'
import {
  MAX_PREVIEW_ROWS,
  aggregateRows,
  buildChartOption,
  buildTableColumns,
  computeStatValue,
  formatStatValue,
  readBoolean,
  readNumber,
  readString,
} from '@/utils/designer'

/**
 * 组件渲染器：按 compType 渲染图表 / 表格 / 文本 / 图片 / 指标卡。
 * 设计器画布与预览页共用；只负责「画」，不含拖拽与选中逻辑。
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

type RenderMode = 'chart' | 'table' | 'text' | 'image' | 'stat' | 'placeholder'

const chartRef = ref<HTMLDivElement | null>(null)
let chart: echarts.ECharts | null = null
let resizeObserver: ResizeObserver | null = null

const comp = computed(() => props.component)
const isChart = computed(
  () => comp.value.compType === 'BAR' || comp.value.compType === 'LINE' || comp.value.compType === 'PIE',
)

/** 数据绑定是否完整（图表/表格需要维度，指标卡只需指标） */
const hasBinding = computed(() => {
  const data = comp.value.data
  if (!data || !data.datasetId || data.metrics.length === 0) {
    return false
  }
  if (comp.value.compType === 'STAT') {
    return true
  }
  return Boolean(data.dimensionField)
})

const dataReady = computed(() => Array.isArray(props.rows))

const aggregated = computed(() => {
  const data = comp.value.data
  if (!hasBinding.value || !data || !props.rows) {
    return null
  }
  return aggregateRows(props.rows, data.dimensionField, data.metrics)
})

const hasChartData = computed(() => (aggregated.value?.categories.length ?? 0) > 0)

const placeholderText = computed(() => {
  if (!hasBinding.value) {
    return comp.value.compType === 'TEXT' || comp.value.compType === 'IMAGE' ? '' : '未绑定数据'
  }
  if (!dataReady.value) {
    return '数据加载中…'
  }
  return '暂无数据'
})

const mode = computed<RenderMode>(() => {
  const type = comp.value.compType
  if (type === 'BAR' || type === 'LINE' || type === 'PIE') {
    return hasChartData.value ? 'chart' : 'placeholder'
  }
  if (type === 'TABLE') {
    return hasBinding.value && (props.columns?.length ?? 0) > 0 && (props.rows?.length ?? 0) > 0
      ? 'table'
      : 'placeholder'
  }
  if (type === 'TEXT') return 'text'
  if (type === 'IMAGE') return 'image'
  if (type === 'STAT') {
    return hasBinding.value && dataReady.value ? 'stat' : 'placeholder'
  }
  return 'placeholder'
})

/* ------------------------------ 表格 ------------------------------ */
const tableLimit = computed(() =>
  Math.min(
    props.component.data?.limit ?? MAX_PREVIEW_ROWS,
    MAX_PREVIEW_ROWS,
  ),
)

const tableColumns = computed(() => buildTableColumns(props.columns ?? []))

const tableRows = computed(() => (props.rows ?? []).slice(0, tableLimit.value))

const showHeader = computed(() => readBoolean(comp.value.props, 'showHeader', true))
const stripe = computed(() => readBoolean(comp.value.props, 'stripe', true))

function cellText(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '-'
  }
  if (value instanceof Date) {
    return value.toISOString().slice(0, 10)
  }
  if (typeof value === 'object') {
    return JSON.stringify(value)
  }
  return String(value)
}

/* ------------------------------ 文本 / 图片 / 指标卡 ------------------------------ */
const textStyle = computed(() => ({
  fontSize: `${readNumber(comp.value.props, 'fontSize', 20)}px`,
  color: readString(comp.value.props, 'color', '#ffffff'),
  fontWeight: readBoolean(comp.value.props, 'bold', false) ? 700 : 400,
  textAlign: readString(comp.value.props, 'align', 'left') as 'left' | 'center' | 'right',
}))

const imageUrl = computed(() => readString(comp.value.props, 'url', ''))
const imageFit = computed(() => (readString(comp.value.props, 'fit', 'cover') === 'contain' ? 'contain' : 'cover'))

const statValue = computed(() => {
  const data = comp.value.data
  if (!data || !props.rows || data.metrics.length === 0) {
    return null
  }
  return formatStatValue(
    computeStatValue(props.rows, data.metrics[0]),
    readNumber(comp.value.props, 'precision', 0),
  )
})

const statColor = computed(() => readString(comp.value.props, 'color', '#36cfc9'))

/* ------------------------------ ECharts 生命周期 ------------------------------ */
function applyOption(): void {
  if (!chart) {
    return
  }
  if (!isChart.value || !aggregated.value || !hasChartData.value) {
    chart.clear()
    return
  }
  const option = buildChartOption(comp.value.compType, comp.value.props, aggregated.value)
  if (option) {
    chart.setOption(option, true)
  }
}

function initChart(): void {
  const el = chartRef.value
  if (!el || chart) {
    return
  }
  chart = echarts.init(el, undefined, { renderer: 'canvas' })
  applyOption()
  resizeObserver = new ResizeObserver(() => {
    chart?.resize()
  })
  resizeObserver.observe(el)
}

function disposeChart(): void {
  resizeObserver?.disconnect()
  resizeObserver = null
  chart?.dispose()
  chart = null
}

onMounted(() => {
  if (isChart.value) {
    void nextTick(initChart)
  }
})

// 选中其他组件、数据或样式变化时重新渲染；切换为占位时销毁实例避免空 canvas
watch(
  () => [mode.value, comp.value.uid] as const,
  ([nextMode]) => {
    if (nextMode === 'chart') {
      void nextTick(initChart)
    } else {
      disposeChart()
    }
  },
)

watch([aggregated, () => comp.value.props], () => {
  if (mode.value === 'chart') {
    void nextTick(() => {
      initChart()
      applyOption()
    })
  }
}, { deep: true })

onBeforeUnmount(disposeChart)

const titleText = computed(() => readString(comp.value.props, 'title', ''))
const statPrefix = computed(() => readString(comp.value.props, 'prefix', ''))
const statUnit = computed(() => readString(comp.value.props, 'unit', ''))
const textContent = computed(() => readString(comp.value.props, 'content', ''))
</script>

<template>
  <div class="renderer">
    <div v-if="mode === 'chart'" ref="chartRef" class="renderer__chart" />

    <div v-else-if="mode === 'table'" class="renderer__table-wrap">
      <div v-if="titleText" class="renderer__title">{{ titleText }}</div>
      <table class="renderer__table">
        <thead v-if="showHeader">
          <tr>
            <th v-for="column in tableColumns" :key="column.prop">{{ column.label }}</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="(row, index) in tableRows"
            :key="index"
            :class="{ 'is-striped': stripe && index % 2 === 1 }"
          >
            <td v-for="column in tableColumns" :key="column.prop">
              {{ cellText(row[column.prop]) }}
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-else-if="mode === 'text'" class="renderer__text" :style="textStyle">
      {{ textContent }}
    </div>

    <div v-else-if="mode === 'image'" class="renderer__image">
      <img v-if="imageUrl" :src="imageUrl" alt="图片组件" :style="{ objectFit: imageFit }" />
      <span v-else class="renderer__placeholder-text">未配置图片地址</span>
    </div>

    <div v-else-if="mode === 'stat'" class="renderer__stat">
      <div v-if="titleText" class="renderer__stat-title">{{ titleText }}</div>
      <div class="renderer__stat-value" :style="{ color: statColor }">
        <span v-if="statPrefix" class="renderer__stat-prefix">{{ statPrefix }}</span>
        {{ statValue }}
        <span v-if="statUnit" class="renderer__stat-unit">{{ statUnit }}</span>
      </div>
    </div>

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

.renderer__chart {
  width: 100%;
  height: 100%;
}

.renderer__table-wrap {
  width: 100%;
  height: 100%;
  overflow: auto;
  padding: 8px 10px;
  box-sizing: border-box;
}

.renderer__title {
  margin-bottom: 8px;
  color: #eaf2ff;
  font-size: 14px;
  font-weight: 500;
}

.renderer__table {
  width: 100%;
  border-collapse: collapse;
  color: #d6e2f5;
  font-size: 12px;
}

.renderer__table th,
.renderer__table td {
  padding: 6px 8px;
  border-bottom: 1px solid rgba(120, 150, 190, 0.22);
  text-align: left;
  white-space: nowrap;
}

.renderer__table th {
  color: #9fb4d4;
  font-weight: 500;
  background: rgba(59, 130, 246, 0.08);
}

.renderer__table tbody tr.is-striped {
  background: rgba(120, 150, 190, 0.08);
}

.renderer__text {
  width: 100%;
  height: 100%;
  padding: 8px 12px;
  box-sizing: border-box;
  white-space: pre-wrap;
  word-break: break-word;
  overflow: hidden;
  line-height: 1.5;
}

.renderer__image {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.renderer__image img {
  width: 100%;
  height: 100%;
  display: block;
}

.renderer__stat {
  width: 100%;
  height: 100%;
  padding: 12px 16px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 8px;
}

.renderer__stat-title {
  color: #9fb4d4;
  font-size: 13px;
}

.renderer__stat-value {
  font-size: 30px;
  font-weight: 600;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.renderer__stat-prefix {
  font-size: 16px;
  margin-right: 4px;
}

.renderer__stat-unit {
  font-size: 14px;
  margin-left: 6px;
  color: #9fb4d4;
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
