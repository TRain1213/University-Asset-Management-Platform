<template>
  <div class="auth">
    <div class="auth__card">
      <AuthBrand />
      <h1 class="auth__title">登录</h1>
      <form class="auth__form" @submit.prevent="submit">
        <label class="auth__field">
          <span class="auth__label">登录名</span>
          <input v-model.trim="form.username" class="auth__input" data-test="login-username" autocomplete="username" />
        </label>
        <label class="auth__field">
          <span class="auth__label">密码</span>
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
              :aria-label="showPassword ? '隐藏密码' : '显示密码'"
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
import AuthBrand from '../components/AuthBrand.vue'
import { describeError } from '../api/errors'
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
    errorText.value = describeError(error).message
    errorCode.value = ''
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

</style>
