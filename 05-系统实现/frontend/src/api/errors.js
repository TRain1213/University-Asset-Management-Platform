// 错误码适配与提示文案。
// 后端以 OpenAPI 的 errorCodesByHttp 为准（25 码）；页面侧原型词表只做适配，不另造协议。
import { ApiError } from './http'

// 页面侧词表 → OpenAPI 码（两边并存，前端统一以 OpenAPI 为准）
export const PAGE_TO_API_ERROR = {
  VALIDATION_ERROR: 'VALIDATION_FAILED',
  RESOURCE_NOT_FOUND: 'NOT_FOUND',
  SESSION_EXPIRED: 'UNAUTHENTICATED',
  AUTH_REQUIRED: 'UNAUTHENTICATED',
  CSRF_INVALID: 'CSRF_REJECTED',
  DUPLICATE_CODE: 'DUPLICATE_IDENTIFIER',
}

const CODE_TEXT = {
  VALIDATION_FAILED: '提交的数据不合法',
  NOT_FOUND: '对象不存在或不在你的范围内',
  FORBIDDEN: '当前角色无权执行该操作',
  UNAUTHENTICATED: '未登录或会话已失效',
  CSRF_REJECTED: '请求校验失败，请刷新页面后重试',
  DUPLICATE_IDENTIFIER: '编号或标识已存在',
  SERVICE_UNAVAILABLE: '服务暂不可用（未确认本次请求是否已提交）',
  INTERNAL_ERROR: '服务内部错误',
}

const FIELD_CN = {
  expectedReturnAt: '预计归还时间',
  startAt: '开始时间',
  endAt: '结束时间',
  completedAt: '完成时间',
  purchasedAt: '购置时间',
  labId: '所属实验室',
  deviceId: '设备',
  deviceIds: '设备列表',
  consumableId: '耗材品目',
  deviceCategoryId: '设备类别',
  consumableCategoryId: '耗材类别',
  deviceModelId: '设备型号',
  borrowId: '借用记录',
  reportId: '报修单',
  username: '登录账号',
  password: '密码',
  newPassword: '新密码',
  oldPassword: '原密码',
  conditionNote: '归还说明',
  faultDescription: '故障描述',
  resultDescription: '维修说明',
  repairerName: '维修人',
  purpose: '用途',
  source: '入库来源',
  opinion: '审核意见',
  specification: '规格',
  unit: '计量单位',
  name: '名称',
  code: '编号',
  remark: '备注',
  quantity: '数量',
  warningThreshold: '预警阈值',
  assetNo: '资产编号',
  page: '页码',
  size: '每页条数',
}

// 把后端校验文案精简成普通用户一眼能看懂的纯中文短句：
// 去掉「字段校验未通过：」前缀；替换偶发英文变量名；同一字段同时触发「必填」和「长度或范围不符」时只保留「必填」。
function simplifyMessage(raw) {
  let text = typeof raw === 'string' ? raw.trim() : ''
  if (!text) return ''
  text = text.replace(/^字段校验未通过[：:]\s*/, '')
  for (const [en, cn] of Object.entries(FIELD_CN)) {
    text = text.replace(new RegExp('\\b' + en + '\\b\\s*', 'g'), cn)
  }
  if (!text.includes('；')) return text

  const parts = text.split('；').map((s) => s.trim()).filter(Boolean)
  const requiredFields = new Set(
    parts.filter((p) => p.endsWith('必填')).map((p) => p.slice(0, -2)),
  )
  const seen = new Set()
  const cleaned = []
  for (const p of parts) {
    let redundant = false
    for (const field of requiredFields) {
      if (p !== field + '必填' && p.startsWith(field)) {
        redundant = true
        break
      }
    }
    if (!redundant && !seen.has(p)) {
      seen.add(p)
      cleaned.push(p)
    }
  }
  return cleaned.join('；')
}

// 把任意异常折算成界面可直接用的三件套：文案、错误码、服务端请求号。
export function describeError(error) {
  if (!(error instanceof ApiError)) {
    return { message: '操作未完成，请刷新后重试', code: '', requestId: '' }
  }

  if (error.kind === 'timeout') {
    return { message: '请求超时，请稍后重试', code: '', requestId: '' }
  }
  if (error.kind === 'network') {
    return { message: '网络或代理不可用，未能连接后端', code: '', requestId: '' }
  }
  if (error.kind === 'protocol') {
    return { message: error.message, code: '', requestId: '' }
  }

  const key = PAGE_TO_API_ERROR[error.code] || error.code
  // 服务端给的 message 更具体（例如「结果超过 500 行，请缩小范围」），优先用它；
  // 只有在服务端没给文案时才退回本地词表，避免把可操作的原因替换成笼统的「数据不合法」。
  const fromServer = simplifyMessage(error.message)
  const base = fromServer || CODE_TEXT[key] || '请求失败'
  // 界面不再向普通用户暴露英文错误码（如 VALIDATION_FAILED），仅保留清晰中文提示与请求号。
  return { message: base, code: '', requestId: error.requestId }
}

// 弹窗/行内错误没有 banner__rid 那个位置，把请求号折进文案里，
// 否则「去掉 message 里的请求号」会让弹窗错误失去可追溯性（第五轮 R5-01）。
export function errorTextOf(error) {
  const info = describeError(error)
  return info.requestId ? info.message + '（请求号 ' + info.requestId + '）' : info.message
}
