import { computed, ref, type ComputedRef, type Ref } from 'vue'

/**
 * 设计器历史记录（撤销 / 重做 / 脏标记）。
 *
 * 设计为「状态无关」：调用方提供 getState/applyState，本 composable 只负责
 * 快照序列化、栈管理与脏标记，因此可以在 node 环境下直接单测。
 */

/** 一次快照的 JSON 字符串 */
export type DesignerSnapshot = string

export interface DesignerHistoryOptions<T> {
  /** 读取当前页面状态（会被 JSON.stringify） */
  getState: () => T
  /** 用历史快照覆盖当前状态（撤销 / 重做时调用） */
  applyState: (state: T) => void
  /** 历史步数上限，默认 50 */
  limit?: number
}

export interface DesignerHistory {
  /** 历史快照栈，最后一项为当前状态 */
  history: Ref<DesignerSnapshot[]>
  /** 当前位于栈中的下标 */
  historyIndex: Ref<number>
  canUndo: ComputedRef<boolean>
  canRedo: ComputedRef<boolean>
  /** 当前状态的快照 */
  snapshot: () => DesignerSnapshot
  /** 记录一次变更（与栈顶相同则忽略） */
  pushHistory: () => void
  undo: () => void
  redo: () => void
  /** 清空历史，仅保留当前状态 */
  resetHistory: () => void
  /** 最近一次「已保存」状态的快照 */
  baseline: Ref<DesignerSnapshot>
  /** 当前状态是否与已保存状态不同 */
  isDirty: ComputedRef<boolean>
  /** 标记当前状态为已保存（保存成功后调用） */
  markClean: () => void
}

/**
 * @param options.getState 读取当前状态
 * @param options.applyState 应用历史状态
 * @param options.limit 历史步数上限（50 步即最多 51 个快照）
 */
export function useDesignerHistory<T>(
  options: DesignerHistoryOptions<T>,
): DesignerHistory {
  const limit = options.limit ?? 50
  const history = ref<DesignerSnapshot[]>([])
  const historyIndex = ref(-1)
  const baseline = ref('')

  /** 应用历史状态期间不记录新快照，避免撤销本身产生一条新历史 */
  let applyingHistory = false

  function snapshot(): DesignerSnapshot {
    return JSON.stringify(options.getState())
  }

  const isDirty = computed(() => snapshot() !== baseline.value)

  function pushHistory(): void {
    if (applyingHistory) {
      return
    }
    const current = snapshot()
    if (history.value[historyIndex.value] === current) {
      return
    }
    // 在撤销状态下继续编辑：丢弃 redo 分支
    history.value = history.value.slice(0, historyIndex.value + 1)
    history.value.push(current)
    if (history.value.length > limit + 1) {
      history.value.shift()
    }
    historyIndex.value = history.value.length - 1
  }

  function resetHistory(): void {
    history.value = [snapshot()]
    historyIndex.value = 0
  }

  function restoreAt(index: number): void {
    const json = history.value[index]
    if (json === undefined) {
      return
    }
    applyingHistory = true
    try {
      options.applyState(JSON.parse(json) as T)
    } finally {
      applyingHistory = false
    }
  }

  const canUndo = computed(() => historyIndex.value > 0)
  const canRedo = computed(() => historyIndex.value < history.value.length - 1)

  function undo(): void {
    if (!canUndo.value) {
      return
    }
    historyIndex.value -= 1
    restoreAt(historyIndex.value)
  }

  function redo(): void {
    if (!canRedo.value) {
      return
    }
    historyIndex.value += 1
    restoreAt(historyIndex.value)
  }

  function markClean(): void {
    baseline.value = snapshot()
  }

  return {
    history,
    historyIndex,
    canUndo,
    canRedo,
    snapshot,
    pushHistory,
    undo,
    redo,
    resetHistory,
    baseline,
    isDirty,
    markClean,
  }
}
