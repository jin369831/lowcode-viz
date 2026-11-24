import { describe, expect, it } from 'vitest'
import { reactive } from 'vue'
import { useDesignerHistory } from './useDesignerHistory'

interface DocState {
  title: string
  count: number
}

/** 构造一组被测状态读写函数（状态用 reactive 保证 computed 能追踪） */
function createHarness(initial: DocState = { title: '页面', count: 0 }) {
  const state = reactive<DocState>({ ...initial })
  const history = useDesignerHistory<DocState>({
    getState: () => ({ title: state.title, count: state.count }),
    applyState: (next) => {
      state.title = next.title
      state.count = next.count
    },
    limit: 50,
  })
  return { state, history }
}

describe('useDesignerHistory', () => {
  it('初始状态：无历史、不能撤销/重做、未脏', () => {
    const { history } = createHarness()
    history.resetHistory()
    history.markClean()
    expect(history.history.value).toHaveLength(1)
    expect(history.historyIndex.value).toBe(0)
    expect(history.canUndo.value).toBe(false)
    expect(history.canRedo.value).toBe(false)
    expect(history.isDirty.value).toBe(false)
  })

  it('修改后记录快照并标记为脏，撤销回到修改前', () => {
    const { state, history } = createHarness()
    history.resetHistory()
    history.markClean()

    state.count = 1
    history.pushHistory()
    expect(history.canUndo.value).toBe(true)
    expect(history.isDirty.value).toBe(true)

    history.undo()
    expect(state.count).toBe(0)
    expect(history.canUndo.value).toBe(false)
    expect(history.canRedo.value).toBe(true)
    expect(history.isDirty.value).toBe(false)
  })

  it('重做恢复被撤销的修改', () => {
    const { state, history } = createHarness()
    history.resetHistory()
    state.count = 2
    history.pushHistory()

    history.undo()
    expect(state.count).toBe(0)
    history.redo()
    expect(state.count).toBe(2)
    expect(history.canRedo.value).toBe(false)
  })

  it('相同快照不重复入栈', () => {
    const { history } = createHarness()
    history.resetHistory()
    history.pushHistory()
    history.pushHistory()
    expect(history.history.value).toHaveLength(1)
  })

  it('撤销后再修改会丢弃 redo 分支', () => {
    const { state, history } = createHarness()
    history.resetHistory()
    state.count = 1
    history.pushHistory()
    state.count = 2
    history.pushHistory()

    history.undo()
    expect(state.count).toBe(1)
    state.count = 9
    history.pushHistory()

    expect(history.canRedo.value).toBe(false)
    history.undo()
    expect(state.count).toBe(1)
  })

  it('超过上限时丢弃最早的快照', () => {
    const state = reactive<DocState>({ title: '页面', count: 0 })
    const history = useDesignerHistory<DocState>({
      getState: () => ({ title: state.title, count: state.count }),
      applyState: (next) => {
        state.title = next.title
        state.count = next.count
      },
      limit: 3,
    })
    history.resetHistory()
    for (let i = 1; i <= 6; i += 1) {
      state.count = i
      history.pushHistory()
    }
    // limit=3 → 最多保留 4 个快照
    expect(history.history.value).toHaveLength(4)
    expect(history.historyIndex.value).toBe(3)
  })

  it('markClean 后脏标记复位，后续修改再次变脏', () => {
    const { state, history } = createHarness()
    history.resetHistory()
    state.title = '销售看板'
    history.pushHistory()
    expect(history.isDirty.value).toBe(true)

    history.markClean()
    expect(history.isDirty.value).toBe(false)

    state.count = 3
    expect(history.isDirty.value).toBe(true)
  })

  it('resetHistory 只保留当前快照并清空 redo', () => {
    const { state, history } = createHarness()
    history.resetHistory()
    state.count = 1
    history.pushHistory()
    history.undo()
    history.resetHistory()
    expect(history.history.value).toHaveLength(1)
    expect(history.canUndo.value).toBe(false)
    expect(history.canRedo.value).toBe(false)
  })

  it('撤销 / 重做不会追加新的历史记录', () => {
    const { state, history } = createHarness()
    history.resetHistory()
    state.count = 1
    history.pushHistory()
    expect(history.history.value).toHaveLength(2)

    history.undo()
    history.redo()
    expect(history.history.value).toHaveLength(2)
    expect(history.historyIndex.value).toBe(1)
  })
})
