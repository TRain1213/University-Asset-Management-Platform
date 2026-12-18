<template>
  <div class="auth">
    <div class="auth__card auth__card--wide">
      <p class="auth__brand">
        <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="M9 3h6M10 3v5.4L5.2 17a2 2 0 0 0 1.7 3h10.2a2 2 0 0 0 1.7-3L14 8.4V3" />
          <path d="M7.5 14h9" />
        </svg>
        <span>实验室资产管控平台</span>
      </p>
      <p class="auth__note">个人中心：姓名与联系方式可改；登录名、角色、所属实验室、状态只读</p>
      <h1 class="auth__title">我的资料</h1>

      <dl class="facts" data-test="profile-facts">
        <div class="facts__row"><dt>登录名</dt><dd data-test="fact-username">{{ user && user.username }}</dd></div>
        <div class="facts__row"><dt>角色</dt><dd data-test="fact-role">{{ roleText }}</dd></div>
        <div class="facts__row"><dt>所属实验室</dt><dd data-test="fact-lab">{{ user && user.labId ? '实验室 #' + user.labId : '无（系统级账号）' }}</dd></div>
        <div class="facts__row"><dt>状态</dt><dd data-test="fact-status">{{ user && user.status === 'ENABLED' ? '启用' : '停用' }}</dd></div>
        <div class="facts__row"><dt>会话到期</dt><dd>{{ shortTime(user && user.sessionExpiresAt) }}</dd></div>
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
import { shortTimeDash as shortTime } from '../utils/format'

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
.facts {
  margin: 0 0 18px;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  overflow: hidden;
  background: var(--surface-alt);
}
.facts__row {
  display: grid;
  grid-template-columns: 100px 1fr;
  gap: 8px;
  padding: 9px 14px;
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
  color: var(--ink);
  font-weight: 500;
}
.actions {
  display: flex;
  gap: 10px;
}
.actions .auth__submit {
  flex: 1;
}
.actions .secondary {
  height: 38px;
}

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
.facts {
  margin: 0 0 20px;
  background: var(--surface);
  border-radius: var(--radius-sm);
}
.facts__row {
  grid-template-columns: 96px 1fr;
  padding: 10px 14px;
  border-bottom-color: #edf1f5;
}
.facts dd {
  font-variant-numeric: tabular-nums;
}
.actions {
  gap: 10px;
  margin-top: 6px;
}
.actions .auth__submit {
  margin-top: 0;
}
.actions .secondary {
  height: 40px;
  padding: 0 18px;
  font-size: 14px;
}</style>
