<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { CanvasConfig } from '@/types/api'

/**
 * 页面设置对话框：页面名称、备注、状态与画布尺寸 / 背景色。
 * 尺寸限制与设计器一致（宽 640–3840，高 360–2160）。
 */
const props = defineProps<{
  modelValue: boolean
  name: string
  description: string
  status: number
  canvas: CanvasConfig
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  /** 应用设置：返回新的表单值，由父组件写入并记录历史 */
  apply: [value: { name: string; description: string; status: number; canvas: CanvasConfig }]
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const form = ref({
  name: props.name,
  description: props.description,
  status: props.status,
  width: props.canvas.width,
  height: props.canvas.height,
  background: props.canvas.background,
})

/** 每次打开时用当前页面状态回填表单 */
watch(visible, (value) => {
  if (!value) {
    return
  }
  form.value = {
    name: props.name,
    description: props.description,
    status: props.status,
    width: props.canvas.width,
    height: props.canvas.height,
    background: props.canvas.background,
  }
})

function handleApply(): void {
  emit('apply', {
    name: form.value.name.trim(),
    description: form.value.description.trim(),
    status: form.value.status,
    canvas: {
      width: form.value.width,
      height: form.value.height,
      background: form.value.background,
    },
  })
  visible.value = false
}
</script>

<template>
  <el-dialog v-model="visible" title="页面设置" width="460px">
    <el-form label-position="top">
      <el-form-item label="页面名称">
        <el-input v-model="form.name" maxlength="64" placeholder="请输入页面名称" />
      </el-form-item>
      <el-form-item label="备注">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="2"
          maxlength="255"
          show-word-limit
          placeholder="页面用途说明"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-switch
          v-model="form.status"
          :active-value="1"
          :inactive-value="0"
          active-text="启用"
          inactive-text="停用"
        />
      </el-form-item>
      <el-form-item label="画布尺寸（逻辑像素）">
        <div class="designer__canvas-size">
          <el-input-number v-model="form.width" :min="640" :max="3840" />
          <span class="designer__times">×</span>
          <el-input-number v-model="form.height" :min="360" :max="2160" />
        </div>
      </el-form-item>
      <el-form-item label="画布背景色">
        <el-color-picker v-model="form.background" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" @click="handleApply">确定</el-button>
    </template>
  </el-dialog>
</template>
