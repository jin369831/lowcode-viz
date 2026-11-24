<script setup lang="ts">
import { computed } from 'vue'
import { readBoolean, readNumber, readString } from '@/utils/designer'
import type { PageComponent } from '@/types/api'

/** 文本组件：内容、字号、颜色、加粗、对齐 */
const props = defineProps<{ component: PageComponent }>()

const textStyle = computed(() => ({
  fontSize: `${readNumber(props.component.props, 'fontSize', 20)}px`,
  color: readString(props.component.props, 'color', '#ffffff'),
  fontWeight: readBoolean(props.component.props, 'bold', false) ? 700 : 400,
  textAlign: readString(props.component.props, 'align', 'left') as 'left' | 'center' | 'right',
}))

const textContent = computed(() => readString(props.component.props, 'content', ''))
</script>

<template>
  <div class="renderer__text" :style="textStyle">
    {{ textContent }}
  </div>
</template>

<style scoped>
.renderer__text {
  width: 100%;
  height: 100%;
  padding: 8px 12px;
  box-sizing: border-box;
  white-space: pre-wrap;
  word-break: break-word;
  overflow: hidden;
  line-height: 1.5;
}
</style>
