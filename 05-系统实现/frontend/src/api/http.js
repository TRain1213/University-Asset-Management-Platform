// 同源请求层（S02-2）：只负责把一次 fetch 变成「成功的数据」或「可归因的失败」。
// 三条硬规则：
// 1) 成功必须同时满足 HTTP 2xx、body.code === 'OK'、有 data —— 只看其中一条都不算成功。
// 2) 失败分两种：后端返回的失败（有服务端 requestId）与到不了后端的失败（网络/超时/非 JSON）。
// 3) requestId 只能来自服务端（响应头 X-Request-Id 或 body.requestId），拿不到就是空串，绝不生成。

const BASE = '/api/v1'
const DEFAULT_TIMEOUT = 8000

let unauthorizedHandler = null

export function setUnauthorizedHandler(fn) {
  unauthorizedHandler = typeof fn === 'function' ? fn : null
}

export class ApiError extends Error {
  constructor({ kind, code, message, requestId = '', status = 0, fields = [] }) {
    super(message)
    this.name = 'ApiError'
    this.kind = kind
    this.code = code
    this.requestId = requestId
    this.status = status
    this.fields = fields
  }
}

function pickRequestId(response, body) {
  let fromHeader = ''
  try {
    fromHeader = response.headers.get('X-Request-Id') || ''
  } catch {
    fromHeader = ''
  }
  const fromBody = body && typeof body.requestId === 'string' ? body.requestId : ''
  return fromHeader || fromBody || ''
}

function isJson(response) {
  let type = ''
  try {
    type = response.headers.get('Content-Type') || ''
  } catch {
    type = ''
  }
  return type.toLowerCase().indexOf('json') >= 0
}

export async function request(path, options = {}) {
  const { method = 'GET', body, headers = {}, timeout = DEFAULT_TIMEOUT } = options

  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), timeout)
  const init = {
    method,
    credentials: 'same-origin',
    headers: { Accept: 'application/json', ...headers },
    signal: controller.signal,
  }
  if (body !== undefined) {
    init.headers['Content-Type'] = 'application/json'
    init.body = typeof body === 'string' ? body : JSON.stringify(body)
  }

  let response
  try {
    response = await fetch(BASE + path, init)
  } catch (error) {
    // 请求根本没到后端：代理没起、后端停掉、断网或超时。
    // 这里没有服务端 requestId，一律留空，由界面显示「无服务端请求号」。
    const timeoutLike = controller.signal.aborted
    throw new ApiError({
      kind: timeoutLike ? 'timeout' : 'network',
      code: timeoutLike ? 'CLIENT_TIMEOUT' : 'CLIENT_NETWORK_ERROR',
      message: timeoutLike ? '请求超时，未收到后端响应' : '网络或代理不可用，未能连接后端',
    })
  } finally {
    clearTimeout(timer)
  }

  const text = await response.text()
  let parsed = null
  let parseFailed = false
  if (text) {
    try {
      parsed = JSON.parse(text)
    } catch {
      parseFailed = true
    }
  }

  if (parseFailed || !isJson(response)) {
    // 代理错误页、网关 HTML、空响应：属于协议层失败，不是业务失败。
    throw new ApiError({
      kind: 'protocol',
      code: 'CLIENT_INVALID_RESPONSE',
      message: '响应不是统一 JSON 信封，可能是代理或网关返回的错误页',
      requestId: pickRequestId(response, null),
      status: response.status,
    })
  }

  const requestId = pickRequestId(response, parsed)

  if (response.ok && parsed && parsed.code === 'OK' && parsed.data !== undefined) {
    return { data: parsed.data, requestId, status: response.status }
  }

  const data = (parsed && parsed.data) || {}
  const apiError = new ApiError({
    kind: 'server',
    code: (parsed && parsed.code) || 'HTTP_' + response.status,
    message: data.message || '请求失败',
    requestId,
    status: response.status,
    fields: Array.isArray(data.fields) ? data.fields : [],
  })
  if (response.status === 401 && path !== '/auth/login' && path !== '/auth/me' && unauthorizedHandler) {
    unauthorizedHandler(apiError)
  }
  throw apiError
}

// ---- 写操作公共头（R2-02）----
// 12 个 api 模块原来各自复制了一份「兜底生成幂等键 + 拼 X-CSRF-Token」的写法，
// 现在统一走这两个助手；对外行为不变：方法、路径、body、响应处理都不受影响。
// 幂等键由浏览器生成；同一个逻辑请求重试时，调用方应把上次的 key 传进来复用。
export function newIdempotencyKey() {
  const webCrypto = typeof globalThis !== 'undefined' ? globalThis.crypto : undefined
  if (webCrypto && typeof webCrypto.randomUUID === 'function') {
    return webCrypto.randomUUID()
  }
  return 'key-' + Date.now() + '-' + Math.random().toString(16).slice(2, 10)
}

export function writeHeaders(csrfToken, idempotencyKey) {
  return {
    'X-CSRF-Token': csrfToken || '',
    'Idempotency-Key': idempotencyKey || newIdempotencyKey(),
  }
}

export const apiBase = BASE