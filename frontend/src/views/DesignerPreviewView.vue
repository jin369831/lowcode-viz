<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Back, EditPen, Refresh } from '@element-plus/icons-vue'
import PageRenderer from '@/components/designer/PageRenderer.vue'
import { getPage } from '@/api/page'
import { previewSavedDataset } from '@/api/dataset'
import { DEFAULT_CANVAS } from '@/utils/designer'
import {
  buildComponentPreviewRequests,
  previewCacheKey,
  type ComponentPreviewRequest,
} from '@/utils/componentFilter'
import type { DatasetPreviewColumn, PageDetailVO } from '@/types/api'

/**
 * 页面只读预览（/designer/:id/preview）：
 * 使用共享的 PageRenderer 等比渲染，支持滚轮缩放（10% ~ 300%），
 * 点击工具栏百分比恢复「适应窗口」。
 */
const route = useRoute()
const router = useRouter()

const page = ref<PageDetailVO | null>(null)
const loading = ref(false)
const rowsLoading = ref(false)
const datasetRows = ref<Record<string, Record<string, unknown>[]>>({})
const datasetColumns = ref<Record<string, DatasetPreviewColumn[]>>({})

/** 页面实际缩放比例（由 PageRenderer 上报，用于工具栏百分比） */
const scale = ref(0.4)
const rendererRef = ref<InstanceType<typeof PageRenderer> | null>(null)

const canvas = computed(() => page.value?.canvas ?? DEFAULT_CANVAS)

/** 点击百分比：恢复适应窗口 */
function resetZoom(): void {
  rendererRef.value?.resetZoom()
}

/** 按「数据集 + 组件过滤签名」取数，同数据集不同条件各自缓存 */
async function loadRows(request: ComponentPreviewRequest): Promise<void> {
  const key = previewCacheKey(request.datasetId, request.filters)
  if (datasetRows.value[key]) {
    return
  }
  try {
    const preview = await previewSavedDataset(request.datasetId, {
      params: {},
      componentFilters: request.filters,
    })
    datasetRows.value[key] = preview.rows
    datasetColumns.value[key] = preview.columns
  } catch {
    // 单个数据集失败不影响其他组件，组件显示占位
    datasetRows.value[key] = []
    datasetColumns.value[key] = []
  }
}

async function loadPage(): Promise<void> {
  const rawId = String(route.params.id ?? '')
  if (!/^\d+$/.test(rawId) || Number(rawId) <= 0) {
    ElMessage.error('页面 id 不合法，已返回页面列表')
    void router.replace('/page')
    return
  }
  loading.value = true
  try {
    const detail = await getPage(Number(rawId))
    page.value = detail
    const requests = buildComponentPreviewRequests(detail.components ?? [])
    if (requests.length > 0) {
      rowsLoading.value = true
      await Promise.all(requests.map((request) => loadRows(request)))
    }
  } catch {
    // 错误提示由拦截器统一处理
  } finally {
    rowsLoading.value = false
    loading.value = false
  }
}

function goDesigner(): void {
  if (page.value) {
    void router.push(`/designer/${page.value.id}`)
  }
}

onMounted(() => {
  void loadPage()
})
</script>

<template>
  <div v-loading="loading" class="preview">
    <div class="preview__toolbar">
      <div class="preview__toolbar-left">
        <el-button :icon="Back" @click="router.push('/page')">返回列表</el-button>
        <el-button :icon="EditPen" :disabled="!page" @click="goDesigner">
          返回设计器
        </el-button>
        <span class="preview__title">{{ page?.name || '页面预览' }}</span>
        <el-tag v-if="page" :type="page.status === 1 ? 'success' : 'info'" size="small">
          {{ page.status === 1 ? '启用' : '停用' }}
        </el-tag>
      </div>
      <div class="preview__toolbar-right">
        <button type="button" class="preview__scale" title="点击恢复适应窗口" @click="resetZoom">
          缩放 {{ Math.round(scale * 100) }}%
        </button>
        <el-button :icon="Refresh" @click="loadPage">刷新</el-button>
      </div>
    </div>

    <div class="preview__wrap">
      <PageRenderer
        ref="rendererRef"
        zoomable
        :canvas="canvas"
        :components="page?.components ?? []"
        :rows="datasetRows"
        :columns="datasetColumns"
        :loading="rowsLoading"
        empty-text="该页面暂无组件"
        :padding="16"
        @scale-change="scale = $event"
      />
    </div>
  </div>
</template>

<style scoped>
.preview {
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: calc(100vh - 96px);
  min-height: 480px;
}

.preview__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 8px 12px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  flex-wrap: wrap;
}

.preview__toolbar-left,
.preview__toolbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.preview__title {
  font-size: 15px;
  font-weight: 600;
  margin-left: 4px;
}

.preview__scale {
  padding: 0 8px;
  height: 24px;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
  background: var(--el-fill-color-blank);
  color: var(--el-text-color-regular);
  font-size: 12px;
  cursor: pointer;
  transition: color 0.2s, border-color 0.2s;
}

.preview__scale:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.preview__wrap {
  flex: 1;
  min-height: 0;
  display: flex;
  padding: 0;
  background: #eef1f6;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  box-sizing: border-box;
  overflow: hidden;
}
</style>
