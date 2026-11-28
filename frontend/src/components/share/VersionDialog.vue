<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageRenderer from '@/components/designer/PageRenderer.vue'
import { getPageVersion, listPageVersions, restorePageVersion } from '@/api/page'
import { useDatasetPreview } from '@/composables/useDatasetPreview'
import { buildComponentPreviewRequests } from '@/utils/componentFilter'
import { formatExpireAt, normalizeSnapshotComponents, parseCanvasJson } from '@/utils/view'
import type { CanvasConfig, PageComponent, PageVersionVO } from '@/types/api'

/**
 * 版本管理弹窗（P0 四期）：
 * - 列出某页面的历史发布版本（倒序）；
 * - 可查看某个版本的快照（只读渲染，数据取数尽力而为）；
 * - 可还原历史版本（整体覆盖当前页面内容，需 page:edit）。
 */
const props = defineProps<{
  modelValue: boolean
  pageId: number
  pageName?: string
  /** 是否允许还原（无 page:edit 时隐藏） */
  canEdit?: boolean
}>()

const emit = defineEmits<{
  (event: 'update:modelValue', value: boolean): void
  (event: 'restored'): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const versions = ref<PageVersionVO[]>([])
const loading = ref(false)
const restoringId = ref<number | null>(null)

/** 快照预览 */
const snapshotVisible = ref(false)
const snapshotTitle = ref('')
const snapshotLoading = ref(false)
const snapshotCanvas = ref<CanvasConfig>(parseCanvasJson(null))
const snapshotComponents = ref<PageComponent[]>([])
const snapshotPublishedAt = ref('')
const {
  rows: snapshotRows,
  columns: snapshotColumns,
  loading: snapshotDataLoading,
  load: loadSnapshotData,
} = useDatasetPreview()

async function loadVersions(): Promise<void> {
  if (!props.pageId) {
    return
  }
  loading.value = true
  try {
    versions.value = await listPageVersions(props.pageId)
  } catch {
    versions.value = []
  } finally {
    loading.value = false
  }
}

/**
 * el-table 插槽的 row 类型为 Record<PropertyKey, any>（element-plus DefaultRow），
 * 其索引签名不满足具体接口，因此事件处理函数先收 unknown 再显式收敛。
 */
function asVersion(raw: unknown): PageVersionVO {
  return raw as PageVersionVO
}

/** 查看快照：拉取版本详情并只读渲染 */
async function handleViewSnapshot(raw: unknown): Promise<void> {
  const version = asVersion(raw)
  snapshotVisible.value = true
  snapshotTitle.value = `版本 v${version.versionNo}`
  snapshotLoading.value = true
  snapshotPublishedAt.value = formatExpireAt(version.publishedAt)
  snapshotComponents.value = []
  snapshotCanvas.value = parseCanvasJson(null)
  try {
    const detail = await getPageVersion(props.pageId, version.id)
    snapshotCanvas.value = parseCanvasJson(detail.snapshot.page.canvasJson)
    snapshotComponents.value = normalizeSnapshotComponents(detail.snapshot.components)
    await loadSnapshotData(buildComponentPreviewRequests(snapshotComponents.value), { force: true })
  } catch {
    snapshotComponents.value = []
  } finally {
    snapshotLoading.value = false
  }
}

/** 还原历史版本 */
async function handleRestore(raw: unknown): Promise<void> {
  const version = asVersion(raw)
  try {
    await ElMessageBox.confirm(
      `确定将页面还原到 v${version.versionNo} 吗？当前内容会被该版本整体覆盖。`,
      '还原版本',
      { type: 'warning', confirmButtonText: '确认还原', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  restoringId.value = version.id
  try {
    await restorePageVersion(props.pageId, version.id)
    ElMessage.success(`已还原到版本 v${version.versionNo}`)
    emit('restored')
    await loadVersions()
  } finally {
    restoringId.value = null
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void loadVersions()
    }
  },
  // 打开即加载（组件由 v-if 控制，初次创建时 modelValue 已是 true，watch 需要 immediate）
  { immediate: true },
)
</script>

<template>
  <el-dialog v-model="visible" :title="`版本管理${props.pageName ? ` · ${props.pageName}` : ''}`" width="960px">
    <el-table v-loading="loading" :data="versions" empty-text="暂无发布版本，请先发布页面" max-height="420">
      <el-table-column label="版本" width="90">
        <template #default="{ row }">v{{ row.versionNo }}</template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="发布人" width="120">
        <template #default="{ row }">{{ row.publishedByName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="publishedAt" label="发布时间" width="170" />
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="handleViewSnapshot(row)">查看快照</el-button>
          <el-button
            v-if="props.canEdit"
            link
            type="warning"
            :loading="restoringId === row.id"
            @click="handleRestore(row)"
          >
            还原
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 快照只读预览 -->
    <el-dialog v-model="snapshotVisible" :title="snapshotTitle" width="1100px" append-to-body destroy-on-close>
      <div class="version-snapshot">
        <div class="version-snapshot__meta">发布时间：{{ snapshotPublishedAt }}</div>
        <div v-loading="snapshotLoading" class="version-snapshot__stage">
          <PageRenderer
            v-if="!snapshotLoading"
            :canvas="snapshotCanvas"
            :components="snapshotComponents"
            :rows="snapshotRows"
            :columns="snapshotColumns"
            :loading="snapshotDataLoading"
          />
        </div>
      </div>
    </el-dialog>
  </el-dialog>
</template>

<style scoped>
.version-snapshot__meta {
  margin-bottom: 8px;
  color: #8a94a6;
  font-size: 13px;
}

.version-snapshot__stage {
  height: 60vh;
  background: #06101f;
  border-radius: 8px;
  overflow: hidden;
}
</style>
