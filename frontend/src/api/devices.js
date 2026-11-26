// 单件设备接口（S18/S19/S20 的契约，S24 接入前端）。
// 写操作带 CSRF 与幂等键；查询参数一律走 URLSearchParams，空值不发。
import { request, writeHeaders } from './http'

function query(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  return search.toString() ? '?' + search.toString() : ''
}

export function listDevices(params) {
  return request('/devices' + query(params))
}

export function getDevice(id) {
  return request('/devices/' + id)
}

export function createDevice(payload, csrfToken) {
  return request('/devices', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}

export function updateDevice(id, payload, csrfToken) {
  return request('/devices/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}

export function removeDevice(id, csrfToken) {
  return request('/devices/' + id, { method: 'DELETE', headers: writeHeaders(csrfToken) })
}