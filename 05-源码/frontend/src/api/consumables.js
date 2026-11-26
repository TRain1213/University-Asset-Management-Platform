import { request, writeHeaders } from './http'

export function listConsumables(params = {}) {
  return request('/consumables' + query(params))
}

export function getConsumable(id) {
  return request('/consumables/' + id)
}

export function createConsumable(payload, csrfToken) {
  return request('/consumables', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
}

export function updateConsumable(id, payload, csrfToken) {
  return request('/consumables/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}

export function removeConsumable(id, csrfToken) {
  return request('/consumables/' + id, { method: 'DELETE', headers: writeHeaders(csrfToken) })
}

function query(params) {
  const search = new URLSearchParams()
  Object.keys(params).forEach((key) => {
    const value = params[key]
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, value)
    }
  })
  const text = search.toString()
  return text ? '?' + text : ''
}