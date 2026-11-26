<template>
  <div class="auth">
    <div class="auth__card">
      <p class="auth__brand">实验室资产管控平台</p>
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
.auth {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: var(--tint);
  padding: 24px;
}
.auth__card {
  width: 100%;
  max-width: 400px;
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
  line-height: 1.6;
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
.auth__ok {
  margin: 0;
  padding: 8px 10px;
  border: 1px solid #cfe6cf;
  background: #f4fbf4;
  color: #2f6b3a;
  font-size: 12px;
  border-radius: var(--radius);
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
