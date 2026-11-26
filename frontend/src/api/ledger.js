// 台账接口（S37）：设备台账与耗材台账共用一组端点，只改责任人与台账备注。
// 写操作带 CSRF 与幂等键——两个字段都必传（没有值就传 null），清空也走 PUT。
import { request, writeHeaders } from './http'

export function listLedgerEntries(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  const suffix = search.toString() ? '?' + search.toString() : ''
  return request('/ledger-entries' + suffix)
}

export function getLedgerEntry(id) {
  return request('/ledger-entries/' + id)
}

export function updateLedgerEntry(id, payload, csrfToken) {
  return request('/ledger-entries/' + id, { method: 'PUT', body: payload, headers: writeHeaders(csrfToken) })
}