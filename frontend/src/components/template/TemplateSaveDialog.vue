<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { createTemplateFromPage, listTemplateCategories } from '@/api/template'
import type { TemplateCategoryVO, TemplateType } from '@/types/api'
import {
  MAX_TEMPLATE_TAGS,
  joinTags,
  splitTags,
  validateTemplateDescription,
  validateTemplateName,
} from '@/utils/template'

/**
 * 存为模板弹窗：设计器整页「存为模板」与属性面板「存为组件模板」共用。
 * componentUid 为空表示整页模板；传入则表示只保存该组件。
 */
const props = defineProps<{
  modelValue: boolean
  /** 来源页面 id；未保存的新页面为 null（调用方需先保存） */
  pageId: number | null
  pageName: string
  /** 组件模板：来源组件 uid */
  componentUid?: string | null
  /** 组件模板：来源组件显示名 */
  componentName?: string | null
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  saved: [templateId: number]
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const isComponent = computed(() => Boolean(props.componentUid))
const templateType = computed<TemplateType>(() => (isComponent.value ? 'COMPONENT' : 'PAGE'))

const formRef = ref<FormInstance>()
const submitting = ref(false)
const categories = ref<TemplateCategoryVO[]>([])
const tagOptions = ref<string[]>([])

const form = reactive({
  name: '',
  categoryId: null as number | null,
  description: '',
  tags: [] as string[],
})

const rules: FormRules = {
  name: [
    { required: true, message: '请输入模板名称', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        const error = validateTemplateName(value ?? '')
        if (error) {
          callback(new Error(error))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  description: [
    {
      validator: (_rule, value: string, callback) => {
        const error = validateTemplateDescription(value ?? '')
        if (error) {
          callback(new Error(error))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

/** 打开时重置表单：默认名称 = 页面名/组件名 + 「模板」（已以「模板」结尾时不重复追加） */
function resetForm(): void {
  const base = isComponent.value
    ? (props.componentName || props.pageName || '组件').trim()
    : (props.pageName || '页面').trim()
  form.name = (base.endsWith('模板') ? base : `${base}模板`).slice(0, 64)
  form.categoryId = null
  form.description = ''
  form.tags = []
  tagOptions.value = []
  formRef.value?.clearValidate()
}

async function loadCategories(): Promise<void> {
  try {
    categories.value = await listTemplateCategories(true)
  } catch {
    categories.value = []
  }
}

// 由父组件 v-if 挂载时 modelValue 已经是 true，必须 immediate
watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      resetForm()
      void loadCategories()
    }
  },
  { immediate: true },
)

/** 标签选择框回车即新增，最多 5 个 */
function handleTagChange(values: string[]): void {
  form.tags = splitTags(values.join(','), MAX_TEMPLATE_TAGS)
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) {
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  if (props.pageId === null) {
    ElMessage.warning('请先保存页面后再存为模板')
    return
  }
  submitting.value = true
  try {
    const templateId = await createTemplateFromPage(props.pageId, {
      name: form.name.trim(),
      type: templateType.value,
      categoryId: form.categoryId,
      description: form.description.trim() || null,
      tags: joinTags(form.tags) || null,
      componentUid: props.componentUid ?? undefined,
    })
    ElMessage.success(isComponent.value ? '组件模板已保存' : '模板已保存')
    visible.value = false
    emit('saved', templateId)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="isComponent ? '存为组件模板' : '存为模板'"
    width="560px"
    destroy-on-close
  >
    <el-alert
      v-if="isComponent"
      class="template-save__tip"
      type="info"
      :closable="false"
      show-icon
      :title="`将只保存组件「${props.componentName || props.componentUid}」，数据绑定会一并保存`"
    />
    <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
      <el-form-item label="模板名称" prop="name">
        <el-input v-model="form.name" maxlength="64" show-word-limit placeholder="请输入模板名称" />
      </el-form-item>
      <el-form-item label="模板类型">
        <el-tag effect="plain" type="info">{{ isComponent ? '组件模板' : '整页模板' }}</el-tag>
        <span class="template-save__hint">由入口自动决定，不可修改</span>
      </el-form-item>
      <el-form-item label="分类">
        <el-select v-model="form.categoryId" clearable placeholder="不分类" class="template-save__select">
          <el-option
            v-for="category in categories"
            :key="category.id"
            :label="category.name"
            :value="category.id"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="描述" prop="description">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          maxlength="255"
          show-word-limit
          placeholder="模板用途、适用场景等"
        />
      </el-form-item>
      <el-form-item label="标签">
        <el-select
          v-model="form.tags"
          multiple
          filterable
          allow-create
          default-first-option
          :multiple-limit="MAX_TEMPLATE_TAGS"
          :reserve-keyword="false"
          placeholder="输入后回车添加，最多 5 个"
          class="template-save__select"
          @change="handleTagChange"
        >
          <el-option v-for="tag in tagOptions" :key="tag" :label="tag" :value="tag" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.template-save__tip {
  margin-bottom: 12px;
}

.template-save__hint {
  margin-left: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.template-save__select {
  width: 100%;
}
</style>
