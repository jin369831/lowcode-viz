<script setup lang="ts">
import { computed } from 'vue'
import { readString } from '@/utils/designer'
import type { PageComponent } from '@/types/api'

/** 图片组件：url 为空时显示占位提示 */
const props = defineProps<{ component: PageComponent }>()

const imageUrl = computed(() => readString(props.component.props, 'url', ''))
const imageFit = computed(() =>
  readString(props.component.props, 'fit', 'cover') === 'contain' ? 'contain' : 'cover',
)
</script>

<template>
  <div class="renderer__image">
    <img v-if="imageUrl" :src="imageUrl" alt="图片组件" :style="{ objectFit: imageFit }" />
    <span v-else class="renderer__placeholder-text">未配置图片地址</span>
  </div>
</template>

<style scoped>
.renderer__image {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}

.renderer__image img {
  width: 100%;
  height: 100%;
  display: block;
}

.renderer__placeholder-text {
  color: #7f93b3;
  font-size: 12px;
}
</style>
