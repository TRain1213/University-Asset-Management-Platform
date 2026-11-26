<template>
  <div class="auth">
    <div class="auth__card">
      <p class="auth__brand">实验室资产管控平台</p>
      <p class="auth__note">设计原型 · 真实会话登录</p>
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

<style scoped>
.auth {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: var(--tint);
  padding: 24px;
}
.auth__card {
  width: 100%;
  max-width: 380px;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 28px 28px 24px;
}
.auth__brand {
  margin: 0;
  font-size: 13px;
  letter-spacing: 0.08em;
  color: var(--accent);
}
.auth__note {
  margin: 4px 0 20px;
  font-size: 12px;
  color: var(--muted);
}
.auth__title {
  margin: 0 0 18px;
  font-size: 20px;
  font-weight: 600;
  color: #1d2129;
}
.auth__form {
  display: grid;
  gap: 14px;
}
.auth__field {
  display: grid;
  gap: 6px;
}
.auth__label {
  font-size: 12px;
  color: var(--muted);
}
.auth__input {
  height: 34px;
  padding: 0 10px;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  font-size: 14px;
  outline: none;
}
.auth__input:focus {
  border-color: var(--accent);
}
.auth__submit {
  height: 36px;
  border: 1px solid var(--accent);
  border-radius: var(--radius);
  background: var(--accent);
  color: #fff;
  font-size: 14px;
  cursor: pointer;
}
.auth__submit:disabled {
  opacity: 0.6;
  cursor: default;
}
.auth__error {
  margin: 0;
  padding: 8px 10px;
  border: 1px solid #f0c9c9;
  background: #fdf3f3;
  color: #b23b3b;
  font-size: 12px;
  line-height: 1.6;
  border-radius: var(--radius);
}
.auth__rid {
  display: block;
  color: var(--muted);
}
.auth__switch {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--muted);
}
.auth__switch a {
  color: var(--accent);
}
</style>
