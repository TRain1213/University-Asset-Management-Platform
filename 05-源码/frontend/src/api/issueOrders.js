import { request, writeHeaders } from './http'

export function listIssueOrders(params = {}) {
  const search = new URLSearchParams()
  if (params.page) search.set('page', String(params.page))
  if (params.size) search.set('size', String(params.size))
  if (params.q) search.set('q', params.q)
  if (params.labId) search.set('labId', String(params.labId))
  if (params.consumableId) search.set('consumableId', String(params.consumableId))
  const suffix = search.toString()
  return request('/issue-orders' + (suffix ? '?' + suffix : ''))
}

export function getIssueOrder(orderId) {
  return request('/issue-orders/' + encodeURIComponent(orderId))
}

export function issueConsumableApplication(applyId, payload, csrfToken, idempotencyKey) {
  return request('/consumable-applications/' + encodeURIComponent(applyId) + '/issue', {
    method: 'POST',
    headers: writeHeaders(csrfToken, idempotencyKey),
    body: { remark: payload && payload.remark ? payload.remark : null },
  })
}