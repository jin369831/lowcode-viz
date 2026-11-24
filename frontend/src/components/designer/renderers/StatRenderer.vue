<script setup lang="ts">
import { computed } from 'vue'
import { computeStatValue, formatStatValue, readNumber, readString } from '@/utils/designer'
import type { PageComponent } from '@/types/api'

/** 指标卡：取第一个指标的聚合值，支持前缀 / 单位 / 精度 / 数值颜色 */
const props = withDefaults(
  defineProps<{
    component: PageComponent
    rows?: Record<string, unknown>[]
  }>(),
  { rows: undefined },
)

const statValue = computed(() => {
  const data = props.component.data
  if (!data || !props.rows || data.metrics.length === 0) {
    return null
  }
  return formatStatValue(
    computeStatValue(props.rows, data.metrics[0]),
    readNumber(props.component.props, 'precision', 0),
  )
})

const titleText = computed(() => readString(props.component.props, 'title', ''))
const statPrefix = computed(() => readString(props.component.props, 'prefix', ''))
const statUnit = computed(() => readString(props.component.props, 'unit', ''))
const statColor = computed(() => readString(props.component.props, 'color', '#36cfc9'))
</script>

<template>
  <div class="renderer__stat">
    <div v-if="titleText" class="renderer__stat-title">{{ titleText }}</div>
    <div class="renderer__stat-value" :style="{ color: statColor }">
      <span v-if="statPrefix" class="renderer__stat-prefix">{{ statPrefix }}</span>
      {{ statValue }}
      <span v-if="statUnit" class="renderer__stat-unit">{{ statUnit }}</span>
    </div>
  </div>
</template>

<style scoped>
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
</style>
