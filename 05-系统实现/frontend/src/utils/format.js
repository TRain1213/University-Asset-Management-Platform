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

export const REVIEW_LABEL = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }

export const DEVICE_STATUS_LABELS = {
  AVAILABLE: '可借',
  REPAIRING: '维修中',
  BORROWED: '借用中',
  BORROWED_REPAIRING: '借用中·维修受限',
  RETURN_PENDING: '待确认归还',
  RETURN_PENDING_REPAIRING: '待确认归还·维修受限',
}

export function displayStatusText(status) {
  if (!status) return '—'
  return status === 'DISABLED' ? '已停用' : DEVICE_STATUS_LABELS[status] || status
}

const RECORD_TYPE_CN = {
  DEVICE_APPLY: '设备借用申请',
  BORROW: '设备借用记录',
  DEVICE_BORROW: '设备借用记录',
  DEVICE_RETURN: '设备归还记录',
  REPAIR_REPORT: '设备报修单',
  REPAIR_RECORD: '设备维修记录',
  CONSUMABLE_APPLY: '耗材领用申请',
  ISSUE_ORDER: '耗材发放单',
  AUDIT: '审核记录',
  INBOUND_ORDER: '耗材入库单',
  DEVICE: '设备档案',
  CONSUMABLE: '耗材品目',
  LEDGER: '资产台账',
  USER: '人员账号',
  LAB: '实验室',
  DEVICE_CATEGORY: '设备类别',
  CONSUMABLE_CATEGORY: '耗材类别',
  DEVICE_MODEL: '设备型号',
}

export function recordTypeText(type) {
  if (!type) return '—'
  return RECORD_TYPE_CN[type] || type
}

const ACTION_CN = {
  DEVICE_APPLY_CREATED: '提交设备申请',
  DEVICE_APPLY_REVIEWED: '审核设备申请',
  DEVICE_APPLY_LENT: '办理整单借出',
  DEVICE_RETURN_REGISTERED: '登记设备归还',
  DEVICE_RETURN_CONFIRMED: '确认设备归还',
  REPAIR_REPORTED: '提交设备报修',
  REPAIR_PROCESSING: '开始维修处理',
  REPAIR_FINISHED: '登记维修结果',
  CONSUMABLE_APPLY_CREATED: '提交耗材申请',
  CONSUMABLE_APPLY_REVIEWED: '审核耗材申请',
  CONSUMABLE_ISSUED: '办理耗材发放',
  INBOUND_CREATED: '登记耗材入库',
  USER_CREATED: '新增人员',
  USER_UPDATED: '修改人员',
  USER_ASSIGNED: '调整角色/实验室',
  USER_STATUS_CHANGED: '启停人员账号',
  USER_DELETED: '删除人员',
  LAB_CREATED: '新增实验室',
  LAB_UPDATED: '修改实验室',
  LAB_STATUS_CHANGED: '启停实验室',
  LAB_DELETED: '删除实验室',
  DEVICE_CREATED: '登记设备',
  DEVICE_UPDATED: '修改设备',
  CONSUMABLE_CREATED: '新增耗材',
  CONSUMABLE_UPDATED: '修改耗材',
  LEDGER_UPDATED: '维护台账',
}

export function actionLabelText(action) {
  if (!action) return '—'
  return ACTION_CN[action] || action
}
