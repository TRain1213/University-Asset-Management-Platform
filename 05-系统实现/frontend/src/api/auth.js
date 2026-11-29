// 认证接口（S09 / S10）：登录、注册、当前用户、资料替换、退出。
// 这里只做请求编排；「谁已登录」由 stores/session.js 持有，避免两处状态打架。
import { request } from './http'

export function login(username, password) {
  return request('/auth/login', { method: 'POST', body: { username, password } })
}

export function register(payload) {
  return request('/auth/register', { method: 'POST', body: payload })
}

export function fetchMe() {
  return request('/auth/me')
}

export function saveProfile(payload, csrfToken) {
  return request('/auth/me', {
    method: 'PUT',
    body: payload,
    headers: { 'X-CSRF-Token': csrfToken || '' },
  })
}

export function logout(csrfToken) {
  return request('/auth/logout', {
    method: 'POST',
    body: {},
    headers: { 'X-CSRF-Token': csrfToken || '' },
  })
}

export const ROLE_LABELS = {
  USER: '使用人员',
  ASSET_ADMIN: '资产管理员',
  SYSTEM_ADMIN: '系统管理员',
}

export function roleLabel(role) {
  return ROLE_LABELS[role] || role || ''
}
