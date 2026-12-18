<template>
  <div class="auth">
    <div class="auth__card">
      <AuthBrand />
      <h1 class="auth__title">注册使用人员账号</h1>
      <p class="auth__note">如需管理员权限，请联系系统管理员。</p>
      <form class="auth__form" @submit.prevent="submit">
        <label class="auth__field">
          <span class="auth__label">登录名（3—64 位，字母或数字开头）</span>
          <input v-model.trim="form.username" class="auth__input" data-test="reg-username" autocomplete="username" />
        </label>
        <label class="auth__field">
          <span class="auth__label">密码（6—32 位）</span>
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
import AuthBrand from '../components/AuthBrand.vue'
import { describeError } from '../api/errors'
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
    errorText.value = describeError(error).message
    errorCode.value = ''
    requestId.value = error.requestId || ''
  } finally {
    submitting.value = false
  }
}
</script>
