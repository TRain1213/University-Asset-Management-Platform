<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">人员管理</span>
      </div>
      <div class="topbar__right">
</div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="submitFilters">
        <label class="filters__field">
          <span>关键字</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="登录名或姓名" />
        </label>
        <label class="filters__field">
          <span>角色</span>
          <select v-model="filters.role" data-test="filter-role">
            <option value="">全部</option>
            <option value="USER">使用人员</option>
            <option value="ASSET_ADMIN">资产管理员</option>
            <option value="SYSTEM_ADMIN">系统管理员</option>
          </select>
        </label>
        <label class="filters__field">
          <span>状态</span>
          <select v-model="filters.status" data-test="filter-status">
            <option value="">全部</option>
            <option value="ENABLED">启用</option>
            <option value="DISABLED">停用</option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">查询</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
        </div>
              <div class="filters__end">
          <button type="button" class="primary" data-test="user-create-open" @click="openCreate">新增人员</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <table class="table" data-test="user-table">
        <thead>
          <tr>
            <th>登录名</th>
            <th>姓名</th>
            <th>角色</th>
            <th>实验室</th>
            <th>状态</th>
            <th>创建时间</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="7" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!items.length">
            <td colspan="7" class="table__empty" data-test="table-empty">没有符合条件的人员</td>
          </tr>
          <tr v-for="row in items" v-else :key="row.id" :data-test="'user-row-' + row.username">
            <td>{{ row.username }}</td>
            <td>{{ row.name }}</td>
            <td>{{ roleLabel(row.role) }}</td>
            <td>{{ row.labId ? labName(row.labId) : '—' }}</td>
            <td>
              <span :class="['pill', row.status === 'ENABLED' ? 'pill--on' : 'pill--off']">
                {{ row.status === 'ENABLED' ? '启用' : '停用' }}
              </span>
            </td>
            <td class="mono">{{ shortTime(row.createdAt) }}</td>
            <td class="table__actions">
              <button class="link" @click="openEdit(row)">编辑</button>
              <button class="link" @click="openAssign(row)">分配</button>
              <button class="link" @click="toggleStatus(row)">
                {{ row.status === 'ENABLED' ? '停用' : '启用' }}
              </button>
              <button class="link" @click="openReset(row)">重置口令</button>
              <button class="link link--danger" @click="remove(row)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager" v-if="total > 0">
        <span class="pager__info" data-test="pager-info">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <form class="dialog" @submit.prevent="submitDialog">
        <h2 class="dialog__title">{{ dialogTitle }}</h2>

        <template v-if="dialog === 'create'">
          <label class="field"><span>登录名</span><input v-model.trim="form.username" data-test="dlg-username" /></label>
          <label class="field"><span>初始口令（6—32 位）</span><input v-model="form.password" type="password" data-test="dlg-password" /></label>
          <label class="field"><span>姓名</span><input v-model.trim="form.name" data-test="dlg-name" /></label>
          <label class="field">
            <span>角色</span>
            <select v-model="form.role" data-test="dlg-role">
              <option value="USER">使用人员</option>
              <option value="ASSET_ADMIN">资产管理员</option>
              <option value="SYSTEM_ADMIN">系统管理员</option>
            </select>
          </label>
          <label class="field" v-if="form.role !== 'SYSTEM_ADMIN'">
            <span>实验室{{ form.role === 'ASSET_ADMIN' ? '（必填）' : '（不指定则不限）' }}</span>
            <select v-model="form.labId" data-test="dlg-lab">
              <option value="">（不指定）</option>
              <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
            </select>
          </label>
          <label class="field"><span>联系方式（可空）</span><input v-model.trim="form.contact" data-test="dlg-contact" /></label>
        </template>

        <template v-else-if="dialog === 'edit'">
          <p class="dialog__hint">登录名与角色不可在此修改；角色与实验室请用「分配」。</p>
          <label class="field"><span>姓名</span><input v-model.trim="form.name" data-test="dlg-name" /></label>
          <label class="field"><span>联系方式（留空即清空）</span><input v-model.trim="form.contact" data-test="dlg-contact" /></label>
        </template>

        <template v-else-if="dialog === 'assign'">
          <label class="field">
            <span>角色</span>
            <select v-model="form.role" data-test="dlg-role">
              <option value="USER">使用人员</option>
              <option value="ASSET_ADMIN">资产管理员</option>
              <option value="SYSTEM_ADMIN">系统管理员</option>
            </select>
          </label>
          <label class="field" v-if="form.role !== 'SYSTEM_ADMIN'">
            <span>实验室{{ form.role === 'ASSET_ADMIN' ? '（必填）' : '（不指定则不限）' }}</span>
            <select v-model="form.labId" data-test="dlg-lab">
              <option value="">（不指定）</option>
              <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
            </select>
          </label>
          <p class="dialog__hint">保存后该账号的全部旧会话会被撤销。</p>
        </template>

        <template v-else-if="dialog === 'reset'">
          <p class="dialog__hint">为该账号设置新口令，保存后其全部会话立即失效。</p>
          <label class="field"><span>新口令（6—32 位）</span><input v-model="form.password" type="password" data-test="dlg-password" /></label>
        </template>

        <p v-if="dialogError" class="banner banner--error" data-test="dlg-error">
          {{ dialogError }}<span v-if="dialogCode"> · {{ dialogCode }}</span>
        </p>

        <div class="dialog__actions">
          <button class="primary" type="submit" :disabled="submitting" data-test="dlg-submit">
            {{ submitting ? '提交中…' : '保存' }}
          </button>
          <button class="secondary" type="button" @click="dialog = null">取消</button>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { roleLabel } from '../api/auth'
import { assignUser, createUser, listUsers, removeUser, resetUserPassword, setUserStatus, updateUser } from '../api/users'
import { listLabOptions } from '../api/labs'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { shortTime } from '../utils/format'

const {
  items,
  total,
  totalPages,
  page,
  size,
  loading,
  errorText,
  errorCode,
  requestId,
  actionText,
  fail: showError,
  applyPage,
  clearRows,
} = useListPage(10)

const filters = reactive({ q: '', role: '', status: '' })

const dialog = ref(null)
const dialogError = ref('')
const dialogCode = ref('')
const submitting = ref(false)
const editingId = ref(null)
const form = reactive({ username: '', password: '', name: '', role: 'USER', labId: '', contact: '' })

const dialogTitle = computed(() => ({
  create: '新增人员',
  edit: '编辑资料',
  assign: '分配角色与实验室',
  reset: '重置口令',
}[dialog.value] || ''))

const labOptions = ref([])

function labName(id) {
  const hit = labOptions.value.find((lab) => String(lab.id) === String(id))
  return hit ? hit.name : '实验室 #' + id
}

async function loadLabs() {
  try {
    const { data } = await listLabOptions()
    labOptions.value = (data && data.items) || []
  } catch (error) {
    labOptions.value = []
  }
}

onMounted(() => {
  loadLabs()
  reload(1)
})

async function submitFilters() {
  // 只有用户主动改筛选时才清掉上一次的操作提示，避免刚做完动作就被刷没
  actionText.value = ''
  errorText.value = ''
  reload(1)
}

async function reload(target) {
  loading.value = true
  errorText.value = ''
  try {
    const { data } = await listUsers({ ...filters, page: target, size })
    applyPage(data, target)
  } catch (error) {
    clearRows()
    showError(error)
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.q = ''
  filters.role = ''
  filters.status = ''
  reload(1)
}

function openCreate() {
  dialog.value = 'create'
  Object.assign(form, { username: '', password: '', name: '', role: 'USER', labId: '', contact: '' })
  dialogError.value = ''
  dialogCode.value = ''
}

function openEdit(row) {
  dialog.value = 'edit'
  editingId.value = row.id
  Object.assign(form, { name: row.name, contact: row.contact || '' })
  dialogError.value = ''
  dialogCode.value = ''
}

function openAssign(row) {
  dialog.value = 'assign'
  editingId.value = row.id
  Object.assign(form, { role: row.role, labId: row.labId || '' })
  dialogError.value = ''
  dialogCode.value = ''
}

function openReset(row) {
  dialog.value = 'reset'
  editingId.value = row.id
  form.password = ''
  dialogError.value = ''
  dialogCode.value = ''
}

async function submitDialog() {
  submitting.value = true
  dialogError.value = ''
  dialogCode.value = ''
  try {
    const csrf = session.csrfToken
    if (dialog.value === 'create') {
      const payload = { username: form.username, password: form.password, name: form.name, role: form.role }
      if (form.role !== 'SYSTEM_ADMIN' && form.labId) payload.labId = form.labId
      if (form.contact) payload.contact = form.contact
      const { data } = await createUser(payload, csrf)
      actionText.value = '已新增 ' + data.username + '（角色 ' + roleLabel(data.role) + '）'
    } else if (dialog.value === 'edit') {
      const payload = { name: form.name }
      if (form.contact) payload.contact = form.contact
      const { data } = await updateUser(editingId.value, payload, csrf)
      actionText.value = '已保存 ' + data.username + ' 的资料'
    } else if (dialog.value === 'assign') {
      const payload = { role: form.role }
      if (form.role !== 'SYSTEM_ADMIN' && form.labId) payload.labId = form.labId
      const { data } = await assignUser(editingId.value, payload, csrf)
      actionText.value = '已把 ' + data.username + ' 分配为 ' + roleLabel(data.role) + '，旧会话已撤销'
    } else if (dialog.value === 'reset') {
      await resetUserPassword(editingId.value, form.password, csrf)
      actionText.value = '口令已重置，该账号的全部会话已失效'
    }
    dialog.value = null
    await reload(page.value)
  } catch (error) {
    dialogError.value = error.message || '提交失败'
    dialogCode.value = error.code || ''
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(row) {
  const target = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  errorText.value = ''
  actionText.value = ''
  try {
    const { data } = await setUserStatus(row.id, target, session.csrfToken)
    actionText.value = data.username + ' 已' + (data.status === 'ENABLED' ? '启用' : '停用')
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}

async function remove(row) {
  if (!window.confirm(`确定要删除人员「${row.name || row.username}」吗？此操作不可撤销。`)) return
  errorText.value = ''
  actionText.value = ''
  try {
    await removeUser(row.id, session.csrfToken)
    actionText.value = '已删除 ' + row.username
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}
</script>
