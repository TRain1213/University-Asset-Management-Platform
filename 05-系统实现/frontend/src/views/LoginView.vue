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
          <input
            v-model="form.password"
            class="auth__input"
            data-test="login-password"
            type="password"
            autocomplete="current-password"
          />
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
