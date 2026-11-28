<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh, Search, Setting } from '@element-plus/icons-vue'
import TemplateCard from '@/components/template/TemplateCard.vue'
import TemplateDetailDrawer from '@/components/template/TemplateDetailDrawer.vue'
import TemplateCategoryDialog from '@/components/template/TemplateCategoryDialog.vue'
import { favoriteTemplate, instantiateTemplate, listTemplateCategories, listTemplates, unfavoriteTemplate } from '@/api/template'
import { previewSavedDataset } from '@/api/dataset'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import type {
  DatasetPreviewColumn,
  TemplateCategoryVO,
  TemplateQuery,
  TemplateVO,
} from '@/types/api'
import {
  favoriteToggled,
  isPickMode,
  saveUnresolvedBindings,
  validatePageName,
} from '@/utils/template'

/**
 * 模板市场（P1）：搜索 / 分类 / 类型 / 仅看收藏 / 分页；
 * 卡片懒渲染快照预览；详情抽屉大预览；使用模板实例化并跳转设计器。
 * /template?pick=1 为「从模板新建」模式：选中卡片直接实例化。
 */
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const pickMode = computed(() => isPickMode(route.query as Record<string, unknown>))
const canManageCategory = computed(
  () => hasPerm(userStore.permissions, 'template:edit') && userStore.isAdmin,
)

const loading = ref(false)
const list = ref<TemplateVO[]>([])
const categories = ref<TemplateCategoryVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(12)

/** 卡片预览的数据行 / 列定义（按数据集 id 缓存，避免滚动时重复请求） */
const previewRows = ref<Record<number, Record<string, unknown>[]>>({})
const previewColumns = ref<Record<number, DatasetPreviewColumn[]>>({})
const previewLoading = ref(false)

const query = reactive<{
  keyword: string
  categoryId: number | null
  type: string
  favorite: boolean
}>({
  keyword: '',
  categoryId: null,
  type: 'ALL',
  favorite: false,
})

/* ------------------------------ 列表加载 ------------------------------ */

function buildQuery(): TemplateQuery {
  return {
    pageNum: pageNum.value,
    pageSize: pageSize.value,
    keyword: query.keyword.trim() || undefined,
    categoryId: query.categoryId ?? undefined,
    type: query.type === 'ALL' ? undefined : query.type,
    favorite: query.favorite || undefined,
  }
}

async function loadTemplates(): Promise<void> {
  loading.value = true
  try {
    const page = await listTemplates(buildQuery())
    list.value = page.records
    total.value = page.total
    void loadPreviewData(page.records)
  } finally {
    loading.value = false
  }
}

/**
 * 为卡片预览拉取引用数据集的样例数据（按 datasetId 去重 + 缓存）。
 * 无 dataset:list 权限或接口失败时静默跳过，卡片显示占位。
 */
async function loadPreviewData(templates: TemplateVO[]): Promise<void> {
  const ids = [...new Set(templates.flatMap((item) => item.datasets.map((ref) => ref.datasetId)))]
  const todo = ids.filter((id) => !(id in previewRows.value) && !(id in previewColumns.value))
  if (todo.length === 0) {
    return
  }
  previewLoading.value = true
  try {
    const results = await Promise.all(
      todo.map(async (id) => {
        try {
          return { id, preview: await previewSavedDataset(id, { params: {} }) }
        } catch {
          return { id, preview: null }
        }
      }),
    )
    const nextRows = { ...previewRows.value }
    const nextColumns = { ...previewColumns.value }
    for (const result of results) {
      if (result.preview) {
        nextRows[result.id] = result.preview.rows
        nextColumns[result.id] = result.preview.columns
      }
    }
    previewRows.value = nextRows
    previewColumns.value = nextColumns
  } finally {
    previewLoading.value = false
  }
}

async function loadCategories(): Promise<void> {
  try {
    categories.value = await listTemplateCategories(true)
  } catch {
    categories.value = []
  }
}

function handleSearch(): void {
  pageNum.value = 1
  void loadTemplates()
}

function handleReset(): void {
  query.keyword = ''
  query.categoryId = null
  query.type = 'ALL'
  query.favorite = false
  handleSearch()
}

function handlePageChange(page: number): void {
  pageNum.value = page
  void loadTemplates()
}

function handleSizeChange(size: number): void {
  pageSize.value = size
  pageNum.value = 1
  void loadTemplates()
}

/* ------------------------------ 收藏 ------------------------------ */

async function handleFavorite(template: TemplateVO): Promise<void> {
  const next = !template.favorite
  try {
    const result = next ? await favoriteTemplate(template.id) : await unfavoriteTemplate(template.id)
    const index = list.value.findIndex((item) => item.id === template.id)
    if (index >= 0) {
      list.value[index] = favoriteToggled(list.value[index], result.favorite)
    }
    // 仅看收藏视图下取消收藏应立即从列表移除
    if (query.favorite && !result.favorite) {
      list.value = list.value.filter((item) => item.id !== template.id)
      total.value = Math.max(0, total.value - 1)
    }
  } catch {
    // request 拦截器已提示错误
  }
}

/* ------------------------------ 详情抽屉 ------------------------------ */

const detailVisible = ref(false)
const detailId = ref<number | null>(null)

function openPreview(template: TemplateVO): void {
  detailId.value = template.id
  detailVisible.value = true
}

/* ------------------------------ 使用模板 ------------------------------ */

const useVisible = ref(false)
const useSubmitting = ref(false)
const useTarget = ref<TemplateVO | null>(null)
const pageName = ref('')
const nameError = ref('')

function openUse(template: TemplateVO): void {
  useTarget.value = template
  pageName.value = template.name.slice(0, 64)
  nameError.value = ''
  useVisible.value = true
}

async function handleUseConfirm(): Promise<void> {
  const target = useTarget.value
  if (!target) {
    return
  }
  const error = validatePageName(pageName.value)
  nameError.value = error ?? ''
  if (error) {
    return
  }
  useSubmitting.value = true
  try {
    const result = await instantiateTemplate(target.id, { name: pageName.value.trim() })
    if (result.unresolvedBindings.length > 0) {
      // 交给设计器读取并高亮：顶部提示条 + 组件红点
      saveUnresolvedBindings(result.pageId, result.unresolvedBindings)
      ElMessage.warning(
        `页面已创建，有 ${result.unresolvedBindings.length} 个组件未匹配到数据集，请在设计器中重新绑定`,
      )
    } else {
      ElMessage.success('页面已创建')
    }
    useVisible.value = false
    await router.push(`/designer/${result.pageId}`)
  } finally {
    useSubmitting.value = false
  }
}

/* ------------------------------ 分类管理 ------------------------------ */

const categoryVisible = ref(false)

async function handleCategoryChanged(): Promise<void> {
  await loadCategories()
  await loadTemplates()
}

/* ------------------------------ 初始化 ------------------------------ */

onMounted(() => {
  void loadCategories()
  void loadTemplates()
})

// 从菜单再次进入 /template（或退出 pick 模式）时重置分页
watch(
  () => route.fullPath,
  () => {
    pageNum.value = 1
    void loadTemplates()
  },
)
</script>

<template>
  <div class="template-market">
    <el-card shadow="never" class="template-market__header">
      <div class="template-market__intro">
        <div>
          <h3 class="template-market__title">模板市场</h3>
          <p class="template-market__subtitle">
            复用整页大屏与组件模板：一键创建页面，数据绑定不匹配时可在设计器中重新绑定。
          </p>
        </div>
        <el-button v-if="canManageCategory" :icon="Setting" @click="categoryVisible = true">
          分类管理
        </el-button>
      </div>
      <el-alert
        v-if="pickMode"
        class="template-market__pick"
        type="warning"
        :closable="false"
        show-icon
        title="从模板新建：选择一个模板后将立即创建页面并进入设计器"
      />
      <div class="template-market__filters">
        <el-input
          v-model="query.keyword"
          placeholder="搜索模板名称 / 描述 / 标签"
          clearable
          class="template-market__keyword"
          :prefix-icon="Search"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        />
        <el-select v-model="query.categoryId" clearable placeholder="全部分类" class="template-market__select">
          <el-option v-for="category in categories" :key="category.id" :label="category.name" :value="category.id" />
        </el-select>
        <el-radio-group v-model="query.type" @change="handleSearch">
          <el-radio-button value="ALL">全部</el-radio-button>
          <el-radio-button value="PAGE">整页模板</el-radio-button>
          <el-radio-button value="COMPONENT">组件模板</el-radio-button>
        </el-radio-group>
        <el-checkbox v-model="query.favorite" @change="handleSearch">仅看收藏</el-checkbox>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
    </el-card>

    <div v-loading="loading" class="template-market__body">
      <div v-if="list.length > 0" class="template-market__grid">
        <TemplateCard
          v-for="template in list"
          :key="template.id"
          :template="template"
          :rows="previewRows"
          :columns="previewColumns"
          :loading="previewLoading"
          @preview="openPreview"
          @use="openUse"
          @favorite="handleFavorite"
        />
      </div>
      <el-empty
        v-else-if="!loading"
        :description="query.favorite ? '还没有收藏的模板，点击卡片右上角星标即可收藏' : '没有匹配的模板'"
      />
      <div class="template-market__pagination">
        <el-pagination
          :current-page="pageNum"
          :page-size="pageSize"
          :page-sizes="[12, 24, 48]"
          :total="total"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </div>

    <TemplateDetailDrawer
      v-model="detailVisible"
      :template-id="detailId"
      :pick-mode="pickMode"
      @use="openUse"
    />

    <el-dialog v-model="useVisible" title="使用此模板" width="460px" destroy-on-close>
      <el-alert
        v-if="pickMode"
        class="template-market__use-tip"
        type="info"
        :closable="false"
        show-icon
        title="将按模板内容创建新页面并进入设计器"
      />
      <el-form label-width="90px" @submit.prevent>
        <el-form-item label="页面名称" :error="nameError">
          <el-input
            v-model="pageName"
            maxlength="64"
            show-word-limit
            placeholder="请输入新页面名称"
            @keyup.enter="handleUseConfirm"
          />
        </el-form-item>
        <el-form-item v-if="useTarget" label="来源模板">
          <span class="template-market__use-name">{{ useTarget.name }}</span>
          <el-tag v-if="useTarget.categoryName" size="small" effect="plain" type="info">
            {{ useTarget.categoryName }}
          </el-tag>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="useVisible = false">取消</el-button>
        <el-button type="primary" :loading="useSubmitting" @click="handleUseConfirm">
          创建页面
        </el-button>
      </template>
    </el-dialog>

    <TemplateCategoryDialog v-if="canManageCategory" v-model="categoryVisible" @changed="handleCategoryChanged" />
  </div>
</template>

<style scoped>
.template-market {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.template-market__header {
  border: none;
}

.template-market__intro {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 12px;
}

.template-market__title {
  margin: 0 0 4px;
  font-size: 18px;
}

.template-market__subtitle {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.template-market__pick {
  margin-bottom: 12px;
}

.template-market__filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.template-market__keyword {
  width: 260px;
}

.template-market__select {
  width: 160px;
}

.template-market__body {
  min-height: 320px;
}

.template-market__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(320px, 1fr));
  gap: 16px;
}

.template-market__pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.template-market__use-tip {
  margin-bottom: 12px;
}

.template-market__use-name {
  margin-right: 8px;
  font-weight: 600;
}
</style>
