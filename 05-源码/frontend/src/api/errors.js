// 错误码适配与提示文案（S02-2）。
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

// 把任意异常折算成界面可直接用的三件套：文案、错误码、服务端请求号。
export function describeError(error) {
  if (!(error instanceof ApiError)) {
    return { message: '未知错误', code: 'CLIENT_UNKNOWN', requestId: '' }
  }

  if (error.kind === 'timeout') {
    return { message: '请求超时，未收到后端响应（无服务端请求号）', code: error.code, requestId: '' }
  }
  if (error.kind === 'network') {
    return { message: '网络或代理不可用，未能连接后端（无服务端请求号）', code: error.code, requestId: '' }
  }
  if (error.kind === 'protocol') {
    return { message: error.message + '（无服务端请求号）', code: error.code, requestId: '' }
  }

  const key = PAGE_TO_API_ERROR[error.code] || error.code
  // 服务端给的 message 更具体（例如「结果超过 500 行，请缩小范围」），优先用它；
  // 只有在服务端没给文案时才退回本地词表，避免把可操作的原因替换成笼统的「数据不合法」。
  const fromServer = typeof error.message === 'string' ? error.message.trim() : ''
  const base = fromServer || CODE_TEXT[key] || '请求失败'
  // 请求号由各页面模板单独渲染（banner__rid），这里不再拼进文案，避免同一句里出现两次。
  return { message: base, code: error.code, requestId: error.requestId }
}

// 弹窗/行内错误没有 banner__rid 那个位置，把请求号折进文案里，
// 否则「去掉 message 里的请求号」会让弹窗错误失去可追溯性（第五轮 R5-01）。
export function errorTextOf(error) {
  const info = describeError(error)
  return info.requestId ? info.message + '（请求号 ' + info.requestId + '）' : info.message
}
