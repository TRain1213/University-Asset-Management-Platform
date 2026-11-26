import { request } from './http'

// 首页（P04—P06）与本人历史（P29）用到的读接口。
// 首页只读：所有数字都从既有接口取，权限由服务端按角色裁剪，前端不再自己加范围。
export function getHomeStats() {
  return request('/stats/home')
}

export function countEnabledUsers() {
  return request('/users?status=ENABLED&size=1')
}

export function countEnabledLabs() {
  return request('/labs?status=ENABLED&size=1')
}

export function countPendingReturns() {
  return request('/device-returns?status=PENDING&size=1')
}

export function countOpenRepairs() {
  return request('/repair-reports?status=REPORTED&size=1')
}

export function countProcessingRepairs() {
  return request('/repair-reports?status=PROCESSING&size=1')
}

export function countMyBorrows(state) {
  return request('/me/borrows?state=' + encodeURIComponent(state) + '&size=1')
}

export function listLowItems(size = 10) {
  return request('/consumables?warningState=LOW&size=' + size)
}

export function listMyLab(size = 1) {
  return request('/labs?size=' + size)
}

export function listMyRecords(params = {}) {
  const search = new URLSearchParams()
  Object.keys(params).forEach((key) => {
    const value = params[key]
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, value)
    }
  })
  const text = search.toString()
  return request('/me/records' + (text ? '?' + text : ''))
}

// 首页「最近留痕」用：业务留痕查询（时间窗必传，按角色裁剪）
export function listBusinessLogs(params = {}) {
  const search = new URLSearchParams()
  Object.keys(params).forEach((key) => {
    const value = params[key]
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, value)
    }
  })
  const text = search.toString()
  return request('/business-logs' + (text ? '?' + text : ''))
}
