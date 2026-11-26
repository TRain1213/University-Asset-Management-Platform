// 归还接口（S26 登记 / S27 确认 / API-057 列表 / API-059 详情）。
// 登记与确认都是写操作：带 CSRF 与幂等键；重放由服务端按幂等键回放，前端不重试。
import { request, writeHeaders } from './http'

function query(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  return search.toString() ? '?' + search.toString() : ''
}

export function listDeviceReturns(params) {
  return request('/device-returns' + query(params))
}

export function getDeviceReturn(id) {
  return request('/device-returns/' + id)
}

export function registerDeviceReturn(payload, csrfToken) {
  return request('/device-returns', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}

export function confirmDeviceReturn(id, payload, csrfToken) {
  return request('/device-returns/' + id + '/confirm', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}
