/**
 * 数字千分位格式化
 * @param value 数字或数字字符串
 * @param digits 保留的小数位数，默认 0
 * @returns 格式化后的字符串；null / undefined / NaN / 非数字 返回 '-'
 */
export function formatNumber(
  value: number | string | null | undefined,
  digits = 0,
): string {
  if (value === null || value === undefined || value === '') {
    return '-'
  }

  const num = typeof value === 'number' ? value : Number(value)
  if (!Number.isFinite(num)) {
    return '-'
  }

  const fixed = num.toFixed(digits)
  const [integerPart, decimalPart] = fixed.split('.')
  // 单独处理负号，避免把符号也按三位分组
  const isNegative = integerPart.startsWith('-')
  const digitsOnly = isNegative ? integerPart.slice(1) : integerPart
  const grouped = digitsOnly.replace(/\B(?=(\d{3})+(?!\d))/g, ',')

  const result = `${isNegative ? '-' : ''}${grouped}`
  return decimalPart ? `${result}.${decimalPart}` : result
}
