export function quantityError(value) {
  const text = String(value ?? '').trim()
  return /^\d+$/.test(text) && Number(text) >= 1 && Number(text) <= 2147483647
    ? '' : '数量必须是 1 到 2147483647 之间的整数'
}

export function textError(value, label, limit = 500) {
  const text = String(value ?? '').trim()
  if (!text) return '请填写' + label
  return text.length > limit ? label + '不能超过 ' + limit + ' 个字符' : ''
}
