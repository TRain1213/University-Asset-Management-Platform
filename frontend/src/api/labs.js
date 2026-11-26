// 实验室接口（S15）。写操作带 CSRF 与幂等键，键由浏览器生成一次性 UUID。
import { request, writeHeaders } from './http'

export function listLabs(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  const suffix = search.toString() ? '?' + search.toString() : ''
  return request('/labs' + suffix)
}

export function listLabOptions(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  const suffix = search.toString() ? '?' + search.toString() : ''
  return request('/labs/options' + suffix)
}

export function createLab(payload, csrfToken) {
  return request('/labs', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}

export function updateLab(id, payload, csrfToken) {
  return request('/labs/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}

export function setLabStatus(id, status, csrfToken) {
  return request('/labs/' + id + '/status', { method: 'PUT', body: { status }, headers: writeHeaders(csrfToken) })
}

export function removeLab(id, csrfToken) {
  return request('/labs/' + id, { method: 'DELETE', headers: writeHeaders(csrfToken) })
}
