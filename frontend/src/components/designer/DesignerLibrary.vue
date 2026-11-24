<script setup lang="ts">
import { COMPONENT_LIBRARY } from '@/utils/designer'
import type { ComponentType } from '@/types/api'

/**
 * 设计器左侧组件库：按「图表 / 基础 / 其他」分组展示。
 * 点击或拖拽由父组件处理（父组件负责创建组件与落点计算）。
 */
const emit = defineEmits<{
  pick: [type: ComponentType]
  dragstart: [event: DragEvent, type: ComponentType]
}>()

const LIBRARY_GROUPS: ReadonlyArray<{ name: string; items: typeof COMPONENT_LIBRARY }> = [
  { name: '图表', items: COMPONENT_LIBRARY.filter((item) => item.group === '图表') },
  { name: '基础', items: COMPONENT_LIBRARY.filter((item) => item.group === '基础') },
  { name: '其他', items: COMPONENT_LIBRARY.filter((item) => item.group === '其他') },
]

function onDragStart(event: DragEvent, type: ComponentType): void {
  emit('dragstart', event, type)
}
</script>

<template>
  <aside class="designer__side designer__library">
    <div class="designer__side-title">组件库</div>
    <div v-for="group in LIBRARY_GROUPS" :key="group.name" class="designer__lib-group">
      <div class="designer__lib-group-title">{{ group.name }}</div>
      <div
        v-for="item in group.items"
        :key="item.type"
        class="designer__lib-item"
        draggable="true"
        @dragstart="onDragStart($event, item.type)"
        @click="emit('pick', item.type)"
      >
        <el-icon class="designer__lib-icon">
          <component :is="item.icon" />
        </el-icon>
        <span>{{ item.label }}</span>
      </div>
    </div>
    <div class="designer__lib-hint">点击或拖拽到画布添加组件</div>
  </aside>
</template>
