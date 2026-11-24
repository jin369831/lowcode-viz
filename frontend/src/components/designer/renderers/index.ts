import type { Component } from 'vue'
import type { ComponentType } from '@/types/api'
import BarRenderer from './BarRenderer.vue'
import LineRenderer from './LineRenderer.vue'
import PieRenderer from './PieRenderer.vue'
import TableRenderer from './TableRenderer.vue'
import TextRenderer from './TextRenderer.vue'
import ImageRenderer from './ImageRenderer.vue'
import StatRenderer from './StatRenderer.vue'

/**
 * 组件渲染器注册表：compType -> 渲染组件。
 *
 * 新增图表类型时，只需在 ComponentType 加枚举值、在这里加一行映射、
 * 再补一个渲染器文件，ComponentRenderer 与设计器代码无需改动。
 */
export const COMPONENT_RENDERERS: Readonly<Record<ComponentType, Component>> = {
  BAR: BarRenderer,
  LINE: LineRenderer,
  PIE: PieRenderer,
  TABLE: TableRenderer,
  TEXT: TextRenderer,
  IMAGE: ImageRenderer,
  STAT: StatRenderer,
}

/** 注册表中登记的全部组件类型（顺序与 ComponentType 一致） */
export const RENDERER_TYPES: ReadonlyArray<ComponentType> = [
  'BAR',
  'LINE',
  'PIE',
  'TABLE',
  'TEXT',
  'IMAGE',
  'STAT',
]

/** 取某类型的渲染器；未知类型返回 null（由调用方显示占位） */
export function getRenderer(type: string): Component | null {
  return (COMPONENT_RENDERERS as Record<string, Component>)[type] ?? null
}
