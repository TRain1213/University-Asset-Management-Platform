// 人员管理接口（S14）。写操作都要带 CSRF 与幂等键：
// 幂等键由浏览器生成一次性 UUID，重试同一个逻辑请求时应该复用同一个键。
import { request, writeHeaders } from './http'

export function listUsers(params, csrfToken) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  const suffix = search.toString() ? '?' + search.toString() : ''
  return request('/users' + suffix)
}

export function createUser(payload, csrfToken) {
  return request('/users', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}

export function updateUser(id, payload, csrfToken) {
  return request('/users/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}

export function assignUser(id, payload, csrfToken) {
  return request('/users/' + id + '/assignment', { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}

export function setUserStatus(id, status, csrfToken) {
  return request('/users/' + id + '/status', { method: 'PUT', body: { status }, headers: writeHeaders(csrfToken) })
}

export function resetUserPassword(id, newPassword, csrfToken) {
  return request('/users/' + id + '/reset-password', {
    method: 'POST',
    body: { newPassword },
    headers: writeHeaders(csrfToken),
  })
}

export function removeUser(id, csrfToken) {
  return request('/users/' + id, { method: 'DELETE', headers: writeHeaders(csrfToken) })
}

export function listUserOptions(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  const suffix = search.toString() ? '?' + search.toString() : ''
  return request('/users/options' + suffix)
}
