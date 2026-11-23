import { describe, expect, it } from 'vitest'
import type { LoginLogQuery, MenuNodeVO } from '@/types/api'
import {
  collectMenuIdsFromTree,
  findMenuNode,
  formatDateTime,
  formatLogStatus,
  formatLogTimeRange,
  isButtonMenu,
  menuNodeLabel,
  mergeMenuIds,
  pickPageRecords,
  toElTagType,
  withLogTimeRange,
} from './system'

describe('formatLogTimeRange 日志时间范围格式化', () => {
  it('字符串范围原样返回 yyyy-MM-dd HH:mm:ss', () => {
    expect(formatLogTimeRange(['2026-11-01 00:00:00', '2026-11-23 23:59:59'])).toEqual({
      beginTime: '2026-11-01 00:00:00',
      endTime: '2026-11-23 23:59:59',
    })
  })

  it('Date 范围格式化为本地时间', () => {
    const begin = new Date(2026, 10, 1, 8, 5, 9)
    const end = new Date(2026, 10, 23, 20, 30, 0)
    expect(formatLogTimeRange([begin, end])).toEqual({
      beginTime: '2026-11-01 08:05:09',
      endTime: '2026-11-23 20:30:00',
    })
  })

  it('空范围返回空对象', () => {
    expect(formatLogTimeRange(null)).toEqual({})
    expect(formatLogTimeRange(undefined)).toEqual({})
  })

  it('只有开始时间时只返回 beginTime', () => {
    expect(formatLogTimeRange(['2026-11-01 00:00:00', ''])).toEqual({
      beginTime: '2026-11-01 00:00:00',
    })
  })

  it('非法时间文本被忽略', () => {
    expect(formatLogTimeRange(['not-a-date', '2026-11-23 23:59:59'])).toEqual({
      endTime: '2026-11-23 23:59:59',
    })
  })

  it('ISO 文本转换为本地时间风格', () => {
    const text = formatDateTime(new Date(2026, 0, 2, 3, 4, 5))
    expect(text).toBe('2026-01-02 03:04:05')
    expect(formatLogTimeRange(['2026-01-02T03:04:05', '2026-01-02T03:04:05'])).toEqual({
      beginTime: text,
      endTime: text,
    })
  })
})

describe('withLogTimeRange 查询参数合并', () => {
  it('把时间范围合并进查询且不修改入参', () => {
    const query: LoginLogQuery = { pageNum: 1, pageSize: 10, username: 'admin' }
    const next = withLogTimeRange(query, ['2026-11-01 00:00:00', '2026-11-23 23:59:59'])
    expect(next).toEqual({
      pageNum: 1,
      pageSize: 10,
      username: 'admin',
      beginTime: '2026-11-01 00:00:00',
      endTime: '2026-11-23 23:59:59',
    })
    expect(query).toEqual({ pageNum: 1, pageSize: 10, username: 'admin' })
  })

  it('清空时间范围时移除旧的 beginTime / endTime', () => {
    const query = {
      pageNum: 2,
      pageSize: 20,
      beginTime: '2026-11-01 00:00:00',
      endTime: '2026-11-02 00:00:00',
    }
    expect(withLogTimeRange(query, null)).toEqual({ pageNum: 2, pageSize: 20 })
  })
})

describe('toElTagType 字典标签类型映射', () => {
  it('空值映射为 primary', () => {
    expect(toElTagType('')).toBe('primary')
    expect(toElTagType(null)).toBe('primary')
    expect(toElTagType(undefined)).toBe('primary')
  })

  it('语义色原样映射', () => {
    expect(toElTagType('success')).toBe('success')
    expect(toElTagType('info')).toBe('info')
    expect(toElTagType('warning')).toBe('warning')
    expect(toElTagType('danger')).toBe('danger')
  })

  it('非法值回落 primary', () => {
    expect(toElTagType('bogus')).toBe('primary')
    expect(toElTagType('SUCCESS')).toBe('success')
  })
})

describe('mergeMenuIds 树选中合并', () => {
  it('合并完全选中与半选父节点并去重升序', () => {
    expect(mergeMenuIds([3, 5], [1, 3])).toEqual([1, 3, 5])
  })

  it('忽略非法 id', () => {
    expect(mergeMenuIds([Number.NaN, 2], [Number.POSITIVE_INFINITY])).toEqual([2])
  })
})

const menuTree: MenuNodeVO[] = [
  {
    id: 1,
    parentId: null,
    name: '系统管理',
    path: '/system',
    permission: null,
    type: 'DIR',
    sort: 1,
    visible: 1,
    status: 1,
    children: [
      {
        id: 10,
        parentId: 1,
        name: '用户管理',
        path: '/system/user',
        permission: 'system:user:list',
        type: 'MENU',
        sort: 1,
        visible: 1,
        status: 1,
        children: [
          {
            id: 100,
            parentId: 10,
            name: '新增用户',
            path: null,
            permission: 'system:user:add',
            type: 'BUTTON',
            sort: 1,
            visible: 1,
            status: 1,
          },
        ],
      },
      {
        id: 20,
        parentId: 1,
        name: '日志管理',
        path: '/system/log',
        permission: 'system:log:list',
        type: 'MENU',
        sort: 2,
        visible: 1,
        status: 1,
      },
    ],
  },
  {
    id: 2,
    parentId: null,
    name: '工作台',
    path: '/workbench',
    permission: null,
    type: 'MENU',
    sort: 2,
    visible: 1,
    status: 1,
  },
]

describe('菜单树工具', () => {
  it('collectMenuIdsFromTree 选中按钮时补齐父菜单与目录', () => {
    expect(collectMenuIdsFromTree(menuTree, [100])).toEqual([1, 10, 100])
  })

  it('collectMenuIdsFromTree 选中多个分支时合并去重', () => {
    expect(collectMenuIdsFromTree(menuTree, [100, 20])).toEqual([1, 10, 20, 100])
  })

  it('collectMenuIdsFromTree 忽略不存在的 id', () => {
    expect(collectMenuIdsFromTree(menuTree, [999])).toEqual([])
  })

  it('findMenuNode 支持深层查找', () => {
    expect(findMenuNode(menuTree, 100)?.name).toBe('新增用户')
    expect(findMenuNode(menuTree, 999)).toBeNull()
  })

  it('menuNodeLabel 为按钮加前缀并附带权限码', () => {
    expect(menuNodeLabel(menuTree[0])).toBe('系统管理')
    expect(menuNodeLabel(menuTree[0].children![0])).toBe('用户管理（system:user:list）')
    expect(menuNodeLabel(menuTree[0].children![0].children![0])).toBe(
      '[按钮] 新增用户（system:user:add）',
    )
  })

  it('isButtonMenu 仅对 BUTTON 返回 true', () => {
    expect(isButtonMenu(menuTree[0])).toBe(false)
    expect(isButtonMenu(menuTree[0].children![0].children![0])).toBe(true)
  })
})

describe('分页与状态工具', () => {
  it('pickPageRecords 优先取 records', () => {
    expect(
      pickPageRecords({
        records: [{ id: 1 }],
        total: 1,
        pageNum: 1,
        pageSize: 10,
      }),
    ).toEqual([{ id: 1 }])
  })

  it('pickPageRecords 兼容 list 字段与空值', () => {
    expect(pickPageRecords({ list: [{ id: 2 }] })).toEqual([{ id: 2 }])
    expect(pickPageRecords(null)).toEqual([])
    expect(pickPageRecords(undefined)).toEqual([])
  })

  it('formatLogStatus 输出中文状态', () => {
    expect(formatLogStatus(0)).toBe('成功')
    expect(formatLogStatus(1)).toBe('失败')
    expect(formatLogStatus(null)).toBe('失败')
  })
})
