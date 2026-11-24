<script setup lang="ts">
import { useChartCanvas } from './useChartCanvas'
import type { DatasetPreviewColumn, PageComponent } from '@/types/api'

/** 折线图：smooth / area 属性由 buildLineOption 处理 */
const props = withDefaults(
  defineProps<{
    component: PageComponent
    rows?: Record<string, unknown>[]
    columns?: DatasetPreviewColumn[]
  }>(),
  { rows: undefined, columns: () => [] },
)

const { chartRef } = useChartCanvas(
  'LINE',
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
