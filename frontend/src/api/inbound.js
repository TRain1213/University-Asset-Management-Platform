import { request, writeHeaders } from './http'

export function listInboundOrders(params = {}) {
  return request('/inbound-orders' + query(params))
}

export function getInboundOrder(id) {
  return request('/inbound-orders/' + id)
}

export function createInboundOrder(payload, csrfToken) {
  return request('/inbound-orders', { method: 'POST', body: payload, headers: writeHeaders(csrfToken) })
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