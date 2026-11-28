import { describe, expect, it } from 'vitest'
import {
  buildDefaultFields,
  buildDefaultParamValues,
  buildFilterRules,
  buildSqlSummary,
  countEnabledFilters,
  findDuplicateParamNames,
  findMissingRequiredParams,
  formatPreviewCell,
  hasInvalidRule,
  inferDataType,
  isValidParamName,
  summarizeFilters,
  syncFieldsFromPreview,
  toPreviewColumns,
  validateDatasetParams,
} from '@/utils/dataset'
import type { DatasetField, DatasetFilterRule, DatasetParam } from '@/types/api'

/** 构造过滤规则的便捷方法 */
function createRule(overrides: Partial<DatasetFilterRule> = {}): DatasetFilterRule {
  return {
    name: '金额大于100',
    expression: 'AMOUNT > 100',
    enabled: true,
    ...overrides,
  }
}

/** 构造参数的便捷方法（只关心参数名/默认值/必填时使用） */
function createParam(overrides: Partial<DatasetParam> = {}): DatasetParam {
  return {
    paramName: 'start',
    paramLabel: '开始日期',
    paramType: 'DATE',
    defaultValue: null,
    required: false,
    sortNo: 1,
    ...overrides,
  }
}

/** 构造字段的便捷方法 */
function createField(overrides: Partial<DatasetField> = {}): DatasetField {
  return {
    columnName: 'amount',
    columnLabel: '金额',
    dataType: 'number',
    fieldRole: 'MEASURE',
    format: 'number',
    sortNo: 1,
    ...overrides,
  }
}

describe('buildSqlSummary - SQL 摘要', () => {
  it('短 SQL 原样返回', () => {
    expect(buildSqlSummary('select 1')).toBe('select 1')
  })

  it('换行与连续空白压缩为单个空格', () => {
    const sql = 'select id,\n       username\n  from sys_user'
    expect(buildSqlSummary(sql)).toBe('select id, username from sys_user')
  })

  it('超长 SQL 截断并以省略号结尾', () => {
    const sql = 'select ' + 'a'.repeat(100)
    const summary = buildSqlSummary(sql, 20)
    expect(summary).toHaveLength(21)
    expect(summary.endsWith('…')).toBe(true)
    expect(summary.startsWith('select ')).toBe(true)
  })

  it('空 SQL 返回空串', () => {
    expect(buildSqlSummary('   \n\t ')).toBe('')
  })
})

describe('isValidParamName - 参数名规则', () => {
  it.each(['start', 'end_date', '_p1', 'A1_b2'])('合法参数名：%s', (name) => {
    expect(isValidParamName(name)).toBe(true)
  })

  it.each(['1start', 'a-b', 'a b', '', '  ', '中文', 'a.b', 'a$b'])(
    '非法参数名：%s',
    (name) => {
      expect(isValidParamName(name)).toBe(false)
    },
  )

  it('允许首尾空白（内部先 trim）', () => {
    expect(isValidParamName('  start  ')).toBe(true)
  })
})

describe('validateDatasetParams - 参数列表校验', () => {
  it('全部合法返回 null（空列表也算合法）', () => {
    expect(validateDatasetParams([])).toBeNull()
    expect(
      validateDatasetParams([
        { paramName: 'start' },
        { paramName: 'end_date' },
      ]),
    ).toBeNull()
  })

  it('参数名为空时报错并指出第几个', () => {
    expect(
      validateDatasetParams([{ paramName: 'start' }, { paramName: ' ' }]),
    ).toBe('第 2 个参数：参数名不能为空')
  })

  it('参数名不符合正则时报错', () => {
    expect(validateDatasetParams([{ paramName: '1a' }])).toContain('不合法')
  })

  it('参数名重复时报错', () => {
    expect(
      validateDatasetParams([
        { paramName: 'start' },
        { paramName: 'start' },
        { paramName: 'end' },
      ]),
    ).toBe('参数名不能重复：start')
  })
})

describe('findDuplicateParamNames - 参数重名检测', () => {
  it('返回去重后的重复项，且忽略空名', () => {
    expect(
      findDuplicateParamNames([
        { paramName: 'a' },
        { paramName: ' b ' },
        { paramName: 'a' },
        { paramName: 'b' },
        { paramName: '  ' },
        { paramName: 'c' },
      ]),
    ).toEqual(['a', 'b'])
  })

  it('无重复时返回空数组', () => {
    expect(findDuplicateParamNames([{ paramName: 'a' }])).toEqual([])
  })
})

describe('buildDefaultParamValues - 预览参数回填', () => {
  it('按默认值回填，空默认值为空串', () => {
    expect(
      buildDefaultParamValues([
        createParam({ paramName: 'start', defaultValue: '2026-01-01' }),
        createParam({ paramName: 'keyword', defaultValue: null }),
      ]),
    ).toEqual({ start: '2026-01-01', keyword: '' })
  })

  it('跳过空参数名', () => {
    expect(buildDefaultParamValues([createParam({ paramName: '  ' })])).toEqual({})
  })
})

describe('findMissingRequiredParams - 预览必填校验', () => {
  it('必填且未填/全空白时报缺失', () => {
    const params = [
      createParam({ paramName: 'start', required: true }),
      createParam({ paramName: 'end', required: true }),
      createParam({ paramName: 'note', required: false }),
    ]
    expect(findMissingRequiredParams(params, { end: '2026-12-31' })).toEqual([
      'start',
    ])
    expect(
      findMissingRequiredParams(params, { start: '   ', end: '2026-12-31' }),
    ).toEqual(['start'])
  })

  it('必填已填写、可空未填写都不算缺失', () => {
    const params = [
      createParam({ paramName: 'start', required: true }),
      createParam({ paramName: 'note', required: false }),
    ]
    expect(findMissingRequiredParams(params, { start: '1' })).toEqual([])
  })
})

describe('inferDataType - 数据类型推测', () => {
  it('数字与数字字符串推测为 number', () => {
    expect(inferDataType([1200])).toBe('number')
    expect(inferDataType(['1200.5'])).toBe('number')
  })

  it('日期与日期时间字符串推测为 date', () => {
    expect(inferDataType(['2026-11-01'])).toBe('date')
    expect(inferDataType(['2026-11-01 10:20:30'])).toBe('date')
  })

  it('布尔值推测为 boolean', () => {
    expect(inferDataType([true])).toBe('boolean')
  })

  it('普通字符串推测为 string；跳过空值取第一个非空值', () => {
    expect(inferDataType(['abc'])).toBe('string')
    expect(inferDataType([null, '', '2026-11-01'])).toBe('date')
  })

  it('全为空值时兜底 string', () => {
    expect(inferDataType([null, undefined, ''])).toBe('string')
    expect(inferDataType([])).toBe('string')
  })
})

describe('buildDefaultFields - columns 生成字段默认值', () => {
  it('按 columns 顺序生成，展示名缺省同列名，数字列默认指标、日期列默认维度', () => {
    const fields = buildDefaultFields([
      { name: 'date', label: '日期', dataType: 'date' },
      { name: 'amount', label: '', dataType: 'number' },
      { name: 'memo' },
    ])

    expect(fields).toHaveLength(3)
    expect(fields[0]).toMatchObject({
      columnName: 'date',
      columnLabel: '日期',
      dataType: 'date',
      fieldRole: 'DIMENSION',
      format: 'date',
      sortNo: 1,
    })
    expect(fields[1]).toMatchObject({
      columnName: 'amount',
      columnLabel: 'amount',
      dataType: 'number',
      fieldRole: 'MEASURE',
      format: 'number',
      sortNo: 2,
    })
    expect(fields[2]).toMatchObject({
      columnName: 'memo',
      columnLabel: 'memo',
      dataType: 'string',
      fieldRole: 'DIMENSION',
      format: null,
      sortNo: 3,
    })
  })

  it('columns 未给 dataType 时按行数据推测', () => {
    const fields = buildDefaultFields([{ name: 'amount' }], [
      { amount: 100 },
      { amount: 200 },
    ])
    expect(fields[0].dataType).toBe('number')
    expect(fields[0].fieldRole).toBe('MEASURE')
  })
})

describe('syncFieldsFromPreview - 预览后合并字段', () => {
  it('保留用户改过的展示名与角色/格式化（类型未变）', () => {
    const existing = [
      createField({
        columnName: 'amount',
        columnLabel: '销售额',
        dataType: 'number',
        fieldRole: 'DIMENSION',
        format: 'percent',
      }),
    ]
    const result = syncFieldsFromPreview(
      existing,
      [{ name: 'amount', label: 'amount', dataType: 'number' }],
      [{ amount: 1 }],
    )
    expect(result).toHaveLength(1)
    expect(result[0]).toMatchObject({
      columnName: 'amount',
      columnLabel: '销售额',
      fieldRole: 'DIMENSION',
      format: 'percent',
    })
  })

  it('类型变化时角色与格式化回到默认值', () => {
    const existing = [
      createField({
        columnName: 'amount',
        columnLabel: '金额',
        dataType: 'number',
        fieldRole: 'MEASURE',
        format: 'percent',
      }),
    ]
    const result = syncFieldsFromPreview(
      existing,
      [{ name: 'amount', label: '金额', dataType: 'string' }],
      [{ amount: 'abc' }],
    )
    expect(result[0]).toMatchObject({
      dataType: 'string',
      fieldRole: 'DIMENSION',
      format: null,
    })
  })

  it('新增列追加默认字段、消失列被移除、顺序与 columns 一致', () => {
    const existing = [
      createField({ columnName: 'old', columnLabel: '旧列' }),
      createField({ columnName: 'keep', columnLabel: '保留列', format: 'number' }),
    ]
    const result = syncFieldsFromPreview(existing, [
      { name: 'keep', label: 'keep', dataType: 'number' },
      { name: 'fresh', label: '新列', dataType: 'number' },
    ])
    expect(result.map((field) => field.columnName)).toEqual(['keep', 'fresh'])
    expect(result.map((field) => field.sortNo)).toEqual([1, 2])
    expect(result[0].columnLabel).toBe('保留列')
    expect(result[1].columnLabel).toBe('新列')
  })
})

describe('formatPreviewCell - 预览单元格展示', () => {
  it('空值显示 -，其余转字符串', () => {
    expect(formatPreviewCell(null)).toBe('-')
    expect(formatPreviewCell(undefined)).toBe('-')
    expect(formatPreviewCell('')).toBe('-')
    expect(formatPreviewCell(12)).toBe('12')
    expect(formatPreviewCell(false)).toBe('false')
  })

  it('对象与日期做可读序列化', () => {
    expect(formatPreviewCell({ a: 1 })).toBe('{"a":1}')
    expect(formatPreviewCell(new Date('2026-11-01T00:00:00.000Z'))).toBe(
      '2026-11-01T00:00:00.000Z',
    )
  })
})

describe('toPreviewColumns - 预览列结构', () => {
  it('保持顺序并只保留必要字段', () => {
    expect(
      toPreviewColumns([
        { name: 'a', label: 'A', dataType: 'string' },
        { name: 'b', label: 'B', dataType: 'number' },
      ]),
    ).toEqual([
      { name: 'a', label: 'A', dataType: 'string' },
      { name: 'b', label: 'B', dataType: 'number' },
    ])
  })
})

describe('buildFilterRules - 过滤规则清洗', () => {
  it('裁剪首尾空白、丢弃全空行、enabled 缺省为 true', () => {
    const rules = buildFilterRules([
      createRule({ name: ' 金额大于100 ', expression: ' AMOUNT > 100 ' }),
      createRule({ name: '   ', expression: '  ' }),
      { name: '', expression: "REGION != '华南'", enabled: false },
    ])
    expect(rules).toEqual([
      { name: '金额大于100', expression: 'AMOUNT > 100', enabled: true },
      { name: '', expression: "REGION != '华南'", enabled: false },
    ])
  })

  it('最多保留 10 条', () => {
    const rules = Array.from({ length: 12 }, (_, index) =>
      createRule({ name: `规则${index + 1}`, expression: 'A > 0' }),
    )
    expect(buildFilterRules(rules)).toHaveLength(10)
    expect(buildFilterRules(null)).toEqual([])
  })

  it('名称与表达式超长时按契约截断', () => {
    const rules = buildFilterRules([
      createRule({ name: 'n'.repeat(60), expression: 'A'.repeat(520) }),
    ])
    expect(rules[0].name).toHaveLength(50)
    expect(rules[0].expression).toHaveLength(500)
  })
})

describe('summarizeFilters / countEnabledFilters', () => {
  it('无规则显示「未配置过滤」', () => {
    expect(summarizeFilters([])).toBe('未配置过滤')
    expect(summarizeFilters(null)).toBe('未配置过滤')
    expect(countEnabledFilters([])).toBe(0)
  })

  it('有规则时统计总条数与停用条数', () => {
    const rules = [
      createRule(),
      createRule({ name: '排除华南', expression: "REGION != '华南'", enabled: false }),
    ]
    expect(summarizeFilters(rules)).toBe('2 条过滤（1 条未启用）')
    expect(countEnabledFilters(rules)).toBe(1)
  })

  it('全部启用时不带停用说明', () => {
    expect(summarizeFilters([createRule(), createRule({ name: 'B', expression: 'B > 1' })])).toBe(
      '2 条过滤',
    )
  })
})

describe('hasInvalidRule', () => {
  it('名称或表达式缺失时返回 true', () => {
    expect(hasInvalidRule([createRule({ name: '' })])).toBe(true)
    expect(hasInvalidRule([createRule({ expression: '  ' })])).toBe(true)
  })

  it('完整规则 / 全空行 / 空列表返回 false', () => {
    expect(hasInvalidRule([createRule()])).toBe(false)
    expect(hasInvalidRule([createRule({ name: '', expression: '' })])).toBe(false)
    expect(hasInvalidRule(null)).toBe(false)
  })
})

