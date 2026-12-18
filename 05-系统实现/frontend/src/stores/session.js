// 会话状态：一份单例，页面只读它、不各自缓存用户。
// status 取值：unknown（还没问过后端）/ loading / guest（401）/ authed。
import { reactive, readonly } from 'vue'
import { fetchMe, login as apiLogin, logout as apiLogout, saveProfile } from '../api/auth'
import { setUnauthorizedHandler } from '../api/http'

const state = reactive({
  status: 'unknown',
  user: null,
  csrfToken: '',
  error: null,
})

setUnauthorizedHandler(() => {
  state.user = null
  state.csrfToken = ''
  state.status = 'guest'
  if (typeof window !== 'undefined' && !['/login', '/register'].includes(window.location.pathname)) {
    const redirect = encodeURIComponent(window.location.pathname + window.location.search)
    window.location.assign('/login?redirect=' + redirect)
  }
})

let pending = null

async function refresh() {
  state.status = 'loading'
  try {
    const { data } = await fetchMe()
    state.user = data
    state.csrfToken = data.csrfToken
    state.status = 'authed'
    state.error = null
    return state.user
  } catch (error) {
    state.user = null
    state.csrfToken = ''
    state.status = error && error.status === 401 ? 'guest' : 'unknown'
    state.error = error
    return null
  }
}

/** 只在 unknown 时问后端一次；并发调用共用同一个请求。 */
export function ensureSession() {
  if (state.status === 'authed') return Promise.resolve(state.user)
  if (state.status === 'guest') return Promise.resolve(null)
  if (!pending) pending = refresh().finally(() => { pending = null })
  return pending.then(() => (state.status === 'authed' ? state.user : null))
}

export async function login(username, password) {
  await apiLogin(username, password)
  return refresh()
}

export async function logout() {
  try {
    await apiLogout(state.csrfToken)
  } finally {
    state.user = null
    state.csrfToken = ''
    state.status = 'guest'
  }
}

export async function updateProfile(payload) {
  const { data } = await saveProfile(payload, state.csrfToken)
  state.user = data
  state.csrfToken = data.csrfToken
  return data
}

export const session = readonly(state)
export { refresh as reloadSession }
