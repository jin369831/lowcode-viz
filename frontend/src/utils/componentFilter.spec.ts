import { describe, expect, it } from 'vitest'
import {
  MAX_COMPONENT_FILTERS,
  buildComponentFilters,
  buildComponentPreviewRequests,
  buildViewPreviewRequests,
  componentFilterOpLabel,
  filtersSignature,
  findInvalidComponentFilter,
  isValueLessOp,
  normalizeComponentFilter,
  parseInValues,
  previewCacheKey,
  summarizeComponentFilters,
  validateComponentFilter,
} from '@/utils/componentFilter'
import type { ComponentFilter, PageComponent } from '@/types/api'

function createComponent(
  uid: string,
  datasetId: number | null,
  filters?: ComponentFilter[],
): PageComponent {
  return {
    uid,
    compType: 'BAR',
    name: uid,
    x: 0,
    y: 0,
    w: 400,
    h: 300,
    zIndex: 1,
    props: {},
    data:
      datasetId === null
        ? null
        : {
            datasetId,
            dimensionField: 'region',
            metrics: [{ field: 'amount', label: '销售额', agg: 'SUM' }],
            limit: 50,
            filters,
          },
  }
}

function createFilter(overrides: Partial<ComponentFilter> = {}): ComponentFilter {
  return { field: 'REGION', op: 'EQ', value: '华东', ...overrides }
}

describe('取数请求收集', () => {
  it('登录态按「数据集 + 过滤签名」去重，未绑定组件跳过', () => {
    const components = [
      createComponent('c1', 1, [createFilter()]),
      createComponent('c2', 1, [createFilter()]),
      createComponent('c3', 1, [createFilter({ field: 'AMOUNT', op: 'GT', value: '100' })]),
      createComponent('c4', 1),
      createComponent('c5', null),
    ]
    const requests = buildComponentPreviewRequests(components)
    expect(requests).toHaveLength(3)
    expect(requests[0]).toEqual({ datasetId: 1, filters: [createFilter()] })
    expect(requests[1]?.filters?.[0]?.field).toBe('AMOUNT')
    expect(requests[2]).toEqual({ datasetId: 1 })
  })

  it('公开查看端按组件 uid 生成请求，同一组件只请求一次', () => {
    const components = [
      createComponent('c1', 1, [createFilter()]),
      createComponent('c2', 2),
      createComponent('c2', 2),
      createComponent('', 3),
    ]
    const requests = buildViewPreviewRequests(components)
    expect(requests).toEqual([
      { datasetId: 1, componentUid: 'c1' },
      { datasetId: 2, componentUid: 'c2' },
    ])
    expect(buildViewPreviewRequests(null)).toEqual([])
  })
})

describe('filtersSignature - 取数缓存签名', () => {
  it('按顺序拼接 field|op|value，空条件为空串', () => {
    const filters = [
      createFilter(),
      createFilter({ field: 'AMOUNT', op: 'GT', value: '100' }),
    ]
    expect(filtersSignature(filters)).toBe('REGION|EQ|华东&AMOUNT|GT|100')
    expect(filtersSignature([])).toBe('')
    expect(filtersSignature(null)).toBe('')
  })

  it('相同条件签名一致，顺序不同签名不同', () => {
    const first = [createFilter(), createFilter({ field: 'AMOUNT', op: 'GT', value: '100' })]
    const second = [
      createFilter({ field: ' REGION ', value: ' 华东 ' }),
      createFilter({ field: 'AMOUNT', op: 'GT', value: '100' }),
    ]
    expect(filtersSignature(first)).toBe(filtersSignature(second))
    expect(filtersSignature(first)).not.toBe(filtersSignature([...first].reverse()))
  })

  it('预览缓存键包含数据集与前缀签名', () => {
    expect(previewCacheKey(3, [])).toBe('3|')
    expect(previewCacheKey(3, [createFilter()])).toBe('3|REGION|EQ|华东')
  })
})

describe('summarizeComponentFilters - 摘要', () => {
  it('有条件时输出数量，无条件是空串', () => {
    expect(summarizeComponentFilters([createFilter()])).toBe('1 个条件')
    expect(
      summarizeComponentFilters([createFilter(), createFilter({ field: 'AMOUNT', op: 'GT', value: '1' })]),
    ).toBe('2 个条件')
    expect(summarizeComponentFilters([])).toBe('')
    expect(summarizeComponentFilters(null)).toBe('')
  })

  it('忽略字段为空的未填写行', () => {
    expect(summarizeComponentFilters([createFilter({ field: '  ' })])).toBe('')
  })
})

describe('validateComponentFilter - 必填与长度', () => {
  it('字段为空、操作符非法、值为空时报错', () => {
    expect(validateComponentFilter(createFilter({ field: ' ' }))).toBe('请选择过滤字段')
    expect(validateComponentFilter(createFilter({ op: 'UNKNOWN' as never }))).toBe('过滤操作符不合法')
    expect(validateComponentFilter(createFilter({ value: '   ' }))).toBe('请填写过滤值')
  })

  it('IS_NULL / NOT_NULL 不需要值', () => {
    expect(isValueLessOp('IS_NULL')).toBe(true)
    expect(validateComponentFilter(createFilter({ op: 'IS_NULL', value: '' }))).toBeNull()
    expect(validateComponentFilter(createFilter({ op: 'NOT_NULL', value: '' }))).toBeNull()
  })

  it('字段与值超长时报错', () => {
    expect(validateComponentFilter(createFilter({ field: 'F'.repeat(65) }))).toContain('64')
    expect(validateComponentFilter(createFilter({ value: 'v'.repeat(201) }))).toContain('200')
  })

  it('IN 最多 20 个值，空项不计', () => {
    const values = Array.from({ length: 20 }, (_, index) => `v${index + 1}`).join(',')
    expect(validateComponentFilter(createFilter({ op: 'IN', value: values }))).toBeNull()
    expect(
      validateComponentFilter(createFilter({ op: 'IN', value: `${values},v21` })),
    ).toContain('20')
    expect(parseInValues(' 华东, 华南 ,, ')).toEqual(['华东', '华南'])
  })

  it('整组校验返回第一条错误下标', () => {
    const result = findInvalidComponentFilter([
      createFilter(),
      createFilter({ field: 'AMOUNT', op: 'GT', value: '' }),
    ])
    expect(result).toEqual({ index: 1, message: '请填写过滤值' })
    expect(findInvalidComponentFilter([createFilter()])).toBeNull()
    expect(findInvalidComponentFilter(null)).toBeNull()
  })
})

describe('buildComponentFilters - 清洗', () => {
  it('trim、丢弃空字段行、无值操作符清空值、最多 10 条', () => {
    const dirty = [
      createFilter({ field: ' REGION ', value: ' 华东 ' }),
      createFilter({ field: '  ' }),
      createFilter({ field: 'AMOUNT', op: 'IS_NULL', value: '忽略' }),
      ...Array.from({ length: 12 }, () =>
        createFilter({ field: 'F', op: 'EQ', value: 'x' }),
      ),
    ]
    const result = buildComponentFilters(dirty)
    expect(result).toHaveLength(MAX_COMPONENT_FILTERS)
    expect(result[0]).toEqual({ field: 'REGION', op: 'EQ', value: '华东' })
    expect(result[1]).toEqual({ field: 'AMOUNT', op: 'IS_NULL', value: '' })
    expect(buildComponentFilters(null)).toEqual([])
  })

  it('normalizeComponentFilter 把非法操作符回退为 EQ', () => {
    expect(normalizeComponentFilter({ field: 'A', op: 'BAD' as never, value: '1' })).toEqual({
      field: 'A',
      op: 'EQ',
      value: '1',
    })
  })

  it('操作符 label 中文与未知回退', () => {
    expect(componentFilterOpLabel('EQ')).toBe('等于')
    expect(componentFilterOpLabel('IS_NULL')).toBe('为空')
    expect(componentFilterOpLabel('WHATEVER')).toBe('WHATEVER')
  })
})
