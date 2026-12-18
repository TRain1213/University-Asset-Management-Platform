import { loadOptionPages } from './optionPages'
// 分类与型号接口。三套各自独立：设备类别、耗材类别、设备型号不共用一个端点。
import { request, writeHeaders } from './http'

function query(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  return search.toString() ? '?' + search.toString() : ''
}

// ---- 设备类别（API-023..029）----
export function listDeviceCategories(params) {
  return request('/device-categories' + query(params))
}
export function listDeviceCategoryOptions() {
  return loadOptionPages('/device-categories/options')
}
export function createDeviceCategory(payload, csrfToken) {
  return request('/device-categories', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}
export function updateDeviceCategory(id, payload, csrfToken) {
  return request('/device-categories/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}
export function setDeviceCategoryStatus(id, status, csrfToken) {
  return request('/device-categories/' + id + '/status', { method: 'PUT', body: { status }, headers: writeHeaders(csrfToken) })
}
export function removeDeviceCategory(id, csrfToken) {
  return request('/device-categories/' + id, { method: 'DELETE', headers: writeHeaders(csrfToken) })
}

// ---- 耗材类别（API-030..036）----
export function listConsumableCategories(params) {
  return request('/consumable-categories' + query(params))
}
export function listConsumableCategoryOptions() {
  return loadOptionPages('/consumable-categories/options')
}
export function createConsumableCategory(payload, csrfToken) {
  return request('/consumable-categories', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}
export function updateConsumableCategory(id, payload, csrfToken) {
  return request('/consumable-categories/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}
export function setConsumableCategoryStatus(id, status, csrfToken) {
  return request('/consumable-categories/' + id + '/status', { method: 'PUT', body: { status }, headers: writeHeaders(csrfToken) })
}
export function removeConsumableCategory(id, csrfToken) {
  return request('/consumable-categories/' + id, { method: 'DELETE', headers: writeHeaders(csrfToken) })
}

// ---- 设备型号（API-037..043）----
export function listDeviceModels(params) {
  return request('/device-models' + query(params))
}
export function listDeviceModelOptions() {
  return loadOptionPages('/device-models/options')
}
export function createDeviceModel(payload, csrfToken) {
  return request('/device-models', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}
export function updateDeviceModel(id, payload, csrfToken) {
  return request('/device-models/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}
export function setDeviceModelStatus(id, status, csrfToken) {
  return request('/device-models/' + id + '/status', { method: 'PUT', body: { status }, headers: writeHeaders(csrfToken) })
}
export function removeDeviceModel(id, csrfToken) {
  return request('/device-models/' + id, { method: 'DELETE', headers: writeHeaders(csrfToken) })
}
