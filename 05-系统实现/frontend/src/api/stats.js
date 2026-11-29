// 统计接口（S39 设备分布 / S40 首页汇总与领用统计）。下钻不另开接口：
// 设备走 /devices 的筛选，耗材领用走 /stock-issue-orders 的 consumableId 过滤。
import { request } from './http'

function query(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  return search.toString() ? '?' + search.toString() : ''
}

export function getDeviceStats(params) {
  return request('/stats/devices' + query(params))
}

/** 首页汇总（API-089）：三种角色各自的设备数、预警数、本人待审计数。 */
export function getHomeStats() {
  return request('/stats/home')
}

/** 按品目领用统计（API-091）：区间必传成对，issuedQuantity 是数量之和而不是条数。 */
export function getItemStats(params) {
  return request('/stats/items' + query(params))
}