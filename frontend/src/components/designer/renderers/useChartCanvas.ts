import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { aggregateRows, buildChartOption } from '@/utils/designer'
import type { ComponentType, PageComponent } from '@/types/api'

/**
 * 图表类渲染器共用的 ECharts 生命周期：
 * 初始化、按聚合结果重绘、容器尺寸变化自适应、卸载时销毁。
 *
 * BAR / LINE / PIE 各自只负责传入类型与占位/样式差异。
 */
export function useChartCanvas(
  type: ComponentType,
  getComponent: () => PageComponent,
  getRows: () => Record<string, unknown>[] | undefined,
) {
  const chartRef = ref<HTMLDivElement | null>(null)
  let chart: echarts.ECharts | null = null
  let resizeObserver: ResizeObserver | null = null

  /** 按维度聚合后的数据（无绑定 / 无数据时为 null） */
  const aggregated = computed(() => {
    const component = getComponent()
    const data = component.data
    const rows = getRows()
    if (!data || !rows) {
      return null
    }
    return aggregateRows(rows, data.dimensionField, data.metrics)
  })

  const hasData = computed(() => (aggregated.value?.categories.length ?? 0) > 0)

  function applyOption(): void {
    if (!chart) {
      return
    }
    if (!aggregated.value || !hasData.value) {
      chart.clear()
      return
    }
    const option = buildChartOption(type, getComponent().props, aggregated.value)
    if (option) {
      chart.setOption(option, true)
    }
  }

  function initChart(): void {
    const element = chartRef.value
    if (!element || chart) {
      return
    }
    chart = echarts.init(element, undefined, { renderer: 'canvas' })
    applyOption()
    resizeObserver = new ResizeObserver(() => {
      chart?.resize()
    })
    resizeObserver.observe(element)
  }

  function disposeChart(): void {
    resizeObserver?.disconnect()
    resizeObserver = null
    chart?.dispose()
    chart = null
  }

  onMounted(() => {
    void nextTick(initChart)
  })

  watch([aggregated, () => getComponent().props], () => {
    void nextTick(() => {
      initChart()
      applyOption()
    })
  }, { deep: true })

  onBeforeUnmount(disposeChart)

  return { chartRef, aggregated, hasData }
}
