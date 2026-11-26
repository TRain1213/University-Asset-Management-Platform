// 当前只登记一个接口：API-095 GET /api/v1/health（PUBLIC，只读）。
// 其余 95 个操作等对应步骤放行后再逐个接入，不提前铺开。
import { request } from './http'

export function getHealth() {
  return request('/health')
}