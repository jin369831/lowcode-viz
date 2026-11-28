<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Bottom, Collection, CopyDocument, Delete, Plus, Refresh, Top, Upload } from '@element-plus/icons-vue'
import { useComponentEditor } from '@/composables/useComponentEditor'
import { validateImageFile } from '@/utils/workbench'
import {
  MAX_COMPONENT_FILTERS,
  isValueLessOp,
  validateComponentFilter,
} from '@/utils/componentFilter'
import { COMPONENT_FILTER_OPS } from '@/types/api'
import type { ComponentFilter } from '@/types/api'
import {
  MAX_PREVIEW_ROWS,
  METRIC_AGG_OPTIONS,
  MIN_COMPONENT_HEIGHT,
  MIN_COMPONENT_WIDTH,
  componentMeta,
  type CanvasSize,
} from '@/utils/designer'
import type {
  DatasetField,
  DatasetOption,
  PageComponent,
} from '@/types/api'

/**
 * 设计器右侧属性面板：
 * - 选中组件的基础信息（名称、位置、尺寸、层级）与复制/删除/层级操作；
 * - 「样式」Tab：按组件类型展示各自的 props 配置；
 * - 「数据」Tab：数据集、维度、指标（字段 + 聚合 + 展示名）、行数上限与刷新。
 *
 * 属性读写全部委托给 useComponentEditor，面板只负责界面绑定。
 */
const props = defineProps<{
  /** 当前选中组件；未选中时为 null */
  selected: PageComponent | null
  canvas: CanvasSize
  datasetOptions: DatasetOption[]
  /** 读取某数据集的字段列表 */
  fieldsFor: (datasetId: number | null | undefined) => DatasetField[]
  /** 读取组件绑定的预览行（指标卡聚合预览用） */
  rowsFor: (component: PageComponent) => Record<string, unknown>[] | undefined
  ensureDataset: (datasetId: number) => Promise<void>
  refreshDataset: (datasetId: number, filters?: readonly ComponentFilter[]) => Promise<void>
  commit: () => void
  /** 是否可把当前组件存为组件模板（template:add 且页面已保存） */
  canSaveTemplate?: boolean
}>()

const emit = defineEmits<{
  front: []
  back: []
  duplicate: []
  remove: []
  saveTemplate: []
}>()

const activeTab = ref<'style' | 'data'>('style')

const editor = useComponentEditor({
  selected: () => props.selected ?? undefined,
  canvasSize: () => props.canvas,
  commit: () => props.commit(),
  ensureDataset: (datasetId) => props.ensureDataset(datasetId),
  refreshDataset: (datasetId, filters) => props.refreshDataset(datasetId, filters),
  fieldsFor: (datasetId) => props.fieldsFor(datasetId),
  rowsFor: (component) => props.rowsFor(component),
})

const {
  selPropString,
  selPropNumber,
  selPropBoolean,
  setProp,
  setBase,
  selectedFields,
  selectedStatPreview,
  setDatasetId,
  setDimensionField,
  addMetric,
  setMetricField,
  setMetricAgg,
  setName,
  setMetricLabel,
  removeMetric,
  setLimit,
  refreshSelectedData,
} = editor

const typeLabel = computed(() =>
  props.selected ? componentMeta(props.selected.compType).label : '',
)

/* ---------------------- 组件级数据过滤（P1） ---------------------- */
// filters 存在 data 上：契约要求随组件一起保存，未绑定数据集时禁用编辑。
const filterRows = computed<ComponentFilter[]>(() => props.selected?.data?.filters ?? [])
const hasDataset = computed(() => Boolean(props.selected?.data?.datasetId))
/** 文本 / 图片组件不取数，不需要过滤条件 */
const showFilterSection = computed(() => {
  const type = props.selected?.compType
  return Boolean(type) && type !== 'TEXT' && type !== 'IMAGE'
})

/** 单行校验：尚未填写完整的新行不提前报错 */
function filterRowError(filter: ComponentFilter): string {
  if (!filter.field.trim() && !filter.value.trim()) {
    return ''
  }
  if (filter.field.trim() && !filter.value.trim() && isValueLessOp(filter.op)) {
    return ''
  }
  return validateComponentFilter(filter) ?? ''
}

/** 写回组件 data.filters 并记入撤销栈；条件变化后按新签名重新取数 */
function commitFilters(next: ComponentFilter[]): void {
  const item = props.selected
  if (!item?.data) {
    return
  }
  item.data.filters = next.slice(0, MAX_COMPONENT_FILTERS)
  props.commit()
  const datasetId = item.data.datasetId
  if (datasetId) {
    // 缓存键随过滤签名变化，这里主动拉取新条件下的数据供画布渲染
    void props.refreshDataset(datasetId, item.data.filters)
  }
}

function addFilter(): void {
  if (!hasDataset.value) {
    return
  }
  if (filterRows.value.length >= MAX_COMPONENT_FILTERS) {
    ElMessage.warning(`组件过滤条件最多 ${MAX_COMPONENT_FILTERS} 条`)
    return
  }
  commitFilters([...filterRows.value, { field: '', op: 'EQ', value: '' }])
}

function updateFilter(index: number, patch: Partial<ComponentFilter>): void {
  if (!hasDataset.value) {
    return
  }
  commitFilters(filterRows.value.map((item, i) => (i === index ? { ...item, ...patch } : { ...item })))
}

function removeFilterAt(index: number): void {
  commitFilters(filterRows.value.filter((_, i) => i !== index))
}

/** 操作符变更：el-select 的值先收敛为 ComponentFilterOp */
function setFilterOp(index: number, value: unknown): void {
  updateFilter(index, { op: value as ComponentFilter['op'] })
}

/** 隐藏的文件选择框（图片组件本地上传用） */
const imageInputRef = ref<HTMLInputElement | null>(null)

/** 打开发起图片选择 */
function triggerImageUpload(): void {
  imageInputRef.value?.click()
}

/**
 * 图片组件上传：仅接受 image/* 且 ≤512KB，读取为 Data URL 写入 props.url。
 * 校验或读取失败时 ElMessage 提示，原地址保持不变。
 */
function handleImageFile(event: Event): void {
  const input = event.target as HTMLInputElement | null
  const file = input?.files?.[0] ?? null
  // 允许连续选择同一张图片（清空 value 以便再次触发 change）
  if (input) {
    input.value = ''
  }
  const check = validateImageFile(file)
  if (!check.ok) {
    ElMessage.error(check.message)
    return
  }
  if (!file) {
    return
  }
  const reader = new FileReader()
  reader.onload = () => {
    const dataUrl = typeof reader.result === 'string' ? reader.result : ''
    if (!dataUrl.startsWith('data:image/')) {
      ElMessage.error('图片读取失败，请重试')
      return
    }
    setProp('url', dataUrl)
    ElMessage.success('图片已上传')
  }
  reader.onerror = () => {
    ElMessage.error('图片读取失败，请重试')
  }
  reader.readAsDataURL(file)
}
</script>

<template>
  <aside class="designer__side designer__props">
    <div class="designer__side-title">
      属性
      <span v-if="props.selected" class="designer__side-sub">{{ typeLabel }}</span>
    </div>

    <el-empty
      v-if="!props.selected"
      description="选中画布中的组件后，在此配置属性"
      :image-size="80"
    />

    <template v-else>
      <div class="designer__props-toolbar">
        <el-button-group>
          <el-button size="small" :icon="Top" title="置于顶层" @click="emit('front')" />
          <el-button size="small" :icon="Bottom" title="置于底层" @click="emit('back')" />
          <el-button
            size="small"
            :icon="CopyDocument"
            title="复制组件"
            @click="emit('duplicate')"
          />
          <el-button size="small" :icon="Delete" title="删除组件" @click="emit('remove')" />
        </el-button-group>
        <!-- 把当前组件（含数据绑定）保存为可复用组件模板 -->
        <el-button
          v-if="props.canSaveTemplate"
          size="small"
          :icon="Collection"
          class="designer__props-template"
          @click="emit('saveTemplate')"
        >
          存为组件模板
        </el-button>
      </div>

      <el-form label-position="top" size="small" class="designer__form">
        <div class="designer__form-row">
          <el-form-item label="名称">
            <el-input :model-value="props.selected.name" maxlength="64" @update:model-value="setName" />
          </el-form-item>
        </div>
        <div class="designer__form-row designer__form-row--4">
          <el-form-item label="X">
            <el-input-number
              :model-value="props.selected.x"
              :min="0"
              :controls="false"
              @change="setBase('x', $event)"
            />
          </el-form-item>
          <el-form-item label="Y">
            <el-input-number
              :model-value="props.selected.y"
              :min="0"
              :controls="false"
              @change="setBase('y', $event)"
            />
          </el-form-item>
          <el-form-item label="宽">
            <el-input-number
              :model-value="props.selected.w"
              :min="MIN_COMPONENT_WIDTH"
              :controls="false"
              @change="setBase('w', $event)"
            />
          </el-form-item>
          <el-form-item label="高">
            <el-input-number
              :model-value="props.selected.h"
              :min="MIN_COMPONENT_HEIGHT"
              :controls="false"
              @change="setBase('h', $event)"
            />
          </el-form-item>
        </div>
        <div class="designer__form-row">
          <el-form-item label="层级 zIndex">
            <el-input-number
              :model-value="props.selected.zIndex"
              :min="0"
              :controls="false"
              @change="setBase('zIndex', $event)"
            />
          </el-form-item>
        </div>
      </el-form>

      <el-tabs v-model="activeTab" class="designer__tabs">
        <el-tab-pane label="样式" name="style">
          <el-form label-position="top" size="small" class="designer__form">
            <template v-if="props.selected.compType === 'BAR'">
              <el-form-item label="标题">
                <el-input :model-value="selPropString('title')" @update:model-value="setProp('title', $event)" />
              </el-form-item>
              <el-form-item label="图例 / 数值标签">
                <div class="designer__switch-row">
                  <el-switch
                    :model-value="selPropBoolean('showLegend', true)"
                    @update:model-value="setProp('showLegend', $event)"
                  />
                  <span class="designer__switch-label">图例</span>
                  <el-switch
                    :model-value="selPropBoolean('showLabel', false)"
                    @update:model-value="setProp('showLabel', $event)"
                  />
                  <span class="designer__switch-label">标签</span>
                </div>
              </el-form-item>
              <el-form-item label="横向条形">
                <el-switch
                  :model-value="selPropBoolean('horizontal', false)"
                  @update:model-value="setProp('horizontal', $event)"
                />
              </el-form-item>
              <el-form-item label="配色">
                <el-select
                  :model-value="selPropString('colorScheme', 'default')"
                  @update:model-value="setProp('colorScheme', $event)"
                >
                  <el-option label="默认" value="default" />
                  <el-option label="暖色" value="warm" />
                  <el-option label="冷色" value="cool" />
                  <el-option label="深色" value="dark" />
                </el-select>
              </el-form-item>
              <el-form-item label="单位">
                <el-input :model-value="selPropString('unit')" @update:model-value="setProp('unit', $event)" />
              </el-form-item>
            </template>

            <template v-else-if="props.selected.compType === 'LINE'">
              <el-form-item label="标题">
                <el-input :model-value="selPropString('title')" @update:model-value="setProp('title', $event)" />
              </el-form-item>
              <el-form-item label="图例 / 平滑 / 面积">
                <div class="designer__switch-row">
                  <el-switch
                    :model-value="selPropBoolean('showLegend', true)"
                    @update:model-value="setProp('showLegend', $event)"
                  />
                  <span class="designer__switch-label">图例</span>
                  <el-switch
                    :model-value="selPropBoolean('smooth', true)"
                    @update:model-value="setProp('smooth', $event)"
                  />
                  <span class="designer__switch-label">平滑</span>
                  <el-switch
                    :model-value="selPropBoolean('area', false)"
                    @update:model-value="setProp('area', $event)"
                  />
                  <span class="designer__switch-label">面积</span>
                </div>
              </el-form-item>
              <el-form-item label="配色">
                <el-select
                  :model-value="selPropString('colorScheme', 'default')"
                  @update:model-value="setProp('colorScheme', $event)"
                >
                  <el-option label="默认" value="default" />
                  <el-option label="暖色" value="warm" />
                  <el-option label="冷色" value="cool" />
                  <el-option label="深色" value="dark" />
                </el-select>
              </el-form-item>
              <el-form-item label="单位">
                <el-input :model-value="selPropString('unit')" @update:model-value="setProp('unit', $event)" />
              </el-form-item>
            </template>

            <template v-else-if="props.selected.compType === 'PIE'">
              <el-form-item label="标题">
                <el-input :model-value="selPropString('title')" @update:model-value="setProp('title', $event)" />
              </el-form-item>
              <el-form-item label="图例 / 环形 / 标签">
                <div class="designer__switch-row">
                  <el-switch
                    :model-value="selPropBoolean('showLegend', true)"
                    @update:model-value="setProp('showLegend', $event)"
                  />
                  <span class="designer__switch-label">图例</span>
                  <el-switch
                    :model-value="selPropBoolean('donut', false)"
                    @update:model-value="setProp('donut', $event)"
                  />
                  <span class="designer__switch-label">环形</span>
                  <el-switch
                    :model-value="selPropBoolean('showLabel', true)"
                    @update:model-value="setProp('showLabel', $event)"
                  />
                  <span class="designer__switch-label">标签</span>
                </div>
              </el-form-item>
              <el-form-item label="配色">
                <el-select
                  :model-value="selPropString('colorScheme', 'default')"
                  @update:model-value="setProp('colorScheme', $event)"
                >
                  <el-option label="默认" value="default" />
                  <el-option label="暖色" value="warm" />
                  <el-option label="冷色" value="cool" />
                  <el-option label="深色" value="dark" />
                </el-select>
              </el-form-item>
              <el-form-item label="单位">
                <el-input :model-value="selPropString('unit')" @update:model-value="setProp('unit', $event)" />
              </el-form-item>
            </template>

            <template v-else-if="props.selected.compType === 'TABLE'">
              <el-form-item label="标题">
                <el-input :model-value="selPropString('title')" @update:model-value="setProp('title', $event)" />
              </el-form-item>
              <el-form-item label="斑马纹 / 表头">
                <div class="designer__switch-row">
                  <el-switch
                    :model-value="selPropBoolean('stripe', true)"
                    @update:model-value="setProp('stripe', $event)"
                  />
                  <span class="designer__switch-label">斑马纹</span>
                  <el-switch
                    :model-value="selPropBoolean('showHeader', true)"
                    @update:model-value="setProp('showHeader', $event)"
                  />
                  <span class="designer__switch-label">表头</span>
                </div>
              </el-form-item>
              <el-form-item label="每页行数">
                <el-input-number
                  :model-value="selPropNumber('pageSize', 10)"
                  :min="1"
                  :max="100"
                  @change="setProp('pageSize', $event)"
                />
              </el-form-item>
            </template>

            <template v-else-if="props.selected.compType === 'TEXT'">
              <el-form-item label="文本内容">
                <el-input
                  type="textarea"
                  :rows="3"
                  :model-value="selPropString('content')"
                  @update:model-value="setProp('content', $event)"
                />
              </el-form-item>
              <el-form-item label="字号 / 颜色 / 加粗">
                <div class="designer__switch-row">
                  <el-input-number
                    :model-value="selPropNumber('fontSize', 20)"
                    :min="10"
                    :max="96"
                    @change="setProp('fontSize', $event)"
                  />
                  <el-color-picker
                    :model-value="selPropString('color', '#ffffff')"
                    @update:model-value="setProp('color', $event)"
                  />
                  <el-switch
                    :model-value="selPropBoolean('bold', false)"
                    @update:model-value="setProp('bold', $event)"
                  />
                  <span class="designer__switch-label">加粗</span>
                </div>
              </el-form-item>
              <el-form-item label="对齐">
                <el-select
                  :model-value="selPropString('align', 'left')"
                  @update:model-value="setProp('align', $event)"
                >
                  <el-option label="左对齐" value="left" />
                  <el-option label="居中" value="center" />
                  <el-option label="右对齐" value="right" />
                </el-select>
              </el-form-item>
            </template>

            <template v-else-if="props.selected.compType === 'IMAGE'">
              <el-form-item label="图片地址">
                <el-input
                  :model-value="selPropString('url')"
                  placeholder="https://..."
                  @update:model-value="setProp('url', $event)"
                />
              </el-form-item>
              <el-form-item label="上传图片">
                <div class="designer__upload">
                  <el-button size="small" :icon="Upload" @click="triggerImageUpload">
                    选择本地图片
                  </el-button>
                  <span class="designer__upload-hint">≤ 512KB，图片会转为 Data URL 内嵌</span>
                  <input
                    ref="imageInputRef"
                    class="designer__file-input"
                    type="file"
                    accept="image/*"
                    @change="handleImageFile"
                  />
                </div>
              </el-form-item>
              <el-form-item v-if="selPropString('url')" label="当前图片">
                <img class="designer__image-preview" :src="selPropString('url')" alt="图片预览" />
              </el-form-item>
              <el-form-item label="填充方式">
                <el-select
                  :model-value="selPropString('fit', 'cover')"
                  @update:model-value="setProp('fit', $event)"
                >
                  <el-option label="铺满裁剪 cover" value="cover" />
                  <el-option label="完整显示 contain" value="contain" />
                </el-select>
              </el-form-item>
            </template>

            <template v-else-if="props.selected.compType === 'STAT'">
              <el-form-item label="标题">
                <el-input :model-value="selPropString('title')" @update:model-value="setProp('title', $event)" />
              </el-form-item>
              <el-form-item label="前缀 / 单位 / 精度">
                <div class="designer__switch-row">
                  <el-input
                    style="width: 72px"
                    :model-value="selPropString('prefix')"
                    placeholder="前缀"
                    @update:model-value="setProp('prefix', $event)"
                  />
                  <el-input
                    style="width: 72px"
                    :model-value="selPropString('unit')"
                    placeholder="单位"
                    @update:model-value="setProp('unit', $event)"
                  />
                  <el-input-number
                    :model-value="selPropNumber('precision', 0)"
                    :min="0"
                    :max="6"
                    @change="setProp('precision', $event)"
                  />
                </div>
              </el-form-item>
              <el-form-item label="数值颜色">
                <el-color-picker
                  :model-value="selPropString('color', '#36cfc9')"
                  @update:model-value="setProp('color', $event)"
                />
              </el-form-item>
            </template>
          </el-form>
        </el-tab-pane>

        <el-tab-pane v-if="props.selected" label="数据" name="data">
          <el-form label-position="top" size="small" class="designer__form">
            <el-form-item label="数据集">
              <el-select
                :model-value="props.selected.data?.datasetId ?? ''"
                placeholder="请选择数据集"
                clearable
                filterable
                @update:model-value="setDatasetId($event)"
              >
                <el-option
                  v-for="item in props.datasetOptions"
                  :key="item.id"
                  :label="item.name"
                  :value="item.id"
                />
              </el-select>
            </el-form-item>

            <template v-if="props.selected.data?.datasetId">
              <el-form-item label="维度字段">
                <el-select
                  :model-value="props.selected.data.dimensionField"
                  placeholder="请选择维度字段"
                  clearable
                  filterable
                  @update:model-value="setDimensionField($event ?? '')"
                >
                  <el-option
                    v-for="field in selectedFields"
                    :key="field.columnName"
                    :label="`${field.columnLabel || field.columnName}（${field.columnName}）`"
                    :value="field.columnName"
                  />
                </el-select>
              </el-form-item>

              <el-form-item label="指标（可多个）">
                <div
                  v-for="(metric, index) in props.selected.data.metrics"
                  :key="index"
                  class="designer__metric-row"
                >
                  <el-select
                    :model-value="metric.field"
                    placeholder="字段"
                    filterable
                    class="designer__metric-field"
                    @update:model-value="setMetricField(index, $event ?? '')"
                  >
                    <el-option
                      v-for="field in selectedFields"
                      :key="field.columnName"
                      :label="`${field.columnLabel || field.columnName}（${field.columnName}）`"
                      :value="field.columnName"
                    />
                  </el-select>
                  <el-select
                    :model-value="metric.agg"
                    class="designer__metric-agg"
                    @update:model-value="setMetricAgg(index, $event)"
                  >
                    <el-option
                      v-for="agg in METRIC_AGG_OPTIONS"
                      :key="agg.value"
                      :label="agg.label"
                      :value="agg.value"
                    />
                  </el-select>
                  <el-input
                    :model-value="metric.label"
                    placeholder="展示名"
                    class="designer__metric-label"
                    @update:model-value="setMetricLabel(index, $event)"
                  />
                  <el-button
                    :icon="Delete"
                    circle
                    size="small"
                    title="删除指标"
                    @click="removeMetric(index)"
                  />
                </div>
                <el-button :icon="Refresh" size="small" @click="addMetric">添加指标</el-button>
              </el-form-item>

              <el-form-item label="行数上限">
                <el-input-number
                  :model-value="props.selected.data.limit"
                  :min="1"
                  :max="MAX_PREVIEW_ROWS"
                  @change="setLimit($event)"
                />
              </el-form-item>

              <!-- 组件级过滤（P1）：多条 AND，随组件一起保存 -->
              <el-form-item v-if="showFilterSection" label="组件过滤">
                <div class="designer__filters">
                  <div v-for="(filter, index) in filterRows" :key="index" class="designer__filter-item">
                    <div class="designer__filter-row">
                      <el-select
                        class="designer__filter-field"
                        :model-value="filter.field"
                        placeholder="字段"
                        filterable
                        allow-create
                        default-first-option
                        :disabled="!hasDataset"
                        @change="updateFilter(index, { field: String($event ?? '') })"
                      >
                        <el-option
                          v-for="field in selectedFields"
                          :key="field.columnName"
                          :label="`${field.columnLabel || field.columnName}（${field.columnName}）`"
                          :value="field.columnName"
                        />
                      </el-select>
                      <el-select
                        class="designer__filter-op"
                        :model-value="filter.op"
                        :disabled="!hasDataset"
                        @change="setFilterOp(index, $event)"
                      >
                        <el-option
                          v-for="op in COMPONENT_FILTER_OPS"
                          :key="op.value"
                          :label="op.label"
                          :value="op.value"
                        />
                      </el-select>
                      <el-input
                        v-if="!isValueLessOp(filter.op)"
                        class="designer__filter-value"
                        :model-value="filter.value"
                        placeholder="值（IN 用英文逗号分隔）"
                        :disabled="!hasDataset"
                        @change="updateFilter(index, { value: $event })"
                      />
                      <el-button
                        :icon="Delete"
                        circle
                        size="small"
                        title="删除过滤条件"
                        :disabled="!hasDataset"
                        @click="removeFilterAt(index)"
                      />
                    </div>
                    <div v-if="filterRowError(filter)" class="designer__filter-error">
                      {{ filterRowError(filter) }}
                    </div>
                  </div>
                  <el-button
                    size="small"
                    :icon="Plus"
                    :disabled="!hasDataset || filterRows.length >= MAX_COMPONENT_FILTERS"
                    @click="addFilter"
                  >
                    添加条件
                  </el-button>
                  <div class="designer__filter-hint">
                    <template v-if="hasDataset">
                      多条条件之间为 AND，最多 {{ MAX_COMPONENT_FILTERS }} 条；「为空 / 不为空」无需填写值。
                    </template>
                    <template v-else>选择数据集后可配置组件过滤条件。</template>
                  </div>
                </div>
              </el-form-item>

              <el-form-item>
                <el-button size="small" :icon="Refresh" @click="refreshSelectedData">
                  刷新预览数据
                </el-button>
                <span v-if="selectedStatPreview !== null" class="designer__stat-preview">
                  聚合结果：{{ selectedStatPreview }}
                </span>
              </el-form-item>
            </template>

            <el-alert
              v-else
              type="info"
              :closable="false"
              show-icon
              title="选择数据集后可配置维度与指标，画布会实时渲染预览数据"
            />
          </el-form>
        </el-tab-pane>
      </el-tabs>
    </template>
  </aside>
</template>
