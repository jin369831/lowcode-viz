<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { Star, StarFilled, View, Promotion, Files } from '@element-plus/icons-vue'
import PageRenderer from '@/components/designer/PageRenderer.vue'
import type { DatasetPreviewColumn, TemplateVO } from '@/types/api'
import {
  CARD_MAX_COMPONENTS,
  CARD_PREVIEW_SCALE,
  previewComponents,
  splitTags,
  templateTypeLabel,
} from '@/utils/template'

/**
 * 模板市场卡片：只读渲染模板快照（缩放 0.15），最多展示 3 个组件，其余以「+N」提示。
 * 预览区使用 IntersectionObserver 懒渲染，避免一屏几十个 ECharts 实例。
 */
const props = defineProps<{
  template: TemplateVO
  /** 卡片预览的数据行（按数据集 id，来自市场页统一缓存） */
  rows?: Record<number, Record<string, unknown>[]> | undefined
  /** 卡片预览的列定义（按数据集 id） */
  columns?: Record<number, DatasetPreviewColumn[]> | undefined
  /** 预览数据是否仍在加载 */
  loading?: boolean
}>()

const emit = defineEmits<{
  use: [template: TemplateVO]
  preview: [template: TemplateVO]
  favorite: [template: TemplateVO]
}>()

/** 预览区是否已进入视口（懒渲染开关） */
const active = ref(false)
const previewRef = ref<HTMLElement | null>(null)
let observer: IntersectionObserver | null = null

/** 列表接口不返回快照（体积大），仅详情返回；卡片预览按需降级 */
const snapshot = computed(() => props.template.snapshot)

/** 卡片预览尺寸（设计稿 1920×1080 × 0.15） */
const previewWidth = computed(() => Math.round((snapshot.value?.page?.canvas?.width ?? 1920) * CARD_PREVIEW_SCALE))
const previewHeight = computed(() =>
  Math.round((snapshot.value?.page?.canvas?.height ?? 1080) * CARD_PREVIEW_SCALE),
)

/** 卡片只渲染前若干个组件 */
const preview = computed(() => previewComponents(snapshot.value?.components ?? [], CARD_MAX_COMPONENTS))

/** 是否具备可渲染的预览快照 */
const hasPreview = computed(() => Boolean(snapshot.value) && preview.value.components.length > 0)

const tags = computed(() => splitTags(props.template.tags))
const typeLabel = computed(() => templateTypeLabel(props.template.type))

onMounted(() => {
  const element = previewRef.value
  if (!element) {
    return
  }
  if (typeof IntersectionObserver === 'undefined') {
    active.value = true
    return
  }
  observer = new IntersectionObserver(
    (entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        active.value = true
        observer?.disconnect()
        observer = null
      }
    },
    { rootMargin: '120px 0px' },
  )
  observer.observe(element)
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
})
</script>

<template>
  <article class="template-card">
    <div class="template-card__preview" :style="{ width: `${previewWidth}px`, height: `${previewHeight}px` }">
      <div ref="previewRef" class="template-card__preview-inner">
        <PageRenderer
          v-if="active && hasPreview && snapshot"
          :canvas="snapshot.page.canvas"
          :components="preview.components"
          :rows="props.rows"
          :columns="props.columns"
          :loading="props.loading ?? false"
          :padding="0"
        />
        <div v-else class="template-card__placeholder">
          <el-icon><Files /></el-icon>
          <span>{{ !active ? '加载中…' : hasPreview ? '暂无内容' : '打开详情查看预览' }}</span>
        </div>
      </div>
      <span v-if="preview.hidden > 0" class="template-card__more">+{{ preview.hidden }}</span>
      <span class="template-card__type">{{ typeLabel }}</span>
      <button
        class="template-card__star"
        :class="{ 'is-active': props.template.favorite }"
        type="button"
        :title="props.template.favorite ? '取消收藏' : '收藏'"
        @click.stop="emit('favorite', props.template)"
      >
        <el-icon><StarFilled v-if="props.template.favorite" /><Star v-else /></el-icon>
      </button>
    </div>

    <div class="template-card__body">
      <h3 class="template-card__title" :title="props.template.name">{{ props.template.name }}</h3>
      <p class="template-card__desc" :title="props.template.description ?? ''">
        {{ props.template.description || '暂无描述' }}
      </p>
      <div class="template-card__tags">
        <el-tag v-if="props.template.categoryName" size="small" effect="plain" type="info">
          {{ props.template.categoryName }}
        </el-tag>
        <el-tag v-for="tag in tags" :key="tag" size="small" effect="plain">{{ tag }}</el-tag>
        <span v-if="!props.template.categoryName && tags.length === 0" class="template-card__muted">
          未分类
        </span>
      </div>
      <div class="template-card__meta">
        <span>使用 {{ props.template.useCount }} 次</span>
        <span class="template-card__actions">
          <el-button link type="primary" :icon="View" @click.stop="emit('preview', props.template)">
            预览
          </el-button>
          <el-button link type="primary" :icon="Promotion" @click.stop="emit('use', props.template)">
            使用
          </el-button>
        </span>
      </div>
    </div>
  </article>
</template>

<style scoped>
.template-card {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  overflow: hidden;
  background: var(--el-bg-color);
  transition: box-shadow 0.2s ease;
}

.template-card:hover {
  box-shadow: 0 6px 18px rgba(15, 23, 42, 0.12);
}

.template-card__preview {
  position: relative;
  margin: 0 auto;
  padding-top: 12px;
  background: #f5f7fa;
}

.template-card__preview-inner {
  width: 100%;
  height: 100%;
  overflow: hidden;
  border-radius: 4px;
}

.template-card__placeholder {
  display: flex;
  height: 100%;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.template-card__more {
  position: absolute;
  right: 8px;
  bottom: 8px;
  padding: 0 6px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.65);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
}

.template-card__type {
  position: absolute;
  left: 8px;
  top: 8px;
  padding: 0 6px;
  border-radius: 4px;
  background: rgba(64, 158, 255, 0.9);
  color: #fff;
  font-size: 12px;
  line-height: 18px;
}

.template-card__star {
  position: absolute;
  right: 6px;
  top: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border: none;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.85);
  color: var(--el-text-color-secondary);
  cursor: pointer;
}

.template-card__star.is-active {
  color: #f7ba2a;
}

.template-card__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px 12px;
}

.template-card__title {
  margin: 0;
  overflow: hidden;
  font-size: 15px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.template-card__desc {
  margin: 0;
  overflow: hidden;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  height: 32px;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.template-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  min-height: 22px;
}

.template-card__muted {
  color: var(--el-text-color-placeholder);
  font-size: 12px;
}

.template-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.template-card__actions {
  display: inline-flex;
  align-items: center;
}
</style>
