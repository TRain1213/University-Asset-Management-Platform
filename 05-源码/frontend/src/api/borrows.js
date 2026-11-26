// 借用查询接口（S28：API-054 管理端列表 / API-055 我的借用 / API-056 详情）。
// 三个都是只读，不带幂等键与 CSRF；范围由服务端按角色裁剪。
import { request } from './http'

function query(params) {
  const search = new URLSearchParams()
  Object.entries(params || {}).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, value)
  })
  return search.toString() ? '?' + search.toString() : ''
}

export function listBorrows(params) {
  return request('/borrows' + query(params))
}

export function listMyBorrows(params) {
  return request('/me/borrows' + query(params))
}

export function getBorrow(id) {
  return request('/borrows/' + id)
}
