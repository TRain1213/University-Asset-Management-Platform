<template>
  <div class="auth">
    <div class="auth__card">
      <p class="auth__brand">
        <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="M9 3h6M10 3v5.4L5.2 17a2 2 0 0 0 1.7 3h10.2a2 2 0 0 0 1.7-3L14 8.4V3" />
          <path d="M7.5 14h9" />
        </svg>
        <span>实验室资产管控平台</span>
      </p>
      <p class="auth__note">统一身份认证 · 设备借还与耗材库存全流程管控</p>
      <h1 class="auth__title">登录</h1>
      <form class="auth__form" @submit.prevent="submit">
        <label class="auth__field">
          <span class="auth__label">登录名</span>
          <input v-model.trim="form.username" class="auth__input" data-test="login-username" autocomplete="username" />
        </label>
        <label class="auth__field">
          <span class="auth__label">口令</span>
          <div class="pwd-wrap">
            <input
              v-model="form.password"
              class="auth__input pwd-wrap__input"
              data-test="login-password"
              :type="showPassword ? 'text' : 'password'"
              autocomplete="current-password"
            />
            <button
              type="button"
              class="pwd-wrap__toggle"
              :aria-label="showPassword ? '隐藏口令' : '显示口令'"
              @click="showPassword = !showPassword"
            >
              <svg v-if="!showPassword" viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round"><path d="M1.5 8s2.5-4.5 6.5-4.5S14.5 8 14.5 8s-2.5 4.5-6.5 4.5S1.5 8 1.5 8Z"/><circle cx="8" cy="8" r="2"/></svg>
              <svg v-else viewBox="0 0 16 16" width="16" height="16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round"><path d="M2 2l12 12M6.6 6.6a2 2 0 0 0 2.8 2.8M4.3 4.3C2.6 5.5 1.5 8 1.5 8s2.5 4.5 6.5 4.5c1.4 0 2.6-.5 3.7-1.3M9.7 3.8C9.2 3.6 8.6 3.5 8 3.5c-4 0-6.5 4.5-6.5 4.5"/></svg>
            </button>
          </div>
        </label>
        <p v-if="errorText" class="auth__error" data-test="login-error">
          {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
          <span class="auth__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
        </p>
        <button class="auth__submit" type="submit" :disabled="submitting" data-test="login-submit">
          {{ submitting ? '登录中…' : '登录' }}
        </button>
        <p class="auth__switch">
          还没有账号？<router-link to="/register" data-test="to-register">注册一个使用人员账号</router-link>
        </p>
      </form>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { login, session } from '../stores/session'

const router = useRouter()
const route = useRoute()
const form = reactive({ username: '', password: '' })
const showPassword = ref(false)
const submitting = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')

async function submit() {
  submitting.value = true
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  try {
    await login(form.username, form.password)
    // 登录后按角色落到各自首页（R01 可测试条件①）；只有从受保护页面被拦回来时才回原地址
    const role = session.user && session.user.role
    const homeByRole = {
      SYSTEM_ADMIN: '/home/system',
      ASSET_ADMIN: '/home/asset',
      USER: '/home/user',
    }
    const fallback = homeByRole[role] || '/'
    const target = typeof route.query.redirect === 'string' ? route.query.redirect : fallback
    router.replace(target)
  } catch (error) {
    errorText.value = error.message || '登录失败'
    errorCode.value = error.code || ''
    requestId.value = error.requestId || ''
    if (session.status === 'authed') return
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.pwd-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.pwd-wrap__input {
  width: 100%;
  padding-right: 36px;
}

.pwd-wrap__toggle {
  position: absolute;
  right: 6px;
  width: 28px;
  height: 28px;
  border: 0;
  background: transparent;
  color: var(--muted);
  border-radius: 4px;
  display: grid;
  place-items: center;
  cursor: pointer;
}

.pwd-wrap__toggle:hover {
  color: var(--ink);
  background: var(--tint);
}

.auth__card {
  padding: 36px 36px 30px;
  border: 1px solid var(--line);
  border-radius: 10px;
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
}

.auth__brand {
  margin: 0;
  gap: 8px;
  color: var(--accent);
  font-weight: 600;
}

.auth__note {
  margin: 6px 0 0;
  font-size: 12.5px;
  color: var(--muted);
  line-height: 1.6;
}

.auth__title {
  margin: 28px 0 20px;
  font-size: 20px;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.auth__form {
  gap: 16px;
}

.auth__field {
  gap: 6px;
}

.auth__label {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--ink-2);
}

.auth__input {
  height: 40px;
  padding: 0 12px;
  border: 1px solid var(--line-strong);
  border-radius: var(--radius-sm);
  background: var(--surface);
  font-size: 14px;
  transition: border-color 0.14s ease, box-shadow 0.14s ease;
}

.auth__input:hover {
  border-color: #94a3b8;
}

.auth__input:focus {
  outline: none;
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-ring);
}

.auth__submit {
  height: 40px;
  margin-top: 6px;
  border-radius: var(--radius-sm);
  font-size: 14px;
  font-weight: 500;
  box-shadow: none;
}

.auth__submit:focus-visible {
  outline: none;
  box-shadow: 0 0 0 3px var(--accent-ring);
}

.auth__switch {
  margin: 4px 0 0;
  padding-top: 16px;
  border-top: 1px solid var(--line);
  text-align: center;
  font-size: 12.5px;
}
</style>
