<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import {
  Collection,
  DataAnalysis,
  Files,
  Plus,
  Refresh,
  Shop,
  TrendCharts,
} from '@element-plus/icons-vue'
import { getWorkbenchSummary } from '@/api/workbench'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import { formatNumber } from '@/utils/format'
import {
  buildStatCards,
  buildTrendOption,
  formatUpdateTime,
  isEmptySummary,
  normalizeTrend,
  statusText,
} from '@/utils/workbench'
import type { WorkbenchSummary } from '@/types/api'

/**
 * 工作台：真实统计 + 近 7 天新建趋势 + 最近编辑页面 / 数据集 + 快捷入口。
 * 接口失败或后端未就绪时降级为空态（不阻塞页面），并提供重试。
 */
const router = useRouter()
const userStore = useUserStore()

const loading = ref(true)
const error = ref('')
const summary = ref<WorkbenchSummary | null>(null)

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

/** 4 张统计卡：数据源 / 数据集 / 页面 / 分享 */
const statCards = computed(() => buildStatCards(summary.value?.counts))

/** 趋势数据：缺失日期补 0，最多保留 7 天 */
const trend = computed(() => normalizeTrend(summary.value?.trend))

const recentPages = computed(() => summary.value?.recentPages ?? [])
const recentDatasets = computed(() => summary.value?.recentDatasets ?? [])

/** 有任意数据即视为非空；全空时展示新建引导 */
const empty = computed(() => !loading.value && !error.value && isEmptySummary(summary.value))

const canAddDatasource = computed(() => hasPerm(userStore.permissions, 'datasource:add'))
const canAddDataset = computed(() => hasPerm(userStore.permissions, 'dataset:add'))
const canAddPage = computed(() => hasPerm(userStore.permissions, 'page:add'))
const canViewTemplate = computed(() => hasPerm(userStore.permissions, 'template:list'))

/** 快捷入口：按权限码显示 */
const quickActions = computed(() => {
  const actions: Array<{ key: string; label: string; icon: Component; run: () => void }> = []
  if (canAddDatasource.value) {
    actions.push({
      key: 'datasource',
      label: '新建数据源',
      icon: DataAnalysis,
      run: () => void router.push('/datasource'),
    })
  }
  if (canAddDataset.value) {
    actions.push({
      key: 'dataset',
      label: '新建数据集',
      icon: Collection,
      run: () => void router.push('/dataset/new/edit'),
    })
  }
  if (canAddPage.value) {
    actions.push({
      key: 'page',
      label: '新建页面',
      icon: Files,
      run: () => void router.push('/designer/new'),
    })
  }
  if (canViewTemplate.value) {
    actions.push({
      key: 'template',
      label: '模板市场',
      icon: Shop,
      run: () => void router.push('/template'),
    })
  }
  return actions
})

/** 加载概览数据；失败只记录错误文案，页面继续可用 */
async function loadSummary(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    summary.value = await getWorkbenchSummary()
  } catch {
    // 后端未就绪 / 网络异常时降级为空态，不影响登录与其它页面
    summary.value = null
    error.value = '数据加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

/** 渲染趋势图；无数据时不初始化图表 */
function renderChart(): void {
  if (!chartRef.value) {
    return
  }
  if (trend.value.dates.length === 0) {
    chart?.dispose()
    chart = null
    return
  }
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }
  chart.setOption(buildTrendOption(trend.value), true)
}

function handleResize(): void {
  chart?.resize()
}

/** 列表有数据后初始化图表；数据变化时重绘（post 确保 v-if 的容器已挂载） */
watch(
  trend,
  () => {
    renderChart()
  },
  { flush: 'post' },
)

onMounted(() => {
  window.addEventListener('resize', handleResize)
  void loadSummary().then(async () => {
    // loading 结束后容器才渲染，等一次 DOM 更新再初始化 ECharts
    await nextTick()
    renderChart()
  })
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  chart?.dispose()
  chart = null
})

function goDesigner(id: number): void {
  void router.push(`/designer/${id}`)
}

function goPreview(id: number): void {
  void router.push(`/designer/${id}/preview`)
}

function goDataset(id: number): void {
  void router.push(`/dataset/${id}/edit`)
}

/** 最近数据集整行点击：el-table 的 row 为 Record<PropertyKey, any>，收敛后跳编辑页 */
function handleDatasetRowClick(raw: unknown): void {
  const row = raw as { id?: number } | null
  if (row && typeof row.id === 'number') {
    goDataset(row.id)
  }
}
</script>

<template>
  <div class="workbench">
    <el-card shadow="never" class="workbench__welcome">
      <div class="workbench__welcome-row">
        <div>
          <h2 class="workbench__greeting">{{ greeting }}，{{ userStore.displayName }}</h2>
          <p class="workbench__desc">欢迎使用低代码平台，今天也来搭建一个页面吧。</p>
        </div>
        <div v-if="quickActions.length > 0" class="workbench__quick">
          <el-button
            v-for="action in quickActions"
            :key="action.key"
            :icon="action.icon"
            @click="action.run()"
          >
            {{ action.label }}
          </el-button>
        </div>
      </div>
    </el-card>

    <!-- 接口失败：仅提示 + 重试，不阻塞其它区域 -->
    <el-alert
      v-if="error"
      type="error"
      show-icon
      :closable="false"
      :title="error"
      class="workbench__error"
    >
      <template #default>
        <el-button size="small" :icon="Refresh" @click="loadSummary">重试</el-button>
      </template>
    </el-alert>

    <!-- 加载骨架 -->
    <el-row v-if="loading" :gutter="16" class="workbench__stats">
      <el-col v-for="index in 4" :key="index" :xs="12" :sm="12" :md="6">
        <el-card shadow="never" class="stat-card">
          <el-skeleton :rows="2" animated />
        </el-card>
      </el-col>
    </el-row>

    <template v-else>
      <el-row :gutter="16" class="workbench__stats">
        <el-col v-for="card in statCards" :key="card.key" :xs="12" :sm="12" :md="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-card__label">{{ card.label }}</div>
            <div class="stat-card__value">
              {{ formatNumber(card.value) }}
              <span class="stat-card__unit">{{ card.unit }}</span>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <!-- 全空引导：新库首次登录时不展示任何假数据 -->
      <el-card v-if="empty" shadow="never" class="workbench__empty">
        <el-empty description="还没有任何资源，先创建一个数据源开始吧">
          <el-button
            v-if="canAddDatasource"
            type="primary"
            :icon="Plus"
            @click="router.push('/datasource')"
          >
            新建数据源
          </el-button>
          <el-button :icon="Shop" @click="router.push('/template')">看看模板市场</el-button>
        </el-empty>
      </el-card>

      <template v-else>
        <el-card shadow="never" class="workbench__chart-card">
          <template #header>
            <div class="workbench__card-header">
              <span>近 7 天新建趋势</span>
              <el-icon class="workbench__card-icon"><TrendCharts /></el-icon>
            </div>
          </template>
          <div v-if="trend.dates.length > 0" ref="chartRef" class="workbench__chart"></div>
          <el-empty v-else description="近 7 天还没有新建记录" :image-size="72" />
        </el-card>

        <el-row :gutter="16">
          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="workbench__table-card">
              <template #header>
                <div class="workbench__card-header">
                  <span>最近编辑的页面</span>
                  <el-button link type="primary" @click="router.push('/page')">全部页面</el-button>
                </div>
              </template>
              <el-table :data="recentPages" size="small">
                <el-table-column prop="name" label="名称" min-width="120" show-overflow-tooltip />
                <el-table-column label="组件数" width="64">
                  <template #default="{ row }">
                    {{ typeof row.componentCount === 'number' ? row.componentCount : '-' }}
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="72">
                  <template #default="{ row }">
                    <el-tag :type="Number(row.status) === 1 ? 'success' : 'info'" size="small">
                      {{ statusText(row.status) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="更新时间" width="150">
                  <template #default="{ row }">{{ formatUpdateTime(row.updateTime) }}</template>
                </el-table-column>
                <el-table-column label="操作" width="160">
                  <template #default="{ row }">
                    <el-button link type="primary" @click="goDesigner(row.id)">设计</el-button>
                    <el-button link type="primary" @click="goPreview(row.id)">预览</el-button>
                  </template>
                </el-table-column>
                <template #empty>
                  <el-empty description="暂无页面" :image-size="60" />
                </template>
              </el-table>
            </el-card>
          </el-col>

          <el-col :xs="24" :lg="12">
            <el-card shadow="never" class="workbench__table-card">
              <template #header>
                <div class="workbench__card-header">
                  <span>最近的数据集</span>
                  <el-button link type="primary" @click="router.push('/dataset')">全部数据集</el-button>
                </div>
              </template>
              <el-table
                :data="recentDatasets"
                size="small"
                class="workbench__clickable"
                @row-click="handleDatasetRowClick"
              >
                <el-table-column prop="name" label="名称" min-width="150" show-overflow-tooltip />
                <el-table-column label="数据源" min-width="120" show-overflow-tooltip>
                  <template #default="{ row }">{{ row.datasourceName || '-' }}</template>
                </el-table-column>
                <el-table-column label="状态" width="72">
                  <template #default="{ row }">
                    <el-tag :type="Number(row.status) === 1 ? 'success' : 'info'" size="small">
                      {{ statusText(row.status) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="更新时间" width="160">
                  <template #default="{ row }">{{ formatUpdateTime(row.updateTime) }}</template>
                </el-table-column>
                <template #empty>
                  <el-empty description="暂无数据集" :image-size="60" />
                </template>
              </el-table>
            </el-card>
          </el-col>
        </el-row>
      </template>
    </template>
  </div>
</template>

<style scoped>
.workbench {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.workbench__welcome-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.workbench__greeting {
  font-size: 20px;
  font-weight: 600;
}

.workbench__desc {
  margin-top: 8px;
  color: var(--app-text-secondary);
}

.workbench__quick {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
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

.workbench__card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.workbench__card-icon {
  color: var(--app-text-secondary);
}

.workbench__chart {
  width: 100%;
  height: 300px;
}

.workbench__table-card {
  height: 100%;
}

.workbench__clickable :deep(tbody tr) {
  cursor: pointer;
}
</style>
