// 时间与展示格式化公共工具

function pad(n) {
  return String(n).padStart(2, '0')
}

export function shortTime(value, fallback = '') {
  if (value === null || value === undefined || value === '') return fallback
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function shortTimeDash(value) {
  return shortTime(value, '—')
}

export function formatDateTime(value, fallback = '—') {
  if (!value) return fallback
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString('zh-CN', { hour12: false })
}

export function toLocalInput(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function isAdminRole(role) {
  return role === 'SYSTEM_ADMIN' || role === 'ASSET_ADMIN'
}

export function roleText(role) {
  return isAdminRole(role) ? '管理员' : '使用人员'
}
