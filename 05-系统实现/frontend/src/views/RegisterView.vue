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
      <p class="auth__note">注册后只能登录为使用人员；资产管理员与系统管理员由后台分配</p>
      <h1 class="auth__title">注册</h1>
      <form class="auth__form" @submit.prevent="submit">
        <label class="auth__field">
          <span class="auth__label">登录名（3—64 位，字母或数字开头）</span>
          <input v-model.trim="form.username" class="auth__input" data-test="reg-username" autocomplete="username" />
        </label>
        <label class="auth__field">
          <span class="auth__label">口令（6—32 位）</span>
          <input v-model="form.password" class="auth__input" data-test="reg-password" type="password" autocomplete="new-password" />
        </label>
        <label class="auth__field">
          <span class="auth__label">姓名</span>
          <input v-model.trim="form.name" class="auth__input" data-test="reg-name" />
        </label>
        <label class="auth__field">
          <span class="auth__label">联系方式（可留空）</span>
          <input v-model.trim="form.contact" class="auth__input" data-test="reg-contact" />
        </label>
        <p v-if="errorText" class="auth__error" data-test="reg-error">
          {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
          <span class="auth__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
        </p>
        <p v-if="done" class="auth__ok" data-test="reg-done">注册成功，请用该账号登录。</p>
        <button class="auth__submit" type="submit" :disabled="submitting" data-test="reg-submit">
          {{ submitting ? '提交中…' : '注册' }}
        </button>
        <p class="auth__switch">
          已有账号？<router-link to="/login" data-test="to-login">去登录</router-link>
        </p>
      </form>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { register } from '../api/auth'

const router = useRouter()
const form = reactive({ username: '', password: '', name: '', contact: '' })
const submitting = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const done = ref(false)

async function submit() {
  submitting.value = true
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  done.value = false
  try {
    const payload = { username: form.username, password: form.password, name: form.name }
    if (form.contact) payload.contact = form.contact
    await register(payload)
    done.value = true
    setTimeout(() => router.push('/login'), 900)
  } catch (error) {
    errorText.value = error.message || '注册失败'
    errorCode.value = error.code || ''
    requestId.value = error.requestId || ''
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>

/* ---- 与登录页统一的卡片 / 输入框 / 按钮 ---- */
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
