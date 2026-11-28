import { computed, onBeforeUnmount, ref, type ComputedRef, type Ref } from 'vue'

/**
 * 画布滚轮缩放（P1）：设计器 / 预览 / 公开查看 / 大屏共用。
 *
 * - 缩放范围固定为 10% – 300%；
 * - 滚轮每格按 1.1 倍步进（可配置），触控板小增量同样收敛到该步进；
 * - 以鼠标位置为锚点调整滚动容器 scrollLeft / scrollTop，缩放前后光标下的画布内容不移动；
 * - 只拦截画布容器的 wheel 并 preventDefault，页面其它区域滚动不受影响。
 */

export const ZOOM_MIN = 0.1
export const ZOOM_MAX = 3
/** 滚轮每格的缩放倍数 */
export const ZOOM_STEP = 1.1

/** 把任意数值收敛到 [ZOOM_MIN, ZOOM_MAX]，非法值按最小比例处理 */
export function clampZoom(value: number): number {
  if (!Number.isFinite(value)) {
    return ZOOM_MIN
  }
  return Math.min(ZOOM_MAX, Math.max(ZOOM_MIN, value))
}

/**
 * 根据滚轮 deltaY 计算下一缩放比例并 clamp。
 * deltaY < 0（向上滚）放大，> 0（向下滚）缩小；0 / 非数字保持原比例。
 */
export function nextZoom(current: number, deltaY: number, step: number = ZOOM_STEP): number {
  const base = clampZoom(current)
  if (!Number.isFinite(deltaY) || deltaY === 0) {
    return base
  }
  const ratio = step > 1 ? step : ZOOM_STEP
  return clampZoom(deltaY < 0 ? base * ratio : base / ratio)
}

export interface AnchoredScrollInput {
  /** 容器当前横向滚动位置 */
  scrollLeft: number
  /** 容器当前纵向滚动位置 */
  scrollTop: number
  /** 光标相对容器左上角的横向位置 */
  viewportX: number
  /** 光标相对容器左上角的纵向位置 */
  viewportY: number
}

export interface ScrollPosition {
  scrollLeft: number
  scrollTop: number
}

/**
 * 锚点缩放：已知容器滚动位置与光标在容器内的位置，算出缩放后应设置的滚动位置，
 * 使光标下的画布内容保持不动。
 */
export function anchoredScroll(
  input: AnchoredScrollInput,
  oldScale: number,
  newScale: number,
): ScrollPosition {
  const from = oldScale > 0 ? oldScale : ZOOM_MIN
  const to = newScale > 0 ? newScale : ZOOM_MIN
  const ratio = to / from
  const safe = (value: number): number => (Number.isFinite(value) ? value : 0)
  return {
    scrollLeft: Math.max(0, (safe(input.scrollLeft) + safe(input.viewportX)) * ratio - safe(input.viewportX)),
    scrollTop: Math.max(0, (safe(input.scrollTop) + safe(input.viewportY)) * ratio - safe(input.viewportY)),
  }
}

/**
 * 计算实际生效比例：用户显式指定时以显式值为准（点击 100% 后不随容器宽度漂移），
 * 否则使用容器自适应比例。
 */
export function resolveScale(
  explicit: number | null,
  base: number,
  min: number = ZOOM_MIN,
  max: number = ZOOM_MAX,
): number {
  const clamp = (value: number): number => {
    if (!Number.isFinite(value)) {
      return min
    }
    return Math.min(max, Math.max(min, value))
  }
  return clamp(explicit ?? base)
}

export interface WheelZoomOptions {
  /** 基础比例：容器自适应计算出的「适应窗口」比例 */
  getBaseScale: () => number
  /** 最小比例（默认 0.1） */
  min?: number
  /** 最大比例（默认 3） */
  max?: number
  /** 每格步进倍数（默认 1.1） */
  step?: number
}

export interface WheelZoomController {
  /** 用户显式设定的绝对比例；null 表示跟随「适应窗口」 */
  explicitScale: Ref<number | null>
  /** 实际比例 = explicitScale ?? 容器自适应比例（并 clamp 到 10%–300%） */
  scale: ComputedRef<number>
  /** 处理一次滚轮事件（需传入滚动容器以应用锚点滚动） */
  onWheel: (event: WheelEvent, container: HTMLElement | null) => void
  /** 在容器上挂载非 passive 的 wheel 监听（卸载时自动移除） */
  attach: (container: HTMLElement | null) => void
  /** 移除已挂载的 wheel 监听 */
  detach: () => void
  /** 缩放到目标比例（例如 100% 按钮） */
  zoomTo: (target: number) => void
  /** 恢复适应窗口 */
  reset: () => void
}

export function useWheelZoom(options: WheelZoomOptions): WheelZoomController {
  const min = options.min ?? ZOOM_MIN
  const max = options.max ?? ZOOM_MAX
  const step = options.step ?? ZOOM_STEP
  // 绝对比例优先：点击 100% 后即使容器因滚动条变窄也不会漂移成 97%
  const explicitScale = ref<number | null>(null)

  const clampScale = (value: number): number => {
    if (!Number.isFinite(value)) {
      return min
    }
    return Math.min(max, Math.max(min, value))
  }

  const scale = computed(() => resolveScale(explicitScale.value, options.getBaseScale(), min, max))

  function zoomTo(target: number): void {
    if (!Number.isFinite(target)) {
      return
    }
    explicitScale.value = clampScale(target)
  }

  function reset(): void {
    explicitScale.value = null
  }

  function onWheel(event: WheelEvent, container: HTMLElement | null): void {
    if (!event || !Number.isFinite(event.deltaY) || event.deltaY === 0) {
      return
    }
    // 只拦截画布区域的滚动
    event.preventDefault()
    const oldScale = scale.value
    const target = nextZoom(oldScale, event.deltaY, step)
    if (target === oldScale) {
      return
    }
    const rect = container?.getBoundingClientRect()
    let anchor: ScrollPosition | null = null
    if (container && rect) {
      anchor = anchoredScroll(
        {
          scrollLeft: container.scrollLeft,
          scrollTop: container.scrollTop,
          viewportX: Math.max(0, event.clientX - rect.left),
          viewportY: Math.max(0, event.clientY - rect.top),
        },
        oldScale,
        target,
      )
    }
    explicitScale.value = target
    // 画布尺寸随比例变化，等下一帧布局稳定后再写滚动位置
    if (container && anchor) {
      const apply = (): void => {
        container.scrollLeft = anchor?.scrollLeft ?? container.scrollLeft
        container.scrollTop = anchor?.scrollTop ?? container.scrollTop
      }
      if (typeof requestAnimationFrame === 'function') {
        requestAnimationFrame(apply)
      } else {
        apply()
      }
    }
  }

  onBeforeUnmount(() => {
    detach()
  })

  /** 已挂载监听器的容器（卸载时统一移除） */
  const attached = new Set<HTMLElement>()
  const handlers = new WeakMap<HTMLElement, (event: WheelEvent) => void>()

  function attach(container: HTMLElement | null): void {
    if (!container || attached.has(container)) {
      return
    }
    const handler = (event: WheelEvent): void => {
      onWheel(event, container)
    }
    container.addEventListener('wheel', handler, { passive: false })
    handlers.set(container, handler)
    attached.add(container)
  }

  function detach(): void {
    for (const container of attached) {
      const handler = handlers.get(container)
      if (handler) {
        container.removeEventListener('wheel', handler)
      }
      attached.delete(container)
    }
  }

  return { explicitScale, scale, onWheel, attach, detach, zoomTo, reset }
}
