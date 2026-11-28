import { computed, ref, type ComputedRef, type Ref } from 'vue'
import {
  GRID_SIZE,
  clampValue,
  moveRect,
  resizeRect,
  snapValue,
  type CanvasSize,
  type Rect,
  type ResizeHandle,
} from '@/utils/designer'
import type { PageComponent } from '@/types/api'

/**
 * 画布缩放与指针交互（拖拽移动 / 八向缩放 / 10px 吸附 / 键盘微调）。
 *
 * 不依赖组件树，调用方通过 getter 提供画布尺寸、背景色与组件查找，方便复用与单测。
 */

export interface CanvasViewportRect {
  left: number
  top: number
}

/** 屏幕坐标 → 设计稿坐标（除以缩放比例） */
export function toCanvasPoint(
  clientX: number,
  clientY: number,
  rect: CanvasViewportRect,
  scale: number,
): { x: number; y: number } {
  const ratio = scale > 0 ? scale : 1
  return {
    x: (clientX - rect.left) / ratio,
    y: (clientY - rect.top) / ratio,
  }
}

/** 屏幕位移 → 设计稿位移 */
export function toCanvasDelta(
  startX: number,
  startY: number,
  clientX: number,
  clientY: number,
  scale: number,
): { dx: number; dy: number } {
  const ratio = scale > 0 ? scale : 1
  return {
    dx: (clientX - startX) / ratio,
    dy: (clientY - startY) / ratio,
  }
}

/** 坐标吸附到网格（默认 10px） */
export function snapCoordinate(value: number, grid = GRID_SIZE): number {
  return snapValue(value, grid)
}

export interface CanvasPointerOptions {
  /** 当前画布尺寸（可能被页面设置修改） */
  canvasSize: () => CanvasSize
  /** 当前画布背景色 */
  canvasBackground: () => string
  /** 记录一次历史（拖动结束 / 微调后） */
  commit: () => void
  /** 按 uid 查找组件 */
  findComponent: (uid: string) => PageComponent | undefined
  /** 选中组件（拖拽开始时） */
  onSelect: (uid: string | null) => void
  /** 外部缩放比例（接入滚轮缩放时传入）；缺省按容器宽度自适应 */
  scale?: () => number
}

type PointerState =
  | {
      kind: 'move'
      uid: string
      startX: number
      startY: number
      originX: number
      originY: number
    }
  | {
      kind: 'resize'
      uid: string
      handle: ResizeHandle
      startX: number
      startY: number
      origin: Rect
    }

/** 八个缩放手柄（顺序与界面一致） */
export const RESIZE_HANDLES: ReadonlyArray<ResizeHandle> = [
  'nw',
  'n',
  'ne',
  'e',
  'se',
  's',
  'sw',
  'w',
]

export interface CanvasPointerController {
  /** 画布外层容器（用于计算可用宽度） */
  wrapRef: Ref<HTMLElement | null>
  /** 适应窗口比例（只缩不放，用于作为滚轮缩放的基础比例） */
  fitScale: ComputedRef<number>
  /** 当前缩放比例（10% ~ 300%） */
  scale: ComputedRef<number>
  stageStyle: ComputedRef<Record<string, string>>
  canvasStyle: ComputedRef<Record<string, string>>
  resizeHandles: ReadonlyArray<ResizeHandle>
  /** 监听容器尺寸变化 */
  attach: (element: HTMLElement | null) => void
  /** 解除监听 */
  detach: () => void
  beginMove: (event: PointerEvent, item: PageComponent) => void
  beginResize: (event: PointerEvent, handle: ResizeHandle, item: PageComponent) => void
  /** 拖放落点（拖拽组件库到画布时使用） */
  dropPoint: (event: DragEvent) => { x: number; y: number } | null
  /** 按设计稿像素微调组件位置 */
  nudge: (item: PageComponent, dx: number, dy: number, grid?: number) => void
  /** 计算组件在画布内的内联样式 */
  itemStyle: (item: PageComponent) => Record<string, string>
}

const SCALE_MIN = 0.1
const SCALE_MAX = 1
/** 滚轮缩放上限：画布最大可放大到 300% */
const ZOOM_MAX = 3
const MIN_WIDTH = 320

export function useCanvasPointer(options: CanvasPointerOptions): CanvasPointerController {
  const wrapRef = ref<HTMLElement | null>(null)
  const wrapWidth = ref(0)
  let observer: ResizeObserver | null = null

  /** 适应窗口比例：只缩不放 */
  const fitScale = computed(() => {
    const canvasWidth = options.canvasSize().width
    const width = wrapWidth.value > 0 ? wrapWidth.value : MIN_WIDTH
    return clampValue(width / canvasWidth, SCALE_MIN, SCALE_MAX)
  })

  /**
   * 实际比例：接入滚轮缩放时由外部提供（10% ~ 300%），
   * 否则退化为适应窗口比例，保证拖拽 / 选中换算始终使用真实比例。
   */
  const scale = computed(() => {
    if (options.scale) {
      return clampValue(options.scale(), SCALE_MIN, ZOOM_MAX)
    }
    return fitScale.value
  })

  const stageStyle = computed(() => ({
    width: `${options.canvasSize().width * scale.value}px`,
    height: `${options.canvasSize().height * scale.value}px`,
  }))

  const canvasStyle = computed(() => ({
    width: `${options.canvasSize().width}px`,
    height: `${options.canvasSize().height}px`,
    background: options.canvasBackground(),
    transform: `scale(${scale.value})`,
  }))

  let pointerState: PointerState | null = null

  function attach(element: HTMLElement | null): void {
    detach()
    if (!element) {
      return
    }
    wrapWidth.value = element.clientWidth
    observer = new ResizeObserver(() => {
      wrapWidth.value = element.clientWidth
    })
    observer.observe(element)
  }

  function detach(): void {
    observer?.disconnect()
    observer = null
  }

  function beginMove(event: PointerEvent, item: PageComponent): void {
    if (event.button !== 0) {
      return
    }
    options.onSelect(item.uid)
    pointerState = {
      kind: 'move',
      uid: item.uid,
      startX: event.clientX,
      startY: event.clientY,
      originX: item.x,
      originY: item.y,
    }
    window.addEventListener('pointermove', handlePointerMove)
    window.addEventListener('pointerup', handlePointerUp)
    event.preventDefault()
  }

  function beginResize(
    event: PointerEvent,
    handle: ResizeHandle,
    item: PageComponent,
  ): void {
    if (event.button !== 0) {
      return
    }
    options.onSelect(item.uid)
    pointerState = {
      kind: 'resize',
      uid: item.uid,
      handle,
      startX: event.clientX,
      startY: event.clientY,
      origin: { x: item.x, y: item.y, w: item.w, h: item.h },
    }
    window.addEventListener('pointermove', handlePointerMove)
    window.addEventListener('pointerup', handlePointerUp)
    event.preventDefault()
  }

  function handlePointerMove(event: PointerEvent): void {
    const state = pointerState
    if (!state) {
      return
    }
    const target = options.findComponent(state.uid)
    if (!target) {
      return
    }
    // 屏幕像素 → 设计稿坐标系（除以缩放比例）
    const { dx, dy } = toCanvasDelta(
      state.startX,
      state.startY,
      event.clientX,
      event.clientY,
      scale.value,
    )

    if (state.kind === 'move') {
      const rect = moveRect(
        { x: state.originX, y: state.originY, w: target.w, h: target.h },
        dx,
        dy,
        options.canvasSize(),
      )
      target.x = rect.x
      target.y = rect.y
    } else {
      const rect = resizeRect(state.origin, state.handle, dx, dy, options.canvasSize())
      target.x = rect.x
      target.y = rect.y
      target.w = rect.w
      target.h = rect.h
    }
  }

  function handlePointerUp(): void {
    window.removeEventListener('pointermove', handlePointerMove)
    window.removeEventListener('pointerup', handlePointerUp)
    if (pointerState) {
      pointerState = null
      // 一次拖拽 / 缩放结束后才记一条历史
      options.commit()
    }
  }

  function dropPoint(event: DragEvent): { x: number; y: number } | null {
    const target = event.currentTarget as HTMLElement | null
    if (!target) {
      return null
    }
    return toCanvasPoint(event.clientX, event.clientY, target.getBoundingClientRect(), scale.value)
  }

  function nudge(item: PageComponent, dx: number, dy: number, grid = 1): void {
    const rect = moveRect(item, dx, dy, options.canvasSize(), grid)
    item.x = rect.x
    item.y = rect.y
    options.commit()
  }

  function itemStyle(item: PageComponent): Record<string, string> {
    return {
      left: `${item.x}px`,
      top: `${item.y}px`,
      width: `${item.w}px`,
      height: `${item.h}px`,
      zIndex: String(item.zIndex),
    }
  }

  return {
    wrapRef,
    fitScale,
    scale,
    stageStyle,
    canvasStyle,
    resizeHandles: RESIZE_HANDLES,
    attach,
    detach,
    beginMove,
    beginResize,
    dropPoint,
    nudge,
    itemStyle,
  }
}
