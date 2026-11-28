<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { FullScreen, Loading, Refresh } from '@element-plus/icons-vue'
import PageRenderer from '@/components/designer/PageRenderer.vue'
import {
  ViewRequestError,
  getViewPage,
  loadViewDatasetPreview,
  verifyViewPassword,
} from '@/api/view'
import { useDatasetPreview } from '@/composables/useDatasetPreview'
import { buildViewPreviewRequests } from '@/utils/componentFilter'
import {
  clearViewTicket,
  formatExpireAt,
  formatViewError,
  normalizeSnapshotComponents,
  parseCanvasJson,
  readViewTicket,
  resolveViewStage,
  saveViewTicket,
} from '@/utils/view'
import type { CanvasConfig, PageComponent, ViewPageVO } from '@/types/api'
import type { ViewStage } from '@/utils/view'

/**
 * 公开查看端（/view/:token，无需登录）：
 * 1. 首次请求 GET /api/view/{token}；密码模式返回 needPassword=true 且不含组件；
 * 2. 输入密码 POST /verify 拿到 ticket，存入 sessionStorage（按 token 隔离）；
 * 3. 带 X-View-Ticket 重新请求，拿到快照组件后只读渲染；
 * 4. 支持全屏、手动刷新与定时刷新（默认 60 秒）。
 *
 * 注意：这里用 api/view.ts 的独立 axios 实例，不注入登录 token、401 不跳登录页。
 */
const route = useRoute()

/** sessionStorage 只在浏览器存在；SSR/测试环境降级为 null */
const storage = typeof window !== 'undefined' ? window.sessionStorage : null

const token = computed(() => String(route.params.token ?? '').trim())

const data = ref<ViewPageVO | null>(null)
const canvas = ref<CanvasConfig>(parseCanvasJson(null))
const components = ref<PageComponent[]>([])
const stage = ref<ViewStage>('loading')
const errorMessage = ref('')
const ticket = ref<string | null>(readViewTicket(token.value, storage))

const password = ref('')
const passwordError = ref('')
const submitting = ref(false)

const { rows, columns, loading: dataLoading, load: loadPreviewData } = useDatasetPreview(
  (request) =>
    loadViewDatasetPreview(token.value, request.datasetId, ticket.value, request.componentUid),
)

/** 自动刷新：默认 60 秒，可切换 30 秒 / 3 分钟或关闭 */
const autoRefresh = ref(true)
const intervalSeconds = ref(60)
const intervalOptions = [
  { label: '30 秒', value: 30 },
  { label: '60 秒', value: 60 },
  { label: '3 分钟', value: 180 },
]
let refreshTimer: number | null = null

const isFullscreen = ref(false)

/** 页面实际缩放比例（PageRenderer 上报，用于工具栏百分比） */
const scale = ref(0.4)
const rendererRef = ref<InstanceType<typeof PageRenderer> | null>(null)

/** 点击百分比：恢复适应窗口 */
function handleResetZoom(): void {
  rendererRef.value?.resetZoom()
}

/** 视图阶段：由 data / loading / error 推导，模板只按 stage 分支渲染 */
function syncStage(): void {
  stage.value = resolveViewStage({
    loading: false,
    error: errorMessage.value || null,
    data: data.value,
  })
}

/** 首次加载 / 重试：按 ticket 情况请求公开内容 */
async function bootstrap(): Promise<void> {
  if (!token.value) {
    stage.value = 'error'
    errorMessage.value = '分享链接不存在或已失效'
    return
  }
  stage.value = 'loading'
  errorMessage.value = ''
  try {
    const page = await getViewPage(token.value, ticket.value)
    data.value = page
    if (page.needPassword) {
      stage.value = 'need-password'
      return
    }
    applyContent(page)
    syncStage()
    await refreshData(Boolean(ticket.value))
  } catch (error) {
    handleRequestError(error)
  }
}

/** 应用快照内容（组件 + 画布），并触发只读取数 */
function applyContent(page: ViewPageVO): void {
  canvas.value = parseCanvasJson(page.page.canvasJson)
  components.value = normalizeSnapshotComponents(page.components ?? [])
  document.title = `${page.page.name || '页面查看'} - 低代码平台`
  stage.value = 'ready'
}

/** 静默取数：已登录或持有效查看票据时尝试取数；失败则组件显示「暂无数据」占位，不阻塞整页 */
async function refreshData(force: boolean): Promise<void> {
  // 按组件取数：传 componentUid，由服务端读取快照中的组件过滤条件
  const requests = buildViewPreviewRequests(components.value)
  if (requests.length === 0) {
    return
  }
  await loadPreviewData(requests, { force })
}

/** 错误统一转文案；401（ticket 失效）清除本地票据，回到密码框 */
function handleRequestError(error: unknown): void {
  if (error instanceof ViewRequestError) {
    if (error.status === 401) {
      clearViewTicket(token.value, storage)
      ticket.value = null
      ElMessage.warning('访问凭证已失效，请重新输入密码')
      stage.value = data.value?.needPassword ? 'need-password' : 'loading'
      return
    }
    errorMessage.value = formatViewError(error.status, error.message)
  } else {
    errorMessage.value = '页面加载失败，请稍后重试'
  }
  stage.value = 'error'
}

/** 密码校验：成功则存 ticket 并重新拉取完整内容 */
async function handleVerify(): Promise<void> {
  const value = password.value.trim()
  if (!value) {
    passwordError.value = '请输入访问密码'
    return
  }
  submitting.value = true
  passwordError.value = ''
  try {
    const result = await verifyViewPassword(token.value, value)
    saveViewTicket(token.value, result.ticket, storage)
    ticket.value = result.ticket
    password.value = ''
    await bootstrap()
  } catch (error) {
    passwordError.value =
      error instanceof ViewRequestError
        ? error.message || '密码校验失败'
        : '密码校验失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

/** 手动刷新：重新拉取内容与取数（保留当前阶段判断） */
async function handleRefresh(): Promise<void> {
  try {
    const page = await getViewPage(token.value, ticket.value)
    data.value = page
    if (page.needPassword) {
      clearViewTicket(token.value, storage)
      ticket.value = null
      stage.value = 'need-password'
      return
    }
    applyContent(page)
    await refreshData(true)
    ElMessage.success('已刷新')
  } catch (error) {
    handleRequestError(error)
  }
}

/** 定时刷新：静默失败，不打断当前展示 */
async function silentRefresh(): Promise<void> {
  if (stage.value !== 'ready') {
    return
  }
  try {
    const page = await getViewPage(token.value, ticket.value)
    if (page.needPassword) {
      return
    }
    data.value = page
    canvas.value = parseCanvasJson(page.page.canvasJson)
    components.value = normalizeSnapshotComponents(page.components ?? [])
    await refreshData(true)
  } catch {
    // 定时刷新失败不影响查看，等待下一次
  }
}

function restartTimer(): void {
  stopTimer()
  if (!autoRefresh.value || stage.value !== 'ready') {
    return
  }
  refreshTimer = window.setInterval(() => {
    void silentRefresh()
  }, Math.max(10, intervalSeconds.value) * 1000)
}

function stopTimer(): void {
  if (refreshTimer !== null) {
    window.clearInterval(refreshTimer)
    refreshTimer = null
  }
}

/** 全屏切换（Esc 由浏览器原生退出） */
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

function handleFullscreenChange(): void {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

watch(stage, () => {
  restartTimer()
})

watch([autoRefresh, intervalSeconds], () => {
  restartTimer()
})

watch(token, () => {
  ticket.value = readViewTicket(token.value, storage)
  data.value = null
  components.value = []
  void bootstrap()
})

onMounted(() => {
  document.addEventListener('fullscreenchange', handleFullscreenChange)
  void bootstrap()
})

onBeforeUnmount(() => {
  stopTimer()
  document.removeEventListener('fullscreenchange', handleFullscreenChange)
})


</script>

<template>
  <div class="view-page">
    <!-- 加载中 -->
    <div v-if="stage === 'loading'" class="view-page__center">
      <el-icon class="view-page__spinner"><Loading /></el-icon>
      <span class="view-page__hint">页面加载中…</span>
    </div>

    <!-- 密码模式 -->
    <div v-else-if="stage === 'need-password'" class="view-page__center">
      <el-card class="view-page__password" shadow="always">
        <h2 class="view-page__password-title">{{ data?.page.name || '访问受保护的页面' }}</h2>
        <p class="view-page__password-tip">该分享链接已开启密码访问，请输入访问密码</p>
        <el-input
          v-model="password"
          type="password"
          show-password
          size="large"
          maxlength="64"
          placeholder="请输入访问密码"
          @keyup.enter="handleVerify"
        />
        <p v-if="passwordError" class="view-page__password-error">{{ passwordError }}</p>
        <el-button
          class="view-page__password-submit"
          type="primary"
          size="large"
          :loading="submitting"
          @click="handleVerify"
        >
          进入查看
        </el-button>
        <p v-if="data?.expireAt" class="view-page__password-tip">
          链接有效期至 {{ formatExpireAt(data.expireAt) }}
        </p>
      </el-card>
    </div>

    <!-- 错误 -->
    <div v-else-if="stage === 'error'" class="view-page__center">
      <el-result icon="warning" title="无法访问该页面" :sub-title="errorMessage">
        <template #extra>
          <el-button type="primary" :icon="Refresh" @click="bootstrap">重试</el-button>
        </template>
      </el-result>
    </div>

    <!-- 页面内容 -->
    <div v-else class="view-page__content">
      <PageRenderer
        ref="rendererRef"
        zoomable
        :canvas="canvas"
        :components="components"
        :rows="rows"
        :columns="columns"
        :loading="dataLoading"
        @scale-change="scale = $event"
      />

      <div class="view-page__toolbar">
        <span class="view-page__title">{{ data?.page.name }}</span>
        <el-tag v-if="data" size="small" effect="dark" type="info">
          v{{ data.snapshotVersion }}
        </el-tag>
        <el-tag v-if="data?.expireAt" size="small" effect="dark" type="warning">
          {{ formatExpireAt(data.expireAt) }} 到期
        </el-tag>
        <el-select
          v-model="intervalSeconds"
          size="small"
          class="view-page__interval"
          :disabled="!autoRefresh"
        >
          <el-option
            v-for="item in intervalOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <button
          type="button"
          class="view-page__scale"
          title="点击恢复适应窗口"
          @click="handleResetZoom"
        >
          {{ Math.round(scale * 100) }}%
        </button>
        <el-switch v-model="autoRefresh" size="small" active-text="自动刷新" inline-prompt />
        <el-button circle size="small" :icon="Refresh" title="刷新" @click="handleRefresh" />
        <el-button
          circle
          size="small"
          :icon="FullScreen"
          :title="isFullscreen ? '退出全屏' : '全屏'"
          @click="toggleFullscreen"
        />
      </div>
    </div>

  </div>
</template>

<style scoped>
.view-page {
  position: relative;
  width: 100vw;
  height: 100vh;
  overflow: hidden;
  background: radial-gradient(circle at 50% 0%, #12294a 0%, #071223 70%);
}

.view-page__center {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  gap: 12px;
}

.view-page__spinner {
  font-size: 28px;
  color: #6ea8ff;
  animation: view-page-spin 1.2s linear infinite;
}

@keyframes view-page-spin {
  to {
    transform: rotate(360deg);
  }
}

.view-page__hint {
  color: rgba(255, 255, 255, 0.65);
  font-size: 14px;
}

.view-page__password {
  width: 380px;
  padding: 8px 4px;
}

.view-page__password-title {
  margin: 0 0 8px;
  font-size: 20px;
  font-weight: 600;
  text-align: center;
  color: #1f2d3d;
}

.view-page__password-tip {
  margin: 8px 0;
  color: #8a94a6;
  font-size: 13px;
  text-align: center;
}

.view-page__password-error {
  margin: 8px 0 0;
  color: #f56c6c;
  font-size: 13px;
}

.view-page__password-submit {
  width: 100%;
  margin-top: 12px;
}

.view-page__content {
  width: 100%;
  height: 100%;
}

.view-page__toolbar {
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
  backdrop-filter: blur(6px);
  color: rgba(255, 255, 255, 0.86);
  font-size: 13px;
}

.view-page__title {
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 600;
}

.view-page__interval {
  width: 92px;
}

.view-page__scale {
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

.view-page__scale:hover {
  color: #ffffff;
  border-color: rgba(140, 190, 255, 0.8);
}

</style>
