<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { formatNumber } from '@/utils/format'

const userStore = useUserStore()
const chartRef = ref<HTMLDivElement>()
let chart: echarts.ECharts | null = null

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '凌晨好'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

const stats = [
  { label: '数据源', value: 12, unit: '个' },
  { label: '数据集', value: 36, unit: '个' },
  { label: '页面', value: 8, unit: '个' },
  { label: '今日访问', value: 1286, unit: '次' },
]

/** 图表配置：各模块近 7 天创建数量 */
function buildOption(): echarts.EChartsOption {
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['页面', '数据集'] },
    grid: { left: 40, right: 20, top: 48, bottom: 32 },
    xAxis: {
      type: 'category',
      data: ['周一', '周二', '周三', '周四', '周五', '周六', '周日'],
    },
    yAxis: { type: 'value', minInterval: 1 },
    series: [
      {
        name: '页面',
        type: 'bar',
        barMaxWidth: 32,
        itemStyle: { color: '#409eff' },
        data: [2, 3, 1, 4, 2, 0, 1],
      },
      {
        name: '数据集',
        type: 'bar',
        barMaxWidth: 32,
        itemStyle: { color: '#67c23a' },
        data: [1, 2, 2, 1, 3, 1, 0],
      },
    ],
  }
}

/** 窗口尺寸变化时重绘图表 */
function handleResize(): void {
  chart?.resize()
}

onMounted(() => {
  if (!chartRef.value) return
  chart = echarts.init(chartRef.value)
  chart.setOption(buildOption())
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div class="workbench">
    <el-card shadow="never" class="workbench__welcome">
      <h2 class="workbench__greeting">
        {{ greeting }}，{{ userStore.displayName }}
      </h2>
      <p class="workbench__desc">欢迎使用低代码平台，今天也来搭建一个页面吧。</p>
    </el-card>

    <el-row :gutter="16" class="workbench__stats">
      <el-col v-for="item in stats" :key="item.label" :xs="12" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-card__label">{{ item.label }}</div>
          <div class="stat-card__value">
            {{ formatNumber(item.value) }}
            <span class="stat-card__unit">{{ item.unit }}</span>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="workbench__chart-card">
      <template #header>
        <span>近 7 天创建统计</span>
      </template>
      <div ref="chartRef" class="workbench__chart"></div>
    </el-card>
  </div>
</template>

<style scoped>
.workbench {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.workbench__greeting {
  font-size: 20px;
  font-weight: 600;
}

.workbench__desc {
  margin-top: 8px;
  color: var(--app-text-secondary);
}

.workbench__stats {
  row-gap: 16px;
}

.stat-card__label {
  font-size: 13px;
  color: var(--app-text-secondary);
}

.stat-card__value {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 600;
  color: var(--app-text);
}

.stat-card__unit {
  margin-left: 4px;
  font-size: 13px;
  font-weight: 400;
  color: var(--app-text-secondary);
}

.workbench__chart {
  width: 100%;
  height: 320px;
}
</style>
