import { request, writeHeaders } from './http'

export function listRepairReports(params = {}) {
  return request('/repair-reports' + query(params))
}

export function getRepairReport(reportId) {
  return request('/repair-reports/' + reportId)
}

export function createRepairReport(body, csrfToken) {
  return request('/repair-reports', {
    method: 'POST',
    body,
    headers: writeHeaders(csrfToken),
  })
}

export function startRepairProcessing(reportId, body, csrfToken) {
  return request('/repair-reports/' + reportId + '/processing', {
    method: 'POST',
    body,
    headers: writeHeaders(csrfToken),
  })
}

export function finishRepairReport(reportId, body, csrfToken) {
  return request('/repair-reports/' + reportId + '/result', {
    method: 'POST',
    body,
    headers: writeHeaders(csrfToken),
  })
}

export function listRepairRecords(params = {}) {
  return request('/repair-records' + query(params))
}

export function getRepairRecord(recordId) {
  return request('/repair-records/' + recordId)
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