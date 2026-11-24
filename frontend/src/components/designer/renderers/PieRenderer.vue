<script setup lang="ts">
import { useChartCanvas } from './useChartCanvas'
import type { DatasetPreviewColumn, PageComponent } from '@/types/api'

/** 饼图：donut / showLabel 属性由 buildPieOption 处理 */
const props = withDefaults(
  defineProps<{
    component: PageComponent
    rows?: Record<string, unknown>[]
    columns?: DatasetPreviewColumn[]
  }>(),
  { rows: undefined, columns: () => [] },
)

const { chartRef } = useChartCanvas(
  'PIE',
  () => props.component,
  () => props.rows,
)
</script>

<template>
  <div ref="chartRef" class="renderer__chart" />
</template>

<style scoped>
.renderer__chart {
  width: 100%;
  height: 100%;
}
</style>
