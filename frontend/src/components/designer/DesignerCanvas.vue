<script setup lang="ts">
import { onMounted, ref } from 'vue'
import ComponentRenderer from './ComponentRenderer.vue'
import type { DatasetPreviewColumn, PageComponent } from '@/types/api'
import type { ResizeHandle } from '@/utils/designer'

/**
 * 设计器中间画布：等比缩放的 1920×1080 设计稿 + 组件 + 选中边框 / 八向手柄。
 * 指针交互与缩放比例由父组件（useCanvasPointer）计算后传入。
 */
const props = defineProps<{
  /** 按 zIndex 升序排好序的组件 */
  components: PageComponent[]
  selectedUid: string | null
  stageStyle: Record<string, string>
  canvasStyle: Record<string, string>
  resizeHandles: ReadonlyArray<ResizeHandle>
  itemStyle: (item: PageComponent) => Record<string, string>
  rowsFor: (item: PageComponent) => Record<string, unknown>[] | undefined
  columnsFor: (item: PageComponent) => DatasetPreviewColumn[]
  /** 模板实例化后未匹配数据集、需要重新绑定的组件 uid */
  unresolvedUids?: readonly string[]
}>()

const emit = defineEmits<{
  ready: [element: HTMLElement]
  selectNone: []
  select: [uid: string]
  moveStart: [event: PointerEvent, item: PageComponent]
  resizeStart: [event: PointerEvent, handle: ResizeHandle, item: PageComponent]
  drop: [event: DragEvent]
}>()

const wrapRef = ref<HTMLElement | null>(null)

onMounted(() => {
  if (wrapRef.value) {
    emit('ready', wrapRef.value)
  }
})
</script>

<template>
  <main ref="wrapRef" class="designer__canvas-wrap">
    <div class="designer__stage" :style="props.stageStyle">
      <div
        class="designer__canvas"
        :style="props.canvasStyle"
        @dragover.prevent
        @drop="emit('drop', $event)"
        @pointerdown.self="emit('selectNone')"
      >
        <div
          v-for="item in props.components"
          :key="item.uid"
          class="designer__item"
          :class="{
            'is-selected': item.uid === props.selectedUid,
            'is-unresolved': props.unresolvedUids?.includes(item.uid),
          }"
          :style="props.itemStyle(item)"
          @pointerdown="emit('moveStart', $event, item)"
        >
          <ComponentRenderer
            :component="item"
            :rows="props.rowsFor(item)"
            :columns="props.columnsFor(item)"
          />
          <!-- 未绑定数据集：右上角红点提醒 -->
          <span
            v-if="props.unresolvedUids?.includes(item.uid)"
            class="designer__unresolved-dot"
            title="该组件未匹配到数据集，请重新绑定"
          />
          <template v-if="item.uid === props.selectedUid">
            <span
              v-for="handle in props.resizeHandles"
              :key="handle"
              class="designer__handle"
              :class="`designer__handle--${handle}`"
              @pointerdown.stop="emit('resizeStart', $event, handle, item)"
            />
          </template>
        </div>
        <div v-if="props.components.length === 0" class="designer__canvas-empty">
          从左侧组件库点击或拖拽组件到画布，开始设计大屏页面
        </div>
      </div>
    </div>
  </main>
</template>
