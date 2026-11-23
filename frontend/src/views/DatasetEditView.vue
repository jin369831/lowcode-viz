<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Delete, Plus, VideoPlay } from '@element-plus/icons-vue'
import {
  createDataset,
  getDataset,
  previewDataset,
  previewSavedDataset,
  updateDataset,
} from '@/api/dataset'
import { listDataSources } from '@/api/datasource'
import { useUserStore } from '@/stores/user'
import { hasPerm } from '@/utils/permissions'
import {
  buildDefaultParamValues,
  findMissingRequiredParams,
  formatPreviewCell,
  syncFieldsFromPreview,
  validateDatasetParams,
} from '@/utils/dataset'
import type {
  DatasetField,
  DatasetFieldFormat,
  DatasetParam,
  DatasetParamType,
  DatasetPayload,
  DatasetPreview,
  DataSourceVO,
} from '@/types/api'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const canAdd = computed(() => hasPerm(userStore.permissions, 'dataset:add'))
const canEdit = computed(() => hasPerm(userStore.permissions, 'dataset:edit'))

/** 路由参数 id 为 new 表示新建 */
const datasetId = computed(() => String(route.params.id ?? ''))
const isNew = computed(() => datasetId.value === 'new')
/** 新建需要 dataset:add，编辑需要 dataset:edit */
const canSave = computed(() => (isNew.value ? canAdd.value : canEdit.value))

/* ------------------------------ 基础状态 ------------------------------ */
const loading = ref(false)
const saving = ref(false)
const previewing = ref(false)

const datasourceOptions = ref<DataSourceVO[]>([])
const preview = ref<DatasetPreview | null>(null)

const form = reactive({
  name: '',
  datasourceId: undefined as number | undefined,
  sqlText: '',
  description: '',
  status: 1,
})

const fields = ref<DatasetField[]>([])
const params = ref<DatasetParam[]>([])
/** 预览参数输入值，与 params 下标一一对应（不参与保存） */
const previewValues = ref<string[]>([])

/** 保存前/预览前的快照，用于判断是否有未保存修改 */
const baseline = ref('')

function currentSnapshot(): string {
  return JSON.stringify({
    name: form.name,
    datasourceId: form.datasourceId,
    sqlText: form.sqlText,
    description: form.description,
    status: form.status,
    fields: fields.value,
    params: params.value,
  })
}

const isDirty = computed(() => currentSnapshot() !== baseline.value)

/** 已保存且无改动时走 /{id}/preview（权限 dataset:list），否则走 /preview（权限 dataset:add） */
const canPreview = computed(() =>
  isNew.value || isDirty.value ? canAdd.value : true,
)

/* ------------------------------ 下拉选项 ------------------------------ */
function datasourceLabel(item: DataSourceVO): string {
  return item.type === 'H2'
    ? `${item.name}（H2，演示用）`
    : `${item.name}（${item.type}）`
}

async function loadDatasourceOptions(): Promise<void> {
  try {
    // 只允许选择启用状态的数据源
    const page = await listDataSources({ pageNum: 1, pageSize: 100, status: 1 })
    datasourceOptions.value = page.records
  } catch {
    // 错误提示由 request 拦截器统一处理
  }
}

/* ------------------------------ 数据加载 ------------------------------ */
function parseId(raw: string): number | null {
  if (!/^\d+$/.test(raw)) {
    return null
  }
  const id = Number(raw)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

function markClean(): void {
  baseline.value = currentSnapshot()
}

/** 按当前参数列表用默认值重置预览参数输入 */
function resetPreviewValues(): void {
  const defaults = buildDefaultParamValues(params.value)
  previewValues.value = params.value.map(
    (param) => defaults[param.paramName.trim()] ?? '',
  )
}

function applyDetail(detail: {
  name: string
  datasourceId: number
  sqlText: string
  description: string | null
  status: number
  fields: DatasetField[]
  params: DatasetParam[]
}): void {
  form.name = detail.name
  form.datasourceId = detail.datasourceId
  form.sqlText = detail.sqlText
  form.description = detail.description ?? ''
  form.status = detail.status
  fields.value = detail.fields.map((field, index) => ({
    ...field,
    sortNo: index + 1,
  }))
  params.value = detail.params.map((param, index) => ({
    ...param,
    sortNo: index + 1,
  }))
  resetPreviewValues()
}

async function loadDataset(id: number): Promise<void> {
  loading.value = true
  try {
    const detail = await getDataset(id)
    applyDetail(detail)
    markClean()
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    loading.value = false
  }
}

/* ------------------------------ 参数编辑 ------------------------------ */
const paramTypeOptions: Array<{ value: DatasetParamType; label: string }> = [
  { value: 'STRING', label: '文本' },
  { value: 'NUMBER', label: '数字' },
  { value: 'DATE', label: '日期' },
]

const formatOptions: Array<{ value: DatasetFieldFormat; label: string }> = [
  { value: 'number', label: '数字' },
  { value: 'percent', label: '百分比' },
  { value: 'date', label: '日期' },
  { value: 'datetime', label: '日期时间' },
]

/** 生成不与现有参数重名的默认参数名 */
function nextParamName(): string {
  const used = new Set(params.value.map((param) => param.paramName.trim()))
  let index = params.value.length + 1
  while (used.has(`param${index}`)) {
    index += 1
  }
  return `param${index}`
}

function addParam(): void {
  const index = params.value.length
  params.value.push({
    paramName: nextParamName(),
    paramLabel: `参数${index + 1}`,
    paramType: 'STRING',
    defaultValue: null,
    required: false,
    sortNo: index + 1,
  })
  previewValues.value.push('')
}

function removeParam(index: number): void {
  params.value.splice(index, 1)
  previewValues.value.splice(index, 1)
  params.value.forEach((param, i) => {
    param.sortNo = i + 1
  })
}

/** 参数名 → 预览值 的映射（预览与已保存预览接口的 params 入参） */
function currentParamValues(): Record<string, string> {
  const values: Record<string, string> = {}
  params.value.forEach((param, index) => {
    const name = param.paramName.trim()
    if (name) {
      values[name] = previewValues.value[index] ?? ''
    }
  })
  return values
}

/* ------------------------------ 校验 ------------------------------ */
function validateBeforePreview(): string | null {
  if (form.datasourceId === undefined) {
    return '请先选择数据源'
  }
  if (!form.sqlText.trim()) {
    return '请填写 SQL 语句'
  }
  const paramError = validateDatasetParams(params.value)
  if (paramError) {
    return paramError
  }
  const missing = findMissingRequiredParams(params.value, currentParamValues())
  if (missing.length > 0) {
    return `请填写必填的预览参数：${missing.join('、')}`
  }
  return null
}

function validateBeforeSave(): string | null {
  const name = form.name.trim()
  if (!name) {
    return '请输入数据集名称'
  }
  if (name.length > 64) {
    return '数据集名称不能超过 64 个字符'
  }
  if (form.datasourceId === undefined) {
    return '请选择数据源'
  }
  if (!form.sqlText.trim()) {
    return '请填写 SQL 语句'
  }
  return validateDatasetParams(params.value)
}

/* ------------------------------ 预览 / 保存 ------------------------------ */
function applyPreview(result: DatasetPreview): void {
  preview.value = result
  // 字段列表默认由预览结果的列生成，保留用户已改过的展示名等设置
  fields.value = syncFieldsFromPreview(
    fields.value,
    result.columns,
    result.rows,
  )
}

async function handlePreview(): Promise<void> {
  const error = validateBeforePreview()
  if (error) {
    ElMessage.warning(error)
    return
  }

  const datasourceId = form.datasourceId
  if (datasourceId === undefined) {
    return
  }

  previewing.value = true
  try {
    const values = currentParamValues()
    const result =
      isNew.value || isDirty.value
        ? await previewDataset({
            datasourceId,
            sqlText: form.sqlText.trim(),
            params: values,
          })
        : await previewSavedDataset(parseId(datasetId.value) ?? 0, {
            params: values,
          })
    applyPreview(result)
    ElMessage.success(
      `预览成功：共 ${result.rowCount} 行，耗时 ${result.elapsedMs} ms`,
    )
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    previewing.value = false
  }
}

function buildPayload(datasourceId: number): DatasetPayload {
  return {
    name: form.name.trim(),
    datasourceId,
    sqlText: form.sqlText.trim(),
    description: form.description.trim() ? form.description.trim() : null,
    status: form.status,
    fields: fields.value.map((field, index) => ({
      columnName: field.columnName,
      columnLabel: field.columnLabel.trim() || field.columnName,
      dataType: field.dataType,
      fieldRole: field.fieldRole,
      format: field.format ? field.format : null,
      sortNo: index + 1,
    })),
    params: params.value.map((param, index) => ({
      paramName: param.paramName.trim(),
      paramLabel: param.paramLabel.trim() || param.paramName.trim(),
      paramType: param.paramType,
      defaultValue: param.defaultValue?.trim() ? param.defaultValue.trim() : null,
      required: param.required,
      sortNo: index + 1,
    })),
  }
}

async function handleSave(): Promise<void> {
  if (!canSave.value) {
    return
  }
  const error = validateBeforeSave()
  if (error) {
    ElMessage.warning(error)
    return
  }
  const datasourceId = form.datasourceId
  if (datasourceId === undefined) {
    return
  }

  const payload = buildPayload(datasourceId)
  saving.value = true
  try {
    if (isNew.value) {
      const created = await createDataset(payload)
      const newId = created.id
      ElMessage.success('新建数据集成功')
      // 新建成功后切到编辑态，便于继续修改字段后再次保存
      void router.replace(
        newId ? `/dataset/${newId}/edit` : '/dataset',
      )
      if (newId) {
        await loadDataset(newId)
        markClean()
      }
    } else {
      await updateDataset(parseId(datasetId.value) ?? 0, payload)
      ElMessage.success('保存成功')
      markClean()
    }
  } catch {
    // 错误提示由 request 拦截器统一处理
  } finally {
    saving.value = false
  }
}

function goBack(): void {
  void router.push('/dataset')
}

onMounted(() => {
  void loadDatasourceOptions()
  if (isNew.value) {
    markClean()
    return
  }
  const id = parseId(datasetId.value)
  if (id === null) {
    ElMessage.error('数据集 ID 不合法')
    void router.replace('/dataset')
    return
  }
  void loadDataset(id)
})
</script>

<template>
  <div class="page" v-loading="loading">
    <el-card shadow="never">
      <div class="page__header">
        <div class="page__title">
          {{ isNew ? '新建数据集' : '编辑数据集' }}
        </div>
        <div class="page__actions">
          <el-button :icon="ArrowLeft" @click="goBack">返回列表</el-button>
          <el-button
            v-if="canSave"
            type="primary"
            :loading="saving"
            @click="handleSave"
          >
            保存
          </el-button>
        </div>
      </div>
      <el-alert
        v-if="!canSave"
        type="warning"
        :closable="false"
        show-icon
        title="当前账号无数据集编辑权限，仅可查看"
      />
    </el-card>

    <!-- 基础信息 -->
    <el-card shadow="never">
      <template #header>基础信息</template>
      <el-form :model="form" label-width="110px" @submit.prevent>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="数据集名称" required>
              <el-input
                v-model="form.name"
                maxlength="64"
                show-word-limit
                :disabled="!canSave"
                placeholder="请输入数据集名称"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="数据源" required>
              <el-select
                v-model="form.datasourceId"
                :disabled="!canSave"
                placeholder="请选择数据源"
                style="width: 100%"
              >
                <el-option
                  v-for="item in datasourceOptions"
                  :key="item.id"
                  :label="datasourceLabel(item)"
                  :value="item.id"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="状态">
              <el-switch
                v-model="form.status"
                :active-value="1"
                :inactive-value="0"
                :disabled="!canSave"
                active-text="启用"
                inactive-text="停用"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="备注">
              <el-input
                v-model="form.description"
                maxlength="255"
                :disabled="!canSave"
                placeholder="选填"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="SQL 语句" required>
          <el-input
            v-model="form.sqlText"
            type="textarea"
            :rows="10"
            class="page__sql-input"
            :disabled="!canSave"
            spellcheck="false"
            placeholder="仅支持单条 SELECT / WITH 查询；参数使用 :name 占位，例如 where date >= :start"
          />
          <div class="page__hint">
            仅允许单条 SELECT 或 WITH 语句；参数使用 <code>:name</code> 形式占位，
            例如 <code>where date &gt;= :start</code>；查询超时 15s，最多返回 200 行。
          </div>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- SQL 参数 -->
    <el-card shadow="never">
      <template #header>
        <div class="page__card-header">
          <span>SQL 参数</span>
          <el-button
            v-if="canSave"
            size="small"
            type="primary"
            plain
            :icon="Plus"
            @click="addParam"
          >
            添加参数
          </el-button>
        </div>
      </template>
      <el-table :data="params" border size="small" empty-text="暂无参数，SQL 中未使用 :name 占位时可不配置">
        <el-table-column label="参数名" width="180">
          <template #default="{ row }">
            <el-input
              v-model="row.paramName"
              maxlength="64"
              :disabled="!canSave"
              placeholder="如 start"
            />
          </template>
        </el-table-column>
        <el-table-column label="展示名" width="180">
          <template #default="{ row }">
            <el-input
              v-model="row.paramLabel"
              maxlength="64"
              :disabled="!canSave"
              placeholder="如 开始日期"
            />
          </template>
        </el-table-column>
        <el-table-column label="类型" width="130">
          <template #default="{ row }">
            <el-select v-model="row.paramType" :disabled="!canSave" size="small">
              <el-option
                v-for="option in paramTypeOptions"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="默认值" min-width="160">
          <template #default="{ row }">
            <el-input
              v-model="row.defaultValue"
              maxlength="255"
              :disabled="!canSave"
              placeholder="选填"
            />
          </template>
        </el-table-column>
        <el-table-column label="必填" width="80" align="center">
          <template #default="{ row }">
            <el-switch v-model="row.required" :disabled="!canSave" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="center">
          <template #default="{ $index }">
            <el-button
              v-if="canSave"
              link
              type="danger"
              :icon="Delete"
              @click="removeParam($index as number)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 预览参数 -->
    <el-card v-if="params.length > 0" shadow="never">
      <template #header>预览参数</template>
      <el-form label-width="110px" @submit.prevent>
        <el-row :gutter="16">
          <el-col
            v-for="(param, index) in params"
            :key="index"
            :span="8"
          >
            <el-form-item
              :label="param.paramLabel || param.paramName || `参数${index + 1}`"
              :required="param.required"
            >
              <el-input
                v-model="previewValues[index]"
                clearable
                :placeholder="param.defaultValue || '请输入参数值'"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <div class="page__hint">
        预览参数仅用于本次查询，不会保存；日期类型请使用 yyyy-MM-dd 格式。
      </div>
    </el-card>

    <!-- 预览结果 -->
    <el-card shadow="never">
      <template #header>
        <div class="page__card-header">
          <span>预览结果</span>
          <el-button
            v-if="canPreview"
            type="primary"
            :icon="VideoPlay"
            :loading="previewing"
            @click="handlePreview"
          >
            预览
          </el-button>
        </div>
      </template>

      <template v-if="preview">
        <div class="page__preview-meta">
          <el-tag size="small" type="info">行数 {{ preview.rowCount }}</el-tag>
          <el-tag size="small" type="info">耗时 {{ preview.elapsedMs }} ms</el-tag>
          <el-tag v-if="preview.truncated" size="small" type="warning">
            结果超过 200 行，仅显示前 200 行
          </el-tag>
        </div>
        <el-table
          :data="preview.rows"
          border
          stripe
          size="small"
          max-height="360"
          empty-text="查询结果为空"
        >
          <el-table-column
            v-for="column in preview.columns"
            :key="column.name"
            :label="column.label || column.name"
            min-width="120"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ formatPreviewCell(row[column.name]) }}
            </template>
          </el-table-column>
        </el-table>
      </template>
      <el-empty v-else description="填写 SQL 后点击「预览」查看结果" />
    </el-card>

    <!-- 字段列表 -->
    <el-card shadow="never">
      <template #header>
        <div class="page__card-header">
          <span>字段列表</span>
          <span class="page__hint">
            字段由预览结果的列自动生成，可修改展示名、维度/指标与格式化
          </span>
        </div>
      </template>
      <el-table
        :data="fields"
        border
        size="small"
        empty-text="预览成功后自动生成字段，也可保存后在下次编辑时修改"
      >
        <el-table-column prop="columnName" label="列名" width="180" show-overflow-tooltip />
        <el-table-column label="展示名" width="200">
          <template #default="{ row }">
            <el-input
              v-model="row.columnLabel"
              maxlength="64"
              :disabled="!canSave"
            />
          </template>
        </el-table-column>
        <el-table-column prop="dataType" label="数据类型" width="110" />
        <el-table-column label="角色" width="130">
          <template #default="{ row }">
            <el-select v-model="row.fieldRole" :disabled="!canSave" size="small">
              <el-option label="维度" value="DIMENSION" />
              <el-option label="指标" value="MEASURE" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="格式化" width="150">
          <template #default="{ row }">
            <el-select
              v-model="row.format"
              :disabled="!canSave"
              size="small"
              clearable
              placeholder="不格式化"
            >
              <el-option
                v-for="option in formatOptions"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.page__title {
  font-size: 16px;
  font-weight: 600;
}

.page__actions {
  display: flex;
  gap: 8px;
}

.page__card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.page__hint {
  margin-top: 4px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}

.page__hint code {
  padding: 0 4px;
  border-radius: 3px;
  background-color: var(--app-bg);
  font-family: var(--app-font-mono);
}

.page__preview-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.page__sql-input :deep(.el-textarea__inner) {
  font-family: var(--app-font-mono);
  font-size: 13px;
  line-height: 1.7;
}
</style>
