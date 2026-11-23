import { describe, expect, it } from 'vitest'
import { formatNumber } from '@/utils/format'

describe('formatNumber', () => {
  it('整数按千分位分组', () => {
    expect(formatNumber(0)).toBe('0')
    expect(formatNumber(999)).toBe('999')
    expect(formatNumber(1000)).toBe('1,000')
    expect(formatNumber(1234567)).toBe('1,234,567')
  })

  it('支持保留小数位', () => {
    expect(formatNumber(1234567.891, 2)).toBe('1,234,567.89')
    expect(formatNumber(1234.5, 1)).toBe('1,234.5')
    expect(formatNumber(1.236, 2)).toBe('1.24')
  })

  it('负数保留负号且正确分组', () => {
    expect(formatNumber(-1234567.8, 1)).toBe('-1,234,567.8')
    expect(formatNumber(-1000)).toBe('-1,000')
  })

  it('支持数字字符串', () => {
    expect(formatNumber('9876543.2', 1)).toBe('9,876,543.2')
    expect(formatNumber('42')).toBe('42')
  })

  it('空值与非法值返回占位符', () => {
    expect(formatNumber(null)).toBe('-')
    expect(formatNumber(undefined)).toBe('-')
    expect(formatNumber('')).toBe('-')
    expect(formatNumber(Number.NaN)).toBe('-')
    expect(formatNumber(Number.POSITIVE_INFINITY)).toBe('-')
    expect(formatNumber('not-a-number')).toBe('-')
  })

  it('默认小数位为 0，四舍五入', () => {
    expect(formatNumber(1234.56)).toBe('1,235')
    expect(formatNumber(1234.44)).toBe('1,234')
  })
})
