import { describe, expect, it } from 'vitest'
import type { PageComponent, TemplateSnapshot, UnresolvedBinding } from '@/types/api'
import {
  CARD_MAX_COMPONENTS,
  MAX_TEMPLATE_TAGS,
  buildMetaPayload,
  buildTemplateSnapshot,
  clearUnresolvedBindings,
  favoriteToggled,
  filterByType,
  isBuiltinTemplate,
  isPickMode,
  joinTags,
  pendingRebindBindings,
  previewComponents,
  readUnresolvedBindings,
  remainingBindings,
  saveUnresolvedBindings,
  splitTags,
  summarizeBindings,
  templateTypeLabel,
  unresolvedBannerText,
  unresolvedStorageKey,
  validatePageName,
  validateTemplateDescription,
  validateTemplateName,
  type TemplateStorage,
} from '@/utils/template'

/** 内存版 storage，替代浏览器 sessionStorage */
function memoryStorage(): TemplateStorage & { map: Map<string, string> } {
  const map = new Map<string, string>()
  return {
    map,
    getItem: (key) => map.get(key) ?? null,
    setItem: (key, value) => {
      map.set(key, value)
    },
    removeItem: (key) => {
      map.delete(key)
    },
  }
}

function component(uid: string, datasetId: number | null, zIndex = 1): PageComponent {
  return {
    uid,
    compType: 'BAR',
    name: `组件 ${uid}`,
    x: 0,
    y: 0,
    w: 320,
    h: 200,
    zIndex,
    props: { title: 't' },
    data: datasetId
      ? { datasetId, dimensionField: 'name', metrics: [{ field: 'amount', label: '金额', agg: 'SUM' }], limit: 50 }
      : null,
  }
}

describe('splitTags / joinTags', () => {
  it('支持中英文逗号、顿号与换行分隔，并去空白', () => {
    expect(splitTags('电商, 运营，数据、看板\n报表')).toEqual(['电商', '运营', '数据', '看板', '报表'])
  })

  it('去重且保持首次出现顺序', () => {
    expect(splitTags('a,b,a,c,b')).toEqual(['a', 'b', 'c'])
  })

  it('截断到最多 5 个标签', () => {
    const tags = splitTags('1,2,3,4,5,6,7')
    expect(tags).toHaveLength(MAX_TEMPLATE_TAGS)
    expect(tags).toEqual(['1', '2', '3', '4', '5'])
  })

  it('空值与空串返回空数组', () => {
    expect(splitTags(null)).toEqual([])
    expect(splitTags('   ')).toEqual([])
  })

  it('joinTags 输出英文逗号格式并去重截断', () => {
    expect(joinTags([' 电商 ', '运营', '电商'])).toBe('电商,运营')
    expect(joinTags([])).toBe('')
    expect(joinTags(['1', '2', '3', '4', '5', '6'])).toBe('1,2,3,4,5')
  })
})

describe('filterByType', () => {
  const list = [
    { id: 1, type: 'PAGE' },
    { id: 2, type: 'COMPONENT' },
    { id: 3, type: 'PAGE' },
  ]

  it('ALL 或空串返回全部（新数组）', () => {
    expect(filterByType(list, 'ALL')).toHaveLength(3)
    expect(filterByType(list, '')).toHaveLength(3)
    expect(filterByType(list, 'ALL')).not.toBe(list)
  })

  it('按 PAGE / COMPONENT 过滤', () => {
    expect(filterByType(list, 'PAGE').map((item) => item.id)).toEqual([1, 3])
    expect(filterByType(list, 'COMPONENT').map((item) => item.id)).toEqual([2])
  })
})

describe('previewComponents', () => {
  it('按 zIndex 升序取前 3 个并返回隐藏数量', () => {
    const result = previewComponents([
      component('c', 1, 5),
      component('a', 1, 1),
      component('b', 1, 3),
      component('d', 1, 4),
    ])
    expect(result.components.map((item) => item.uid)).toEqual(['a', 'b', 'd'])
    expect(result.hidden).toBe(1)
  })

  it('组件不足上限时 hidden 为 0，且不修改入参', () => {
    const list = [component('a', 1, 2), component('b', 1, 1)]
    const result = previewComponents(list)
    expect(result.components.map((item) => item.uid)).toEqual(['b', 'a'])
    expect(result.hidden).toBe(0)
    expect(list.map((item) => item.uid)).toEqual(['a', 'b'])
  })

  it('上限常量与自定义 max 生效', () => {
    expect(CARD_MAX_COMPONENTS).toBe(3)
    const many = [1, 2, 3, 4, 5].map((index) => component(`c${index}`, 1, index))
    expect(previewComponents(many, 4).hidden).toBe(1)
    expect(previewComponents(many, 0).components).toEqual([])
  })
})

describe('summarizeBindings / unresolvedBannerText', () => {
  const bindings: UnresolvedBinding[] = [
    { uid: 'c1', compType: 'BAR', datasetName: '区域销售额', reason: 'DATA_BINDING_MISSING' },
    { uid: 'c2', compType: 'LINE', datasetName: '区域销售额', reason: 'DATA_BINDING_MISSING' },
    { uid: 'c3', compType: 'PIE', datasetName: '门店销售额', reason: 'DATA_BINDING_MISSING' },
  ]

  it('按数据集名称去重汇总', () => {
    expect(summarizeBindings(bindings)).toBe('区域销售额、门店销售额')
    expect(summarizeBindings([])).toBe('')
  })

  it('超过 limit 时输出「等 N 个数据集」', () => {
    expect(summarizeBindings(bindings, 1)).toBe('区域销售额 等 2 个数据集')
  })

  it('缺失名称时回退为 reason / 未知数据集', () => {
    expect(
      summarizeBindings([{ uid: 'x', compType: 'BAR', datasetName: ' ', reason: 'DS_DELETED' }]),
    ).toBe('DS_DELETED')
    expect(
      summarizeBindings([{ uid: 'x', compType: 'BAR', datasetName: '', reason: '' }]),
    ).toBe('未知数据集')
  })

  it('提示文案包含数量与数据集摘要', () => {
    expect(unresolvedBannerText(bindings)).toBe(
      '有 3 个组件未匹配到数据集（区域销售额、门店销售额），请重新绑定',
    )
    expect(unresolvedBannerText([])).toBe('')
  })
})

describe('favoriteToggled / templateTypeLabel / isBuiltinTemplate', () => {
  const template = { id: 1, favorite: false, name: 'a' }

  it('返回新对象且不修改入参', () => {
    const next = favoriteToggled(template, true)
    expect(next).toEqual({ id: 1, favorite: true, name: 'a' })
    expect(template.favorite).toBe(false)
    expect(favoriteToggled(template, false)).not.toBe(template)
  })

  it('模板类型中文名与兜底', () => {
    expect(templateTypeLabel('PAGE')).toBe('整页模板')
    expect(templateTypeLabel('COMPONENT')).toBe('组件模板')
    expect(templateTypeLabel('OTHER')).toBe('模板')
  })

  it('内置模板判定支持 boolean 与 0/1', () => {
    expect(isBuiltinTemplate({ builtin: true })).toBe(true)
    expect(isBuiltinTemplate({ builtin: 1 })).toBe(true)
    expect(isBuiltinTemplate({ builtin: 0 })).toBe(false)
  })
})

describe('未绑定信息 sessionStorage 存取', () => {
  it('按页面 id 隔离键名', () => {
    expect(unresolvedStorageKey(7)).toBe('lowcode_unresolved_bindings_7')
  })

  it('保存后可读回，空数组视为清除', () => {
    const storage = memoryStorage()
    const bindings: UnresolvedBinding[] = [
      { uid: 'c1', compType: 'BAR', datasetName: '区域销售额', reason: 'DATA_BINDING_MISSING' },
    ]
    saveUnresolvedBindings(7, bindings, storage)
    expect(storage.map.has(unresolvedStorageKey(7))).toBe(true)
    expect(readUnresolvedBindings(7, storage)).toEqual(bindings)

    saveUnresolvedBindings(7, [], storage)
    expect(readUnresolvedBindings(7, storage)).toEqual([])
  })

  it('损坏的 JSON 与非法项被忽略', () => {
    const storage = memoryStorage()
    storage.setItem(unresolvedStorageKey(9), 'not-json')
    expect(readUnresolvedBindings(9, storage)).toEqual([])

    storage.setItem(
      unresolvedStorageKey(9),
      JSON.stringify([{ uid: 'c1' }, { nope: 1 }, 'x', { uid: 42 }]),
    )
    expect(readUnresolvedBindings(9, storage)).toEqual([
      { uid: 'c1', compType: 'BAR', datasetName: '', reason: '' },
    ])
  })

  it('clearUnresolvedBindings 删除对应键', () => {
    const storage = memoryStorage()
    saveUnresolvedBindings(3, [{ uid: 'a', compType: 'BAR', datasetName: 'd', reason: 'r' }], storage)
    clearUnresolvedBindings(3, storage)
    expect(storage.map.has(unresolvedStorageKey(3))).toBe(false)
  })
})

describe('remainingBindings', () => {
  const bindings: UnresolvedBinding[] = [
    { uid: 'c1', compType: 'BAR', datasetName: 'A', reason: 'r' },
    { uid: 'c2', compType: 'LINE', datasetName: 'B', reason: 'r' },
    { uid: 'gone', compType: 'PIE', datasetName: 'C', reason: 'r' },
  ]

  it('重新绑定数据集或组件被删除后不再提示', () => {
    const components = [component('c1', 8), component('c2', null)]
    expect(remainingBindings(bindings, components)).toEqual([bindings[1]])
  })

  it('全部已绑定或删除时返回空数组', () => {
    expect(remainingBindings(bindings, [component('c1', 1), component('c2', 2)])).toEqual([])
  })
})

describe('pendingRebindBindings', () => {
  it('data 存在但没有 datasetId 的组件视为待重绑', () => {
    // 运行时数据集丢失会把 datasetId 置为 null，这里用 0 模拟「空值」语义
    const base = component('c1', 3)
    const stale = { ...base, data: { ...base.data!, datasetId: 0 } }
    const pending = pendingRebindBindings([stale, component('c2', 3)])
    expect(pending).toHaveLength(1)
    expect(pending[0]).toMatchObject({ uid: 'c1', datasetName: '未匹配数据集' })
  })

  it('data 为 null 的新组件不提示', () => {
    expect(pendingRebindBindings([component('c3', null)])).toEqual([])
  })
})

describe('buildTemplateSnapshot', () => {
  it('深拷贝组件与指标，剔除组件 id', () => {
    const source = component('c1', 3)
    const withId = { ...source, id: 99 } as PageComponent & { id: number }
    const snapshot: TemplateSnapshot = buildTemplateSnapshot(
      { name: '销售看板', description: '  ', canvas: { width: 1920, height: 1080, background: '#0b1a33' } },
      [withId],
    )
    expect(snapshot.schemaVersion).toBe(1)
    expect(snapshot.page).toEqual({
      name: '销售看板',
      description: '  ',
      canvas: { width: 1920, height: 1080, background: '#0b1a33' },
    })
    expect(snapshot.components).toHaveLength(1)
    expect('id' in snapshot.components[0]).toBe(false)
    expect(snapshot.components[0].uid).toBe('c1')
    expect(snapshot.components[0].data?.metrics[0]).not.toBe(source.data?.metrics[0])
  })
})

describe('buildMetaPayload / 名称校验 / isPickMode', () => {
  it('空串归 null，标签格式化，未传字段不出现', () => {
    const payload = buildMetaPayload({
      name: '  销售  ',
      categoryId: null,
      description: '  ',
      tags: ['电商', '电商', '运营'],
    })
    expect(payload).toEqual({
      name: '销售',
      categoryId: null,
      description: null,
      tags: '电商,运营',
    })
    expect(buildMetaPayload({})).toEqual({})
  })

  it('页面名 / 模板名校验与描述长度校验', () => {
    expect(validatePageName('')).toBe('请输入页面名称')
    expect(validatePageName('a'.repeat(65))).toBe('页面名称不能超过 64 个字符')
    expect(validatePageName('销售看板')).toBeNull()
    expect(validateTemplateName(' ')).toBe('请输入模板名称')
    expect(validateTemplateName('模板')).toBeNull()
    expect(validateTemplateDescription('x'.repeat(256))).toBe('模板描述不能超过 255 个字符')
    expect(validateTemplateDescription('描述')).toBeNull()
  })

  it('isPickMode 识别字符串、数字与数组形式的 query', () => {
    expect(isPickMode({ pick: '1' })).toBe(true)
    expect(isPickMode({ pick: 1 })).toBe(true)
    expect(isPickMode({ pick: ['1'] })).toBe(true)
    expect(isPickMode({ pick: '0' })).toBe(false)
    expect(isPickMode({})).toBe(false)
  })
})
