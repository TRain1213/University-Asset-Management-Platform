import { request } from './http'

/** 库存流水只读：时间区间必须成对（左闭右开），页面默认给最近 30 天。 */
export function listStockRecords(params = {}) {
  const search = new URLSearchParams()
  Object.keys(params).forEach((key) => {
    const value = params[key]
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, value)
    }
  })
  const text = search.toString()
  return request('/stock-records' + (text ? '?' + text : ''))
}