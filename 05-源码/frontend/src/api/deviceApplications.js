// 设备申请接口（S21 提交/列表/详情 + S22 审核）。
// 提交与审核都是写操作：带 CSRF 与幂等键，重放由服务端按幂等键回放，前端不重试。
import { request, writeHeaders } from './http'

function query(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  return search.toString() ? '?' + search.toString() : ''
}

export function listDeviceApplications(params) {
  return request('/device-applications' + query(params))
}

export function getDeviceApplication(id) {
  return request('/device-applications/' + id)
}

export function createDeviceApplication(payload, csrfToken) {
  return request('/device-applications', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}

export function reviewDeviceApplication(id, payload, csrfToken) {
  return request('/device-applications/' + id + '/review', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}

// S25 整单借出：审核通过后才可用；任一件不可借则整单不落库（服务端事务保证）。
export function lendDeviceApplication(id, csrfToken) {
  return request('/device-applications/' + id + '/lend', { method: 'POST', body: {}, headers: writeHeaders(csrfToken) })
}
