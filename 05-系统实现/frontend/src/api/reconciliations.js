// 库存与流水净变动核对接口（S38，API-088）：只读，没有修正端点。
import { request } from './http'

export function listStockReconciliations(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  const suffix = search.toString() ? '?' + search.toString() : ''
  return request('/stock-reconciliations' + suffix)
}