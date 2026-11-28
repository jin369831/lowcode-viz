<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Delete, Edit, Plus } from '@element-plus/icons-vue'
import {
  createTemplateCategory,
  listTemplateCategories,
  removeTemplateCategory,
  updateTemplateCategory,
} from '@/api/template'
import type { TemplateCategoryVO } from '@/types/api'

/**
 * 模板分类管理（仅 ADMIN 入口）：分类列表 + 新建 / 编辑 / 删除。
 * 内置分类（builtin）不可删除。
 */
const props = defineProps<{
  modelValue: boolean
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  changed: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const loading = ref(false)
const categories = ref<TemplateCategoryVO[]>([])

const editVisible = ref(false)
const submitting = ref(false)
const editingId = ref<number | null>(null)
const formRef = ref<FormInstance>()
const form = reactive({
  name: '',
  sort: 0,
  status: 1,
})

const rules: FormRules = {
  name: [
    { required: true, message: '请输入分类名称', trigger: 'blur' },
    { max: 32, message: '分类名称不能超过 32 个字符', trigger: 'blur' },
  ],
}

async function load(): Promise<void> {
  loading.value = true
  try {
    categories.value = await listTemplateCategories(false)
  } finally {
    loading.value = false
  }
}

// 首次打开即加载（父组件用 v-if 挂载时 modelValue 已是 true）
watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      void load()
    }
  },
  { immediate: true },
)

function openCreate(): void {
  editingId.value = null
  form.name = ''
  form.sort = categories.value.length + 1
  form.status = 1
  editVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(raw: unknown): void {
  // el-table 插槽 row 为 Record<PropertyKey, any>，统一收敛为 TemplateCategoryVO
  const row = raw as TemplateCategoryVO
  editingId.value = row.id
  form.name = row.name
  form.sort = row.sort
  form.status = row.status
  editVisible.value = true
  formRef.value?.clearValidate()
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  submitting.value = true
  try {
    const payload = { name: form.name.trim(), sort: form.sort, status: form.status }
    if (editingId.value === null) {
      await createTemplateCategory(payload)
      ElMessage.success('分类已创建')
    } else {
      await updateTemplateCategory(editingId.value, payload)
      ElMessage.success('分类已更新')
    }
    editVisible.value = false
    await load()
    emit('changed')
  } finally {
    submitting.value = false
  }
}

async function handleRemove(raw: unknown): Promise<void> {
  const row = raw as TemplateCategoryVO
  try {
    await ElMessageBox.confirm(`确定删除分类「${row.name}」吗？`, '删除分类', { type: 'warning' })
  } catch {
    return
  }
  await removeTemplateCategory(row.id)
  ElMessage.success('分类已删除')
  await load()
  emit('changed')
}

/** 每行的删除禁用条件：模板数量 > 0 时后端会拒绝 */
function removeDisabled(raw: unknown): boolean {
  const row = raw as TemplateCategoryVO
  return Boolean(row.templateCount && row.templateCount > 0)
}
</script>

<template>
  <el-dialog v-model="visible" title="模板分类管理" width="640px" destroy-on-close>
    <div class="template-category">
      <div class="template-category__toolbar">
        <el-button type="primary" :icon="Plus" @click="openCreate">新建分类</el-button>
        <span class="template-category__hint">分类用于模板市场左侧筛选；有模板的分类不可删除</span>
      </div>
      <el-table v-loading="loading" :data="categories" border stripe max-height="420">
        <el-table-column prop="name" label="分类名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="sort" label="排序" width="80" align="center" />
        <el-table-column label="模板数" width="90" align="center">
          <template #default="{ row }">{{ row.templateCount ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" disable-transitions>
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" :icon="Edit" @click="openEdit(row)">编辑</el-button>
            <el-button
              link
              type="danger"
              :icon="Delete"
              :disabled="removeDisabled(row)"
              @click="handleRemove(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无分类" :image-size="80" />
        </template>
      </el-table>
    </div>
  </el-dialog>

  <el-dialog
    v-model="editVisible"
    :title="editingId === null ? '新建分类' : '编辑分类'"
    width="420px"
    append-to-body
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
      <el-form-item label="名称" prop="name">
        <el-input v-model="form.name" maxlength="32" show-word-limit placeholder="例如：电商大屏" />
      </el-form-item>
      <el-form-item label="排序">
        <el-input-number v-model="form.sort" :min="0" :max="999" />
      </el-form-item>
      <el-form-item label="状态">
        <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="editVisible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.template-category__toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 12px;
}

.template-category__hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
