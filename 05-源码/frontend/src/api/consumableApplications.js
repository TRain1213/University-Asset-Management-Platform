import { request, writeHeaders } from './http'

export function listConsumableApplications(params = {}) {
  const search = new URLSearchParams()
  if (params.page) search.set('page', String(params.page))
  if (params.size) search.set('size', String(params.size))
  if (params.q) search.set('q', params.q)
  if (params.labId) search.set('labId', String(params.labId))
  if (params.reviewStatus) search.set('reviewStatus', params.reviewStatus)
  if (params.executionStatus) search.set('executionStatus', params.executionStatus)
  if (params.progress) search.set('progress', params.progress)
  const suffix = search.toString()
  return request('/consumable-applications' + (suffix ? '?' + suffix : ''))
}

export function getConsumableApplication(applyId) {
  return request('/consumable-applications/' + encodeURIComponent(applyId))
}

export function createConsumableApplication(payload, csrfToken, idempotencyKey) {
  return request('/consumable-applications', {
    method: 'POST',
    headers: writeHeaders(csrfToken, idempotencyKey),
    body: {
      consumableId: String(payload.consumableId),
      quantity: Number(payload.quantity),
      purpose: payload.purpose,
    },
  })
}

export function reviewConsumableApplication(applyId, payload, csrfToken, idempotencyKey) {
  return request('/consumable-applications/' + encodeURIComponent(applyId) + '/review', {
    method: 'POST',
    headers: writeHeaders(csrfToken, idempotencyKey),
    body: {
      decision: payload.decision,
      opinion: payload.opinion,
    },
  })
}