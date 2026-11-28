<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, FullScreen, Refresh } from '@element-plus/icons-vue'
import PageRenderer from '@/components/designer/PageRenderer.vue'
import { getPage } from '@/api/page'
import { useDatasetPreview } from '@/composables/useDatasetPreview'
import { buildComponentPreviewRequests } from '@/utils/componentFilter'
import { normalizeSnapshotComponents, parseCanvasJson } from '@/utils/view'
import type { CanvasConfig, PageComponent } from '@/types/api'
import type { DatasetPreviewColumn } from '@/types/api'

/**
 * 大屏预览（/screen/:pageId，登录态）：
 * - 渲染页面「当前已保存内容」（不是发布快照），用于投屏演示；
 * - 全屏铺满视口，等比缩放；Esc 先退出浏览器全屏，再按一次返回页面列表；
 * - 默认 60 秒定时刷新，便于展示实时数据。
 */
const route = useRoute()
const router = useRouter()

const pageId = computed(() => Number(route.params.pageId))
const pageName = ref('')
const canvas = ref<CanvasConfig>(parseCanvasJson(null))
const components = ref<PageComponent[]>([])
const loading = ref(true)
const autoRefresh = ref(true)
let refreshTimer: number | null = null

/** 页面实际缩放比例（PageRenderer 上报，用于工具栏百分比） */
const scale = ref(0.4)
const rendererRef = ref<InstanceType<typeof PageRenderer> | null>(null)

/** 点击百分比：恢复适应窗口 */
function handleResetZoom(): void {
  rendererRef.value?.resetZoom()
}

const { rows, columns, loading: dataLoading, load: loadPreviewData } = useDatasetPreview()

const datasetColumns = computed<Record<string, DatasetPreviewColumn[]>>(() => columns.value)

async function loadPage(): Promise<void> {
  if (!Number.isInteger(pageId.value) || pageId.value <= 0) {
    ElMessage.error('页面不存在')
    await router.replace('/page')
    return
  }
  try {
    const detail = await getPage(pageId.value)
    pageName.value = detail.name
    canvas.value = detail.canvas
    components.value = normalizeSnapshotComponents(detail.components)
    document.title = `${detail.name} - 大屏预览`
    loading.value = false
    await loadPreviewData(buildComponentPreviewRequests(components.value), { force: true })
  } catch {
    loading.value = false
    // 请求拦截器已提示具体错误，这里只负责离开空屏
    await router.replace('/page')
  }
}

/** 手动刷新：页面结构与数据一起重取 */
async function handleRefresh(): Promise<void> {
  await loadPage()
  ElMessage.success('已刷新')
}

/** 定时刷新：只重取数据，避免整页重绘 */
async function silentRefresh(): Promise<void> {
  const requests = buildComponentPreviewRequests(components.value)
  if (requests.length > 0) {
    await loadPreviewData(requests, { force: true })
  }
}

function restartTimer(): void {
  stopTimer()
  if (!autoRefresh.value) {
    return
  }
  refreshTimer = window.setInterval(() => {
    void silentRefresh()
  }, 60000)
}

function stopTimer(): void {
  if (refreshTimer !== null) {
    window.clearInterval(refreshTimer)
    refreshTimer = null
  }
}

async function toggleFullscreen(): Promise<void> {
  try {
    if (document.fullscreenElement) {
      await document.exitFullscreen()
    } else {
      await document.documentElement.requestFullscreen()
    }
  } catch {
    ElMessage.warning('当前浏览器不支持全屏显示')
  }
}

/** Esc：浏览器会先退出全屏；未处于全屏时返回页面列表 */
function handleKeydown(event: KeyboardEvent): void {
  if (event.key !== 'Escape') {
    return
  }
  if (!document.fullscreenElement) {
    void router.push('/page')
  }
}

function handleAutoRefreshChange(): void {
  restartTimer()
}

onMounted(() => {
  document.addEventListener('keydown', handleKeydown)
  void loadPage()
  restartTimer()
})

onBeforeUnmount(() => {
  stopTimer()
  document.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <div class="screen-page">
    <PageRenderer
      v-if="!loading"
      ref="rendererRef"
      zoomable
      :canvas="canvas"
      :components="components"
      :rows="rows"
      :columns="datasetColumns"
      :loading="dataLoading"
      @scale-change="scale = $event"
    />
    <div v-else class="screen-page__loading">页面加载中…</div>

    <div class="screen-page__toolbar">
      <span class="screen-page__name">{{ pageName || '大屏预览' }}</span>
      <button
        type="button"
        class="screen-page__scale"
        title="点击恢复适应窗口"
        @click="handleResetZoom"
      >
        {{ Math.round(scale * 100) }}%
      </button>
      <el-switch
        v-model="autoRefresh"
        size="small"
        active-text="自动刷新"
        @change="handleAutoRefreshChange"
      />
      <el-button circle size="small" :icon="Refresh" title="刷新" @click="handleRefresh" />
      <el-button circle size="small" :icon="FullScreen" title="全屏" @click="toggleFullscreen" />
      <el-button circle size="small" :icon="ArrowLeft" title="返回列表（Esc）" @click="router.push('/page')" />
    </div>
  </div>
</template>

<style scoped>
.screen-page {
  position: relative;
  width: 100vw;
  height: 100vh;
  overflow: hidden;
  background: #06101f;
}

.screen-page__loading {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: rgba(255, 255, 255, 0.65);
  font-size: 14px;
}

.screen-page__toolbar {
  position: absolute;
  top: 16px;
  right: 20px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border-radius: 10px;
  background: rgba(9, 22, 41, 0.72);
  border: 1px solid rgba(110, 168, 255, 0.28);
  color: rgba(255, 255, 255, 0.86);
  font-size: 13px;
}

.screen-page__scale {
  padding: 0 8px;
  height: 24px;
  border: 1px solid rgba(110, 168, 255, 0.35);
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.06);
  color: rgba(226, 238, 255, 0.9);
  font-size: 12px;
  cursor: pointer;
  transition: color 0.2s, border-color 0.2s;
}

.screen-page__scale:hover {
  color: #ffffff;
  border-color: rgba(140, 190, 255, 0.8);
}

.screen-page__name {
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 600;
}
</style>
