<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Promotion } from '@element-plus/icons-vue'
import PageRenderer from '@/components/designer/PageRenderer.vue'
import { getTemplate } from '@/api/template'
import { previewSavedDataset } from '@/api/dataset'
import type { DatasetPreviewColumn, TemplateVO } from '@/types/api'
import { DETAIL_PREVIEW_SCALE, splitTags, templateTypeLabel } from '@/utils/template'

/**
 * 模板详情抽屉：大预览（缩放 0.4）、描述、标签、引用数据集与使用次数，
 * 底部「使用此模板」交给父组件执行实例化。
 */
const props = defineProps<{
  modelValue: boolean
  templateId: number | null
  /** 「从模板新建」模式：按钮文案提示更直接 */
  pickMode?: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  use: [template: TemplateVO]
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const loading = ref(false)
const detail = ref<TemplateVO | null>(null)
/** 详情预览的数据行 / 列定义（按数据集 id），让预览看到真实图表效果 */
const rows = ref<Record<number, Record<string, unknown>[]>>({})
const columns = ref<Record<number, DatasetPreviewColumn[]>>({})
const loadingData = ref(false)

/** 详情接口才返回快照；加载中或缺省时按默认画布尺寸占位 */
const snapshot = computed(() => detail.value?.snapshot)

/** 大预览尺寸（设计稿 1920×1080 × 0.4） */
const previewWidth = computed(() =>
  Math.round((snapshot.value?.page.canvas.width ?? 1920) * DETAIL_PREVIEW_SCALE),
)
const previewHeight = computed(() =>
  Math.round((snapshot.value?.page.canvas.height ?? 1080) * DETAIL_PREVIEW_SCALE),
)
const tags = computed(() => splitTags(detail.value?.tags))
const componentCount = computed(() => snapshot.value?.components.length ?? 0)

async function load(): Promise<void> {
  if (props.templateId === null) {
    return
  }
  loading.value = true
  try {
    detail.value = await getTemplate(props.templateId)
    void loadPreviewData(detail.value)
  } catch {
    detail.value = null
  } finally {
    loading.value = false
  }
}

/**
 * 拉取模板引用数据集的预览数据（只用于详情大预览，失败保持空态）。
 * 预览接口需要 dataset:list 权限；无权限时静默降级为占位文案。
 */
async function loadPreviewData(template: TemplateVO): Promise<void> {
  const ids = [...new Set(template.datasets.map((item) => item.datasetId))]
  if (ids.length === 0) {
    rows.value = {}
    columns.value = {}
    return
  }
  loadingData.value = true
  try {
    const results = await Promise.all(
      ids.map(async (id) => {
        try {
          return { id, preview: await previewSavedDataset(id, { params: {} }) }
        } catch {
          return { id, preview: null }
        }
      }),
    )
    const nextRows: Record<number, Record<string, unknown>[]> = {}
    const nextColumns: Record<number, DatasetPreviewColumn[]> = {}
    for (const item of results) {
      if (item.preview) {
        nextRows[item.id] = item.preview.rows
        nextColumns[item.id] = item.preview.columns
      }
    }
    rows.value = nextRows
    columns.value = nextColumns
  } finally {
    loadingData.value = false
  }
}

// 抽屉每次打开或切换模板时都重新取详情（含最新使用次数与收藏状态）
watch(
  () => [props.modelValue, props.templateId] as const,
  ([open]) => {
    if (open) {
      void load()
    }
  },
  { immediate: true },
)
</script>

<template>
  <el-drawer v-model="visible" title="模板详情" size="820px" destroy-on-close>
    <div v-loading="loading" class="template-detail">
      <template v-if="detail">
        <div class="template-detail__head">
          <div>
            <h3 class="template-detail__title">{{ detail.name }}</h3>
            <div class="template-detail__meta">
              <el-tag size="small" effect="dark">{{ templateTypeLabel(detail.type) }}</el-tag>
              <el-tag v-if="detail.categoryName" size="small" effect="plain" type="info">
                {{ detail.categoryName }}
              </el-tag>
              <span>使用 {{ detail.useCount }} 次</span>
              <span>共 {{ componentCount }} 个组件</span>
              <span v-if="detail.createTime">创建于 {{ detail.createTime }}</span>
            </div>
          </div>
          <el-button type="primary" :icon="Promotion" @click="emit('use', detail)">
            {{ props.pickMode ? '用此模板新建页面' : '使用此模板' }}
          </el-button>
        </div>

        <div
          class="template-detail__preview"
          :style="{ width: `${previewWidth}px`, height: `${previewHeight}px` }"
        >
          <PageRenderer
            v-if="snapshot && snapshot.components.length > 0"
            :canvas="snapshot.page.canvas"
            :components="snapshot.components"
            :rows="rows"
            :columns="columns"
            :loading="loadingData"
          />
          <el-empty v-else description="该模板没有组件" :image-size="80" />
        </div>

        <el-descriptions :column="1" border class="template-detail__info">
          <el-descriptions-item label="描述">
            {{ detail.description || '暂无描述' }}
          </el-descriptions-item>
          <el-descriptions-item label="标签">
            <div v-if="tags.length > 0" class="template-detail__tags">
              <el-tag v-for="tag in tags" :key="tag" size="small" effect="plain">{{ tag }}</el-tag>
            </div>
            <span v-else class="template-detail__muted">无</span>
          </el-descriptions-item>
          <el-descriptions-item label="引用数据集">
            <div v-if="detail.datasets.length > 0" class="template-detail__datasets">
              <div v-for="dataset in detail.datasets" :key="dataset.datasetId" class="template-detail__dataset">
                <span class="template-detail__dataset-name">{{ dataset.datasetName }}</span>
                <el-tag size="small" effect="plain" type="info">{{ dataset.datasourceType }}</el-tag>
                <span class="template-detail__muted">{{ dataset.datasourceName }}</span>
              </div>
            </div>
            <span v-else class="template-detail__muted">不依赖数据集</span>
          </el-descriptions-item>
        </el-descriptions>

        <el-alert
          v-if="detail.datasets.length > 0"
          class="template-detail__notice"
          type="info"
          :closable="false"
          show-icon
          title="使用模板时会自动匹配同名数据集；匹配失败的数据集需要重新绑定"
        />
      </template>
      <el-empty v-else-if="!loading" description="模板不存在或已删除" />
    </div>
  </el-drawer>
</template>

<style scoped>
.template-detail {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.template-detail__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.template-detail__title {
  margin: 0 0 8px;
  font-size: 18px;
}

.template-detail__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.template-detail__preview {
  margin: 0 auto;
  border-radius: 6px;
  overflow: hidden;
  background: #f5f7fa;
}

.template-detail__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.template-detail__datasets {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.template-detail__dataset {
  display: flex;
  align-items: center;
  gap: 8px;
}

.template-detail__dataset-name {
  font-weight: 600;
}

.template-detail__muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.template-detail__notice {
  margin-top: 4px;
}
</style>
