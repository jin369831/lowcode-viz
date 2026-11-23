import { describe, expect, it } from 'vitest'
import type { EChartsOption } from 'echarts'
import type { MetricConfig, PageComponent } from '@/types/api'
import {
  COMPONENT_LIBRARY,
  DEFAULT_CANVAS,
  GRID_SIZE,
  MAX_HISTORY,
  aggregateRows,
  aggregateValues,
  buildBarOption,
  buildChartOption,
  buildLineOption,
  buildPieOption,
  buildTableColumns,
  clampValue,
  collectDatasetIds,
  componentMeta,
  computeStatValue,
  createComponent,
  createDefaultProps,
  createUid,
  defaultInsertPosition,
  formatCategory,
  formatStatValue,
  moveRect,
  nextZIndex,
  paletteOf,
  readBoolean,
  readNumber,
  readString,
  resizeRect,
  snapValue,
  toNumber,
} from '@/utils/designer'

/** 取 option.series 第一项并做最小结构断言（规避 ECharts 复杂联合类型） */
interface SeriesShape {
  type: string
  name?: string
  data: Array<number | string | { name: string; value: number }>
}

interface PieSeriesShape {
  type: string
  radius: string | string[]
  data: Array<{ name: string; value: number }>
}

function firstSeries(option: EChartsOption): SeriesShape {
  const series = option.series
  expect(series).toBeTruthy()
  const list = Array.isArray(series) ? series : [series]
  return list[0] as unknown as SeriesShape
}

function pieSeries(option: EChartsOption): PieSeriesShape {
  return firstSeries(option) as unknown as PieSeriesShape
}

const BASIC_RESULT = {
  categories: ['华东', '华南'],
  series: [
    { field: 'amount', label: '销售额', agg: 'SUM' as const, data: [120, 80] },
    { field: 'count', label: '订单数', agg: 'SUM' as const, data: [4, 3] },
  ],
}

describe('createUid', () => {
  it('格式为 c- 前缀 + 小写字母数字', () => {
    expect(createUid()).toMatch(/^c-[a-z0-9]{6}$/)
  })

  it('避开已存在的 uid', () => {
    const existing = Array.from({ length: 20 }, () => createUid())
    const uid = createUid(existing)
    expect(existing).not.toContain(uid)
  })
})

describe('createDefaultProps', () => {
  it('BAR 默认开启图例、关闭数值标签', () => {
    const props = createDefaultProps('BAR')
    expect(props.title).toBe('柱状图')
    expect(props.showLegend).toBe(true)
    expect(props.showLabel).toBe(false)
    expect(props.horizontal).toBe(false)
  })

  it('各类型返回独立对象（避免共享引用）', () => {
    const first = createDefaultProps('TEXT')
    const second = createDefaultProps('TEXT')
    first.content = 'changed'
    expect(second.content).not.toBe('changed')
  })

  it('PIE 默认开启标签、关闭环形', () => {
    const props = createDefaultProps('PIE')
    expect(props.showLabel).toBe(true)
    expect(props.donut).toBe(false)
  })
})

describe('createComponent', () => {
  it('使用组件库默认尺寸与默认层级', () => {
    const component = createComponent('BAR')
    const meta = componentMeta('BAR')
    expect(component.compType).toBe('BAR')
    expect(component.w).toBe(meta.width)
    expect(component.h).toBe(meta.height)
    expect(component.x).toBe(40)
    expect(component.y).toBe(40)
    expect(component.zIndex).toBe(1)
    expect(component.data).toEqual({
      datasetId: null,
      dimensionField: '',
      metrics: [],
      limit: 100,
    })
  })

  it('文本与图片不绑定数据', () => {
    expect(createComponent('TEXT').data).toBeNull()
    expect(createComponent('IMAGE').data).toBeNull()
  })

  it('支持指定落点、层级与同名序号', () => {
    const component = createComponent('LINE', { x: 120, y: 80, zIndex: 3, index: 2 })
    expect(component.x).toBe(120)
    expect(component.y).toBe(80)
    expect(component.zIndex).toBe(3)
    expect(component.name).toBe('折线图 2')
  })

  it('遵守已有 uid 约束', () => {
    const existing = [createUid(), createUid()]
    const component = createComponent('PIE', { existingUids: existing })
    expect(existing).not.toContain(component.uid)
  })

  it('组件库覆盖 7 种类型且默认尺寸与契约一致', () => {
    expect(COMPONENT_LIBRARY.map((item) => item.type)).toEqual([
      'BAR',
      'LINE',
      'PIE',
      'TABLE',
      'TEXT',
      'IMAGE',
      'STAT',
    ])
    const bar = COMPONENT_LIBRARY.find((item) => item.type === 'BAR')
    const pie = COMPONENT_LIBRARY.find((item) => item.type === 'PIE')
    expect(bar && [bar.width, bar.height]).toEqual([560, 320])
    expect(pie && [pie.width, pie.height]).toEqual([420, 320])
  })
})

describe('nextZIndex / collectDatasetIds', () => {
  const components: PageComponent[] = [
    createComponent('BAR', { zIndex: 2 }),
    createComponent('TEXT', { zIndex: 5 }),
    createComponent('PIE', { zIndex: 1 }),
  ]

  it('下一个层级为当前最大值 + 1', () => {
    expect(nextZIndex(components)).toBe(6)
    expect(nextZIndex([])).toBe(1)
  })

  it('收集已绑定数据集并去重', () => {
    const list = [
      createComponent('BAR'),
      createComponent('PIE'),
      createComponent('TEXT'),
    ]
    if (list[0].data) list[0].data.datasetId = 7
    if (list[1].data) list[1].data.datasetId = 7
    expect(collectDatasetIds(list)).toEqual([7])
  })
})

describe('snapValue / clampValue', () => {
  it('四舍五入到 10px 栅格', () => {
    expect(snapValue(0)).toBe(0)
    expect(snapValue(4)).toBe(0)
    expect(snapValue(5)).toBe(10)
    expect(snapValue(123)).toBe(120)
    expect(snapValue(126)).toBe(130)
    expect(snapValue(126, 25)).toBe(125)
  })

  it('区间约束（含非法区间兜底）', () => {
    expect(clampValue(5, 0, 10)).toBe(5)
    expect(clampValue(-5, 0, 10)).toBe(0)
    expect(clampValue(15, 0, 10)).toBe(10)
    expect(clampValue(5, 10, 0)).toBe(10)
  })
})

describe('moveRect', () => {
  const canvas = { width: DEFAULT_CANVAS.width, height: DEFAULT_CANVAS.height }

  it('位移吸附到 10px 栅格', () => {
    const rect = { x: 40, y: 40, w: 100, h: 60 }
    expect(moveRect(rect, 13, 7, canvas)).toEqual({ x: 50, y: 50, w: 100, h: 60 })
  })

  it('不允许移出画布（左上 / 右下边界）', () => {
    const rect = { x: 40, y: 40, w: 100, h: 60 }
    expect(moveRect(rect, -100, -100, canvas)).toEqual({ x: 0, y: 0, w: 100, h: 60 })
    const moved = moveRect(rect, 5000, 5000, canvas)
    expect(moved.x).toBe(canvas.width - 100)
    expect(moved.y).toBe(canvas.height - 60)
  })

  it('超出画布的尺寸被约束', () => {
    const rect = { x: 0, y: 0, w: 5000, h: 5000 }
    expect(moveRect(rect, 10, 10, canvas)).toEqual({
      x: 0,
      y: 0,
      w: canvas.width,
      h: canvas.height,
    })
  })
})

describe('resizeRect', () => {
  const canvas = { width: 1000, height: 600 }
  const rect = { x: 100, y: 100, w: 200, h: 100 }

  it('东边手柄只改变宽度', () => {
    const next = resizeRect(rect, 'e', 37, 50, canvas)
    expect(next).toEqual({ x: 100, y: 100, w: 240, h: 100 })
  })

  it('南边手柄只改变高度', () => {
    expect(resizeRect(rect, 's', 0, 27, canvas)).toEqual({ x: 100, y: 100, w: 200, h: 130 })
  })

  it('西北手柄同时改变 x/y 与 w/h', () => {
    expect(resizeRect(rect, 'nw', 20, 10, canvas)).toEqual({
      x: 120,
      y: 110,
      w: 180,
      h: 90,
    })
  })

  it('不允许小于最小尺寸', () => {
    const next = resizeRect(rect, 'e', -500, 0, canvas)
    expect(next.w).toBe(40)
    expect(next.x).toBe(100)
  })

  it('缩放不超出画布边界', () => {
    const next = resizeRect(rect, 'se', 5000, 5000, canvas)
    expect(next.x + next.w).toBeLessThanOrEqual(canvas.width)
    expect(next.y + next.h).toBeLessThanOrEqual(canvas.height)
    const west = resizeRect(rect, 'w', -500, 0, canvas)
    expect(west.x).toBe(0)
  })
})

describe('toNumber / aggregateValues', () => {
  it('支持数字、数字字符串，拒绝空值与非法值', () => {
    expect(toNumber(12)).toBe(12)
    expect(toNumber('12.5')).toBe(12.5)
    expect(toNumber(' 3 ')).toBe(3)
    expect(toNumber(null)).toBeNull()
    expect(toNumber('')).toBeNull()
    expect(toNumber('abc')).toBeNull()
    expect(toNumber(Number.NaN)).toBeNull()
  })

  it('SUM / AVG / MAX / MIN 忽略空值', () => {
    const values = [10, '20', null, '', 'x', 30]
    expect(aggregateValues(values, 'SUM')).toBe(60)
    expect(aggregateValues(values, 'AVG')).toBe(20)
    expect(aggregateValues(values, 'MAX')).toBe(30)
    expect(aggregateValues(values, 'MIN')).toBe(10)
  })

  it('COUNT 统计非空值（含非数字）', () => {
    expect(aggregateValues([1, null, '', 'x', 0, undefined], 'COUNT')).toBe(3)
  })

  it('NONE 取第一个可转数字的值', () => {
    expect(aggregateValues([null, '7', 8], 'NONE')).toBe(7)
  })

  it('无有效值时返回 0', () => {
    expect(aggregateValues([], 'SUM')).toBe(0)
    expect(aggregateValues([null, 'abc'], 'AVG')).toBe(0)
    expect(aggregateValues([], 'COUNT')).toBe(0)
  })
})

describe('aggregateRows / formatCategory', () => {
  const rows = [
    { region: '华东', amount: 100, orders: 2 },
    { region: '华南', amount: 80, orders: 1 },
    { region: '华东', amount: 50, orders: 3 },
  ]
  const metrics: MetricConfig[] = [
    { field: 'amount', label: '销售额', agg: 'SUM' },
    { field: 'orders', label: '订单数', agg: 'AVG' },
  ]

  it('按维度分组并按指标聚合（保持首次出现顺序）', () => {
    const result = aggregateRows(rows, 'region', metrics)
    expect(result.categories).toEqual(['华东', '华南'])
    expect(result.series).toEqual([
      { field: 'amount', label: '销售额', agg: 'SUM', data: [150, 80] },
      { field: 'orders', label: '订单数', agg: 'AVG', data: [2.5, 1] },
    ])
  })

  it('缺少维度或指标时返回空结果', () => {
    expect(aggregateRows(rows, '', metrics)).toEqual({ categories: [], series: [] })
    expect(aggregateRows(rows, 'region', [])).toEqual({ categories: [], series: [] })
  })

  it('空维度值归入「空值」', () => {
    const result = aggregateRows(
      [{ region: null, amount: 1 }, { region: '', amount: 2 }],
      'region',
      [{ field: 'amount', label: '金额', agg: 'SUM' }],
    )
    expect(result.categories).toEqual(['空值'])
    expect(result.series[0].data).toEqual([3])
  })

  it('formatCategory 处理日期与布尔等类型', () => {
    expect(formatCategory('A')).toBe('A')
    expect(formatCategory(0)).toBe('0')
    expect(formatCategory(null)).toBe('空值')
    expect(formatCategory(new Date('2026-01-02T03:04:05Z'))).toBe('2026-01-02')
  })
})

describe('computeStatValue / formatStatValue', () => {
  it('指标卡按指标聚合全部行', () => {
    const rows = [{ amount: 10 }, { amount: 20 }, { amount: null }]
    expect(computeStatValue(rows, { field: 'amount', label: '金额', agg: 'SUM' })).toBe(30)
    expect(computeStatValue(rows, { field: 'amount', label: '金额', agg: 'COUNT' })).toBe(2)
  })

  it('数值格式化保留精度并加千分位', () => {
    expect(formatStatValue(1234567)).toBe('1,234,567')
    expect(formatStatValue(1234.567, 2)).toBe('1,234.57')
    expect(formatStatValue(-1234.5, 1)).toBe('-1,234.5')
    expect(formatStatValue(12, 9)).toBe('12.000000')
  })
})

describe('paletteOf', () => {
  it('返回对应方案配色，未知方案回退 default', () => {
    expect(paletteOf('warm')).toHaveLength(6)
    expect(paletteOf('warm')[1]).toBe('#ef4444')
    expect(paletteOf('not-exist')).toEqual(paletteOf('default'))
  })
})

describe('buildBarOption', () => {
  it('纵向柱状图：分类轴在 x，多指标生成多 series', () => {
    const option = buildBarOption(
      { title: '区域销售额', showLegend: true, showLabel: true, unit: '元' },
      BASIC_RESULT,
    )
    const series = option.series as unknown as SeriesShape[]
    expect(series).toHaveLength(2)
    expect(series[0].type).toBe('bar')
    expect(series[0].name).toBe('销售额')
    expect(series[0].data).toEqual([120, 80])
    const axis = option.xAxis as unknown as { type: string; data: string[] }
    expect(axis.type).toBe('category')
    expect(axis.data).toEqual(['华东', '华南'])
    const title = option.title as unknown as { text: string }
    expect(title.text).toBe('区域销售额')
    expect(firstSeries(option).data).toEqual([120, 80])
  })

  it('横向柱状图：分类轴交换到 y', () => {
    const option = buildBarOption({ horizontal: true }, BASIC_RESULT)
    const yAxis = option.yAxis as unknown as { type: string; data: string[] }
    const xAxis = option.xAxis as unknown as { type: string }
    expect(yAxis.type).toBe('category')
    expect(yAxis.data).toEqual(['华东', '华南'])
    expect(xAxis.type).toBe('value')
  })

  it('无标题时不生成 title 配置', () => {
    const option = buildBarOption({ title: '' }, BASIC_RESULT)
    expect(option.title).toBeUndefined()
  })
})

describe('buildLineOption', () => {
  it('折线图支持 smooth 与 area 开关', () => {
    const option = buildLineOption({ smooth: true, area: true }, BASIC_RESULT)
    const series = option.series as unknown as Array<
      SeriesShape & { smooth: boolean; areaStyle?: unknown }
    >
    expect(series[0].type).toBe('line')
    expect(series[0].smooth).toBe(true)
    expect(series[0].areaStyle).toBeTruthy()
    const xAxis = option.xAxis as unknown as { type: string; boundaryGap: boolean }
    expect(xAxis.boundaryGap).toBe(false)
  })

  it('关闭 area 时没有面积填充', () => {
    const option = buildLineOption({ area: false }, BASIC_RESULT)
    const series = option.series as unknown as Array<{ areaStyle?: unknown }>
    expect(series[0].areaStyle).toBeUndefined()
  })
})

describe('buildPieOption', () => {
  it('使用第一个指标生成 name/value 数据', () => {
    const option = buildPieOption({ showLabel: true }, BASIC_RESULT)
    const series = pieSeries(option)
    expect(series.type).toBe('pie')
    expect(series.data).toEqual([
      { name: '华东', value: 120 },
      { name: '华南', value: 80 },
    ])
    expect(series.radius).toBe('66%')
  })

  it('donut 使用环形半径', () => {
    const option = buildPieOption({ donut: true }, BASIC_RESULT)
    expect(pieSeries(option).radius).toEqual(['42%', '68%'])
  })

  it('没有指标时数值为 0', () => {
    const option = buildPieOption({}, { categories: ['A', 'B'], series: [] })
    expect(pieSeries(option).data).toEqual([
      { name: 'A', value: 0 },
      { name: 'B', value: 0 },
    ])
  })
})

describe('buildChartOption / buildTableColumns', () => {
  it('按类型分派，非图表返回 null', () => {
    expect(buildChartOption('BAR', {}, BASIC_RESULT)?.series).toBeTruthy()
    expect(buildChartOption('LINE', {}, BASIC_RESULT)?.series).toBeTruthy()
    expect(buildChartOption('PIE', {}, BASIC_RESULT)?.series).toBeTruthy()
    expect(buildChartOption('TABLE', {}, BASIC_RESULT)).toBeNull()
    expect(buildChartOption('TEXT', {}, BASIC_RESULT)).toBeNull()
    expect(buildChartOption('IMAGE', {}, BASIC_RESULT)).toBeNull()
    expect(buildChartOption('STAT', {}, BASIC_RESULT)).toBeNull()
  })

  it('预览列转表格列（label 缺省用 name）', () => {
    expect(
      buildTableColumns([
        { name: 'region', label: '区域', dataType: 'string' },
        { name: 'amount', label: '', dataType: 'number' },
      ]),
    ).toEqual([
      { prop: 'region', label: '区域' },
      { prop: 'amount', label: 'amount' },
    ])
  })
})

describe('props 读取器', () => {
  const props = { title: '柱状图', limit: '120', showLegend: true }

  it('readString 类型不符时用默认值', () => {
    expect(readString(props, 'title')).toBe('柱状图')
    expect(readString(props, 'showLegend')).toBe('')
    expect(readString(props, 'missing', '默认')).toBe('默认')
  })

  it('readNumber 接受数字字符串', () => {
    expect(readNumber(props, 'limit')).toBe(120)
    expect(readNumber(props, 'title', 5)).toBe(5)
    expect(readNumber(props, 'missing', 8)).toBe(8)
  })

  it('readBoolean 只接受布尔值', () => {
    expect(readBoolean(props, 'showLegend')).toBe(true)
    expect(readBoolean(props, 'title', true)).toBe(true)
    expect(readBoolean(props, 'missing')).toBe(false)
  })
})

describe('常量', () => {
  it('栅格 10px、历史上限 50、画布默认 1920×1080', () => {
    expect(GRID_SIZE).toBe(10)
    expect(MAX_HISTORY).toBe(50)
    expect(DEFAULT_CANVAS.width).toBe(1920)
    expect(DEFAULT_CANVAS.height).toBe(1080)
  })
})

describe('defaultInsertPosition', () => {
  it('首个组件落在 (60,60)', () => {
    expect(defaultInsertPosition(0)).toEqual({ x: 60, y: 60 })
  })

  it('每新增一个组件阶梯错开 32px', () => {
    expect(defaultInsertPosition(1)).toEqual({ x: 92, y: 92 })
    expect(defaultInsertPosition(3)).toEqual({ x: 156, y: 156 })
  })

  it('8 个一轮循环回起点，负数按 0 处理', () => {
    expect(defaultInsertPosition(8)).toEqual({ x: 60, y: 60 })
    expect(defaultInsertPosition(-5)).toEqual({ x: 60, y: 60 })
  })
})
