<template>
  <div class="auth">
    <div class="auth__card auth__card--wide">
      <p class="auth__brand">实验室资产管控平台</p>
      <p class="auth__note">个人中心（P03）：姓名与联系方式可改；登录名、角色、所属实验室、状态只读</p>
      <h1 class="auth__title">我的资料</h1>

      <dl class="facts" data-test="profile-facts">
        <div class="facts__row"><dt>登录名</dt><dd data-test="fact-username">{{ user && user.username }}</dd></div>
        <div class="facts__row"><dt>角色</dt><dd data-test="fact-role">{{ roleText }}</dd></div>
        <div class="facts__row"><dt>所属实验室</dt><dd data-test="fact-lab">{{ user && user.labId ? '实验室 #' + user.labId : '无（系统级账号）' }}</dd></div>
        <div class="facts__row"><dt>状态</dt><dd data-test="fact-status">{{ user && user.status === 'ENABLED' ? '启用' : '停用' }}</dd></div>
        <div class="facts__row"><dt>会话到期</dt><dd>{{ user && user.sessionExpiresAt }}</dd></div>
      </dl>

      <form class="auth__form" @submit.prevent="save">
        <label class="auth__field">
          <span class="auth__label">姓名</span>
          <input v-model.trim="form.name" class="auth__input" data-test="profile-name" />
        </label>
        <label class="auth__field">
          <span class="auth__label">联系方式（留空即清空）</span>
          <input v-model.trim="form.contact" class="auth__input" data-test="profile-contact" />
        </label>
        <p v-if="errorText" class="auth__error" data-test="profile-error">
          {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
          <span class="auth__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
        </p>
        <p v-if="savedText" class="auth__ok" data-test="profile-saved">{{ savedText }}</p>
        <div class="actions">
          <button class="auth__submit" type="submit" :disabled="saving" data-test="profile-save">
            {{ saving ? '保存中…' : '保存' }}
          </button>
          <button class="secondary" type="button" data-test="profile-logout" @click="doLogout">退出登录</button>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { roleLabel } from '../api/auth'
import { logout, session, updateProfile } from '../stores/session'

const router = useRouter()
const user = computed(() => session.user)
const roleText = computed(() => roleLabel(session.user && session.user.role))
const form = reactive({ name: '', contact: '' })
const saving = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const savedText = ref('')

watch(
  () => session.user,
  (value) => {
    if (!value) return
    form.name = value.name || ''
    form.contact = value.contact || ''
  },
  { immediate: true },
)

async function save() {
  saving.value = true
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  savedText.value = ''
  try {
    const payload = { name: form.name }
    if (form.contact) payload.contact = form.contact
    const updated = await updateProfile(payload)
    savedText.value = '已保存：角色与状态未变（' + roleLabel(updated.role) + ' / ' + updated.status + '）'
  } catch (error) {
    errorText.value = error.message || '保存失败'
    errorCode.value = error.code || ''
    requestId.value = error.requestId || ''
    if (error.status === 401) router.replace({ name: 'login', query: { redirect: '/profile' } })
  } finally {
    saving.value = false
  }
}

async function doLogout() {
  await logout()
  router.replace({ name: 'login' })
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
.auth__card--wide {
  max-width: 480px;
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
  margin: 0 0 16px;
  font-size: 20px;
  font-weight: 600;
  color: #1d2129;
}
.facts {
  margin: 0 0 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius);
}
.facts__row {
  display: grid;
  grid-template-columns: 96px 1fr;
  gap: 8px;
  padding: 8px 12px;
  border-bottom: 1px solid var(--line);
  font-size: 13px;
}
.facts__row:last-child {
  border-bottom: none;
}
.facts dt {
  color: var(--muted);
}
.facts dd {
  margin: 0;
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
.actions {
  display: flex;
  gap: 10px;
}
.auth__submit {
  flex: 1;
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
.secondary {
  height: 36px;
  padding: 0 14px;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  background: #fff;
  color: #444;
  font-size: 13px;
  cursor: pointer;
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
</style>
