import { describe, expect, it } from 'vitest'
import type { PageComponent } from '@/types/api'
import type { ViewTicketStorage } from './view'
import {
  buildShareLink,
  clearViewTicket,
  computeFitScale,
  formatExpireAt,
  formatShareAccessMode,
  formatViewError,
  nextViewStep,
  normalizeComponentData,
  normalizeSnapshotComponents,
  parseCanvasJson,
  readViewTicket,
  resolveViewStage,
  saveViewTicket,
  viewDatasetPreviewPath,
  viewTicketKey,
} from './view'

/** 内存版 storage，模拟 sessionStorage（node 测试环境没有 DOM） */
function createStorage(): ViewTicketStorage & { dump(): Map<string, string> } {
  const map = new Map<string, string>()
  return {
    getItem: (key) => map.get(key) ?? null,
    setItem: (key, value) => {
      map.set(key, value)
    },
    removeItem: (key) => {
      map.delete(key)
    },
    dump: () => map,
  }
}

describe('viewDatasetPreviewPath', () => {
  it('拼接 token 与数据集 id', () => {
    expect(viewDatasetPreviewPath('abc123', 7)).toBe('/view/abc123/datasets/7/preview')
  })

  it('token 转义并忽略小数位', () => {
    expect(viewDatasetPreviewPath(' a b/1 ', 3.9)).toBe('/view/a%20b%2F1/datasets/3/preview')
  })

  it('token 或数据集非法时返回空串', () => {
    expect(viewDatasetPreviewPath('', 1)).toBe('')
    expect(viewDatasetPreviewPath('abc', 0)).toBe('')
  })
})

describe('buildShareLink', () => {
  it('拼接 origin 与 token', () => {
    expect(buildShareLink('abc123', 'http://127.0.0.1:5173')).toBe(
      'http://127.0.0.1:5173/view/abc123',
    )
  })

  it('去掉 origin 末尾多余斜杠', () => {
    expect(buildShareLink('abc123', 'https://demo.example.com/')).toBe(
      'https://demo.example.com/view/abc123',
    )
  })

  it('token 为空时返回空串', () => {
    expect(buildShareLink('', 'http://localhost')).toBe('')
    expect(buildShareLink('   ', 'http://localhost')).toBe('')
  })
})

describe('formatShareAccessMode', () => {
  it('识别公开与密码模式', () => {
    expect(formatShareAccessMode('PUBLIC')).toBe('公开访问')
    expect(formatShareAccessMode('PASSWORD')).toBe('密码访问')
  })

  it('空值按公开处理', () => {
    expect(formatShareAccessMode(null)).toBe('公开访问')
  })
})

describe('formatExpireAt', () => {
  it('空值表示永久有效', () => {
    expect(formatExpireAt(null)).toBe('永久有效')
    expect(formatExpireAt('')).toBe('永久有效')
  })

  it('ISO 时间转换为空格分隔', () => {
    expect(formatExpireAt('2027-01-01T00:00:00')).toBe('2027-01-01 00:00:00')
    expect(formatExpireAt('2027-01-01T00:00:00.000')).toBe('2027-01-01 00:00:00')
  })

  it('已是契约格式则原样返回', () => {
    expect(formatExpireAt('2027-01-01 08:30:00')).toBe('2027-01-01 08:30:00')
  })
})

describe('查看端 ticket 存取', () => {
  it('键名按 token 隔离', () => {
    expect(viewTicketKey('tok-1')).toBe('lowcode_view_ticket_tok-1')
  })

  it('保存后可读取，清除后为空', () => {
    const storage = createStorage()
    expect(readViewTicket('t1', storage)).toBeNull()

    saveViewTicket('t1', 'ticket-abc', storage)
    expect(readViewTicket('t1', storage)).toBe('ticket-abc')
    // 不同 token 互不影响
    expect(readViewTicket('t2', storage)).toBeNull()

    clearViewTicket('t1', storage)
    expect(readViewTicket('t1', storage)).toBeNull()
    expect(storage.dump().size).toBe(0)
  })

  it('空白 ticket 不写入、空 storage 不报错', () => {
    const storage = createStorage()
    saveViewTicket('t1', '   ', storage)
    expect(readViewTicket('t1', storage)).toBeNull()
    expect(saveViewTicket('t1', 'x', null)).toBeUndefined()
    expect(readViewTicket('t1', undefined)).toBeNull()
    expect(clearViewTicket('t1', null)).toBeUndefined()
  })
})

describe('parseCanvasJson', () => {
  it('空值回退默认画布', () => {
    const canvas = parseCanvasJson(null)
    expect(canvas.width).toBe(1920)
    expect(canvas.height).toBe(1080)
    expect(canvas.background).toBe('#0b1a33')
  })

  it('非法 JSON 回退默认画布', () => {
    const canvas = parseCanvasJson('{not-json')
    expect(canvas.width).toBe(1920)
  })

  it('解析合法 JSON 并保留背景色', () => {
    const canvas = parseCanvasJson('{"width":1280,"height":720,"background":"#ffffff"}')
    expect(canvas).toEqual({ width: 1280, height: 720, background: '#ffffff' })
  })

  it('字段缺失或非法时逐项回退', () => {
    const canvas = parseCanvasJson({ width: 800 })
    expect(canvas.width).toBe(800)
    expect(canvas.height).toBe(1080)
    expect(canvas.background).toBe('#0b1a33')

    expect(parseCanvasJson({ width: -1, height: 0, background: '  ' })).toEqual({
      width: 1920,
      height: 1080,
      background: '#0b1a33',
    })
  })
})

describe('normalizeComponentData', () => {
  it('空值或缺少 datasetId 视为未绑定', () => {
    expect(normalizeComponentData(null)).toBeNull()
    expect(normalizeComponentData({})).toBeNull()
    expect(normalizeComponentData({ datasetId: 0 })).toBeNull()
    expect(normalizeComponentData({ datasetId: 'x' })).toBeNull()
  })

  it('过滤非法指标并回退聚合方式', () => {
    const data = normalizeComponentData({
      datasetId: 3,
      dimensionField: ' region ',
      limit: 999,
      metrics: [
        { field: 'amount', label: '', agg: 'BAD' },
        { field: '   ' },
        { field: 'cnt', label: '数量', agg: 'COUNT' },
      ],
    })
    expect(data).not.toBeNull()
    expect(data?.datasetId).toBe(3)
    expect(data?.dimensionField).toBe('region')
    expect(data?.limit).toBe(200)
    expect(data?.metrics).toEqual([
      { field: 'amount', label: 'amount', agg: 'SUM' },
      { field: 'cnt', label: '数量', agg: 'COUNT' },
    ])
  })

  it('行数上限夹在 1-200 之间', () => {
    expect(normalizeComponentData({ datasetId: 1, limit: 0 })?.limit).toBe(1)
    expect(normalizeComponentData({ datasetId: 1, limit: 50 })?.limit).toBe(50)
  })

  it('保留并清洗组件过滤条件', () => {
    const data = normalizeComponentData({
      datasetId: 1,
      filters: [
        { field: ' REGION ', op: 'EQ', value: ' 华东 ' },
        { field: '', op: 'EQ', value: '忽略' },
      ],
    })
    expect(data?.filters).toEqual([{ field: 'REGION', op: 'EQ', value: '华东' }])
    // 没有过滤条件时不额外写入 filters 字段
    expect(normalizeComponentData({ datasetId: 1 })?.filters).toBeUndefined()
  })
})

describe('normalizeSnapshotComponents', () => {
  it('空数组返回空', () => {
    expect(normalizeSnapshotComponents(null)).toEqual([])
    expect(normalizeSnapshotComponents([])).toEqual([])
  })

  it('补齐 uid/尺寸/zIndex 与默认 props', () => {
    const components = normalizeSnapshotComponents([
      { compType: 'BAR', x: 10, y: 20, w: 560, h: 320, zIndex: 2 } as unknown as PageComponent,
    ])
    expect(components).toHaveLength(1)
    expect(components[0].uid).toBe('c-1')
    expect(components[0].name).toBe('c-1')
    expect(components[0].props).toEqual({})
    expect(components[0].x).toBe(10)
    expect(components[0].zIndex).toBe(2)
    expect(components[0].data).toBeNull()
  })

  it('未知组件类型退化为文本', () => {
    const components = normalizeSnapshotComponents([
      { uid: 'c-9', compType: 'UNKNOWN', w: 0, h: 0 } as unknown as PageComponent,
    ])
    expect(components[0].compType).toBe('TEXT')
    expect(components[0].w).toBeGreaterThan(0)
    expect(components[0].h).toBeGreaterThan(0)
  })
})

describe('nextViewStep 状态机', () => {
  it('请求中等待', () => {
    expect(
      nextViewStep({ loading: true, error: null, data: null, hasTicket: false }),
    ).toBe('wait')
  })

  it('错误优先展示错误态', () => {
    expect(
      nextViewStep({ loading: false, error: '404', data: null, hasTicket: false }),
    ).toBe('show-error')
  })

  it('首次请求按 ticket 情况选择请求方式', () => {
    expect(
      nextViewStep({ loading: false, error: null, data: null, hasTicket: false }),
    ).toBe('request')
    expect(
      nextViewStep({ loading: false, error: null, data: null, hasTicket: true }),
    ).toBe('request-with-ticket')
  })

  it('密码模式未验证时询问密码', () => {
    expect(
      nextViewStep({
        loading: false,
        error: null,
        data: { needPassword: true },
        hasTicket: false,
      }),
    ).toBe('ask-password')
  })

  it('票具失效（仍返回 needPassword）时带 ticket 重取', () => {
    expect(
      nextViewStep({
        loading: false,
        error: null,
        data: { needPassword: true },
        hasTicket: true,
      }),
    ).toBe('request-with-ticket')
  })

  it('无需密码且已拿到内容时展示内容', () => {
    expect(
      nextViewStep({
        loading: false,
        error: null,
        data: { needPassword: false },
        hasTicket: false,
      }),
    ).toBe('show-content')
  })
})

describe('resolveViewStage', () => {
  it('依次对应 loading / error / loading / need-password / ready', () => {
    expect(resolveViewStage({ loading: true, error: null, data: null })).toBe('loading')
    expect(resolveViewStage({ loading: false, error: 'x', data: null })).toBe('error')
    expect(resolveViewStage({ loading: false, error: null, data: null })).toBe('loading')
    expect(
      resolveViewStage({
        loading: false,
        error: null,
        data: {
          page: { id: 1, name: 'p', description: null, canvasJson: '{}' },
          snapshotVersion: 1,
          publishedAt: '2026-01-01 00:00:00',
          needPassword: true,
          expireAt: null,
        },
      }),
    ).toBe('need-password')
  })

  it('内容为空串组件时仍视为 ready', () => {
    expect(
      resolveViewStage({
        loading: false,
        error: null,
        data: {
          page: { id: 1, name: 'p', description: null, canvasJson: '{}' },
          components: [],
          snapshotVersion: 2,
          publishedAt: '2026-01-01 00:00:00',
          needPassword: false,
          expireAt: null,
        },
      }),
    ).toBe('ready')
  })
})

describe('computeFitScale', () => {
  const canvas = { width: 1920, height: 1080 }

  it('宽受限时按宽度缩放', () => {
    expect(computeFitScale(canvas, { width: 960, height: 1080 })).toBeCloseTo(0.5)
  })

  it('高受限时按高度缩放', () => {
    expect(computeFitScale(canvas, { width: 1920, height: 540 })).toBeCloseTo(0.5)
  })

  it('视口大于画布时不放大（默认 max=1）', () => {
    expect(computeFitScale(canvas, { width: 3840, height: 2160 })).toBe(1)
  })

  it('视口未测量时返回 max', () => {
    expect(computeFitScale(canvas, { width: 0, height: 0 })).toBe(1)
  })

  it('极小视口按 min 兜底', () => {
    expect(computeFitScale(canvas, { width: 10, height: 10 }, { min: 0.2 })).toBe(0.2)
  })

  it('画布尺寸非法时返回 1', () => {
    expect(computeFitScale({ width: 0, height: 0 }, { width: 800, height: 600 })).toBe(1)
  })
})

describe('formatViewError', () => {
  it('404 使用契约文案', () => {
    expect(formatViewError(404, '服务端内部错误')).toBe('分享链接不存在或已失效')
  })

  it('401 / 403 使用固定文案', () => {
    expect(formatViewError(401)).toBe('访问凭证已失效，请重新验证密码')
    expect(formatViewError(403)).toBe('分享链接已停用，无法访问')
  })

  it('优先使用服务端 message', () => {
    expect(formatViewError(500, '服务器内部错误')).toBe('服务器内部错误')
    expect(formatViewError(400, '密码错误')).toBe('密码错误')
  })

  it('无状态与无 message 时兜底', () => {
    expect(formatViewError(undefined, '   ')).toBe('页面加载失败，请稍后重试')
  })
})
