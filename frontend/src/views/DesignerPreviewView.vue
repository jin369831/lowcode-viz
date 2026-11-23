<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Back, EditPen, Refresh } from '@element-plus/icons-vue'
import ComponentRenderer from '@/components/designer/ComponentRenderer.vue'
import { getPage } from '@/api/page'
import { previewSavedDataset } from '@/api/dataset'
import { DEFAULT_CANVAS, clampValue, collectDatasetIds } from '@/utils/designer'
import type { DatasetPreviewColumn, PageDetailVO } from '@/types/api'

/**
 * 页面只读预览（/designer/:id/preview）：
 * 按画布尺寸等比缩放到容器内，渲染全部组件（使用已保存的数据）。
 * 四期会替换为发布端预览，这里作为设计器的即时预览入口。
 */
const route = useRoute()
const router = useRouter()

const page = ref<PageDetailVO | null>(null)
const loading = ref(false)
const datasetRows = ref<Record<number, Record<string, unknown>[]>>({})
const datasetColumns = ref<Record<number, DatasetPreviewColumn[]>>({})

const wrapRef = ref<HTMLElement | null>(null)
const wrapWidth = ref(0)
const wrapHeight = ref(0)
let observer: ResizeObserver | null = null

const canvas = computed(() => page.value?.canvas ?? DEFAULT_CANVAS)

/** 等比缩放到容器内（宽高都放得下） */
const scale = computed(() => {
  if (!page.value) {
    return 0.4
  }
  const byWidth = wrapWidth.value > 0 ? wrapWidth.value / canvas.value.width : 0.4
  const byHeight = wrapHeight.value > 0 ? wrapHeight.value / canvas.value.height : 0.4
  return clampValue(Math.min(byWidth, byHeight), 0.1, 1.2)
})

const stageStyle = computed(() => ({
  width: `${canvas.value.width * scale.value}px`,
  height: `${canvas.value.height * scale.value}px`,
}))

const canvasStyle = computed(() => ({
  width: `${canvas.value.width}px`,
  height: `${canvas.value.height}px`,
  background: canvas.value.background,
  transform: `scale(${scale.value})`,
}))

const sortedComponents = computed(() =>
  [...(page.value?.components ?? [])].sort((a, b) => a.zIndex - b.zIndex),
)

function componentStyle(index: number): Record<string, string> {
  const item = sortedComponents.value[index]
  return {
    left: `${item.x}px`,
    top: `${item.y}px`,
    width: `${item.w}px`,
    height: `${item.h}px`,
    zIndex: String(item.zIndex),
  }
}

function rowsFor(componentUid: string): Record<string, unknown>[] | undefined {
  const item = page.value?.components.find((current) => current.uid === componentUid)
  const datasetId = item?.data?.datasetId
  if (typeof datasetId !== 'number' || datasetId <= 0) {
    return undefined
  }
  return datasetRows.value[datasetId]
}

function columnsFor(componentUid: string): DatasetPreviewColumn[] {
  const item = page.value?.components.find((current) => current.uid === componentUid)
  const datasetId = item?.data?.datasetId
  if (typeof datasetId !== 'number' || datasetId <= 0) {
    return []
  }
  return datasetColumns.value[datasetId] ?? []
}

async function loadRows(datasetId: number): Promise<void> {
  if (datasetRows.value[datasetId]) {
    return
  }
  try {
    const preview = await previewSavedDataset(datasetId, { params: {} })
    datasetRows.value[datasetId] = preview.rows
    datasetColumns.value[datasetId] = preview.columns
  } catch {
    // 单个数据集失败不影响其他组件，组件显示占位
    datasetRows.value[datasetId] = []
    datasetColumns.value[datasetId] = []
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
    for (const datasetId of collectDatasetIds(detail.components ?? [])) {
      void loadRows(datasetId)
    }
  } catch {
    // 错误提示由拦截器统一处理
  } finally {
    loading.value = false
  }
}

function goDesigner(): void {
  if (page.value) {
    void router.push(`/designer/${page.value.id}`)
  }
}

onMounted(() => {
  const el = wrapRef.value
  if (el) {
    wrapWidth.value = el.clientWidth
    wrapHeight.value = el.clientHeight
    observer = new ResizeObserver((entries) => {
      const entry = entries[0]
      if (entry) {
        wrapWidth.value = entry.contentRect.width
        wrapHeight.value = entry.contentRect.height
      }
    })
    observer.observe(el)
  }
  void loadPage()
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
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
        <span class="preview__scale">缩放 {{ Math.round(scale * 100) }}%</span>
        <el-button :icon="Refresh" @click="loadPage">刷新</el-button>
      </div>
    </div>

    <div ref="wrapRef" class="preview__wrap">
      <div class="preview__stage" :style="stageStyle">
        <div class="preview__canvas" :style="canvasStyle">
          <div
            v-for="(item, index) in sortedComponents"
            :key="item.uid"
            class="preview__item"
            :style="componentStyle(index)"
          >
            <ComponentRenderer
              :component="item"
              :rows="rowsFor(item.uid)"
              :columns="columnsFor(item.uid)"
            />
          </div>
          <div v-if="sortedComponents.length === 0" class="preview__empty">
            该页面暂无组件
          </div>
        </div>
      </div>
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
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.preview__wrap {
  flex: 1;
  min-height: 0;
  overflow: auto;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: 16px;
  background: #eef1f6;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  box-sizing: border-box;
}

.preview__stage {
  position: relative;
  flex: none;
  box-shadow: 0 10px 30px rgba(15, 30, 55, 0.28);
}

.preview__canvas {
  position: absolute;
  top: 0;
  left: 0;
  transform-origin: 0 0;
  overflow: hidden;
}

.preview__item {
  position: absolute;
  box-sizing: border-box;
}

.preview__empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(200, 215, 240, 0.55);
  font-size: 14px;
}
</style>
