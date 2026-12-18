<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">实验室管理</span>
      </div>
      <div class="topbar__right">
<span v-if="!canWrite" class="rolehint" data-test="lab-readonly">只读（资产管理员仅本人实验室）</span>
      </div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="submitFilters">
        <label class="filters__field">
          <span>关键字</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="编码 / 名称 / 位置" />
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
          <button type="button" v-if="canWrite" class="primary" data-test="lab-create-open" @click="openCreate">新增实验室</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <div class="table-scroll" tabindex="0">
      <table class="table" data-test="lab-table">
        <thead>
          <tr>
            <th>编码</th>
            <th>名称</th>
            <th>位置</th>
            <th>责任人</th>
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
            <td colspan="7" class="table__empty" data-test="lab-empty">没有符合条件的实验室</td>
          </tr>
          <tr v-for="row in items" :key="row.id" :data-test="'lab-row-' + row.code">
            <td class="mono">{{ row.code }}</td>
            <td>{{ row.name }}</td>
            <td>{{ row.location || '—' }}</td>
            <td>{{ responsibleName(row.responsibleUserId) }}</td>
            <td>
              <span class="pill" :class="row.status === 'ENABLED' ? 'pill--on' : 'pill--off'">
                {{ row.status === 'ENABLED' ? '启用' : '停用' }}
              </span>
            </td>
            <td class="mono">{{ shortTime(row.createdAt) }}</td>
            <td class="table__actions">
              <template v-if="canWrite">
                <button class="link" data-test="lab-edit" @click="openEdit(row)">编辑</button>
                <button class="link" data-test="lab-toggle" @click="toggleStatus(row)">
                  {{ row.status === 'ENABLED' ? '停用' : '启用' }}
                </button>
                <button class="link link--danger" data-test="lab-delete" @click="remove(row)">删除</button>
              </template>
              <span v-else class="mono">—</span>
            </td>
          </tr>
        </tbody>
      </table>
      </div>

      <AppPagination :page="page" :total="total" :size="size" test-prefix="lab" @change="reload" />
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <form class="dialog" @submit.prevent="submitDialog">
        <h2 class="dialog__title">{{ dialog === 'create' ? '新增实验室' : '编辑实验室' }}</h2>

        <label v-if="dialog === 'create'" class="field">
          <span>编码（字母数字下划线连字符，创建后不可改）</span>
          <input v-model.trim="form.code" data-test="dlg-code" />
        </label>
        <p v-else class="dialog__hint">编码 {{ editingCode }} 不可修改。</p>

        <label class="field"><span>名称</span><input v-model.trim="form.name" data-test="dlg-name" /></label>
        <label class="field"><span>位置（可空）</span><input v-model.trim="form.location" data-test="dlg-location" /></label>
        <label class="field">
          <span>责任人（可空）</span>
          <select v-model="form.responsibleUserId" data-test="dlg-responsible">
            <option value="">未指定</option>
            <option v-for="user in userOptions" :key="user.id" :value="user.id">{{ user.name }}（{{ user.username }}）</option>
          </select>
        </label>
        <label class="field"><span>备注（可空）</span><input v-model.trim="form.remark" data-test="dlg-remark" /></label>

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
import { errorTextOf } from '../api/errors'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createLab, listLabs, removeLab, setLabStatus, updateLab } from '../api/labs'
import { listUserOptions } from '../api/users'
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
const userOptions = ref([])

const filters = reactive({ q: '', status: '' })

const dialog = ref(null)
const dialogError = ref('')
const dialogCode = ref('')
const submitting = ref(false)
const editingId = ref(null)
const editingCode = ref('')
const form = reactive({ code: '', name: '', location: '', responsibleUserId: '', remark: '' })

const route = useRoute()
const router = useRouter()
const canWrite = computed(() => session.user && session.user.role === 'SYSTEM_ADMIN')

watch(
  () => route.query.create,
  (flag) => {
    if (flag && canWrite.value) {
      openCreate()
      const { create: _omit, ...rest } = route.query
      router.replace({ query: rest })
    }
  },
  { immediate: true },
)

onMounted(async () => {
  reload(1)
  await loadUserOptions()
})

async function loadUserOptions() {
  if (!canWrite.value) return
  try {
    const { data } = await listUserOptions({ page: 1, size: 100 })
    userOptions.value = data.items
  } catch (error) {
    userOptions.value = []
  }
}

function responsibleName(id) {
  if (!id) return '—'
  const hit = userOptions.value.find((user) => String(user.id) === String(id))
  return hit ? hit.name : '#' + id
}

async function submitFilters() {
  actionText.value = ''
  errorText.value = ''
  reload(1)
}

async function reload(target) {
  loading.value = true
  errorText.value = ''
  try {
    const { data } = await listLabs({ ...filters, page: target, size })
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
  filters.status = ''
  reload(1)
}

function openCreate() {
  dialog.value = 'create'
  Object.assign(form, { code: '', name: '', location: '', responsibleUserId: '', remark: '' })
  dialogError.value = ''
  dialogCode.value = ''
}

function openEdit(row) {
  dialog.value = 'edit'
  editingId.value = row.id
  editingCode.value = row.code
  Object.assign(form, {
    code: row.code,
    name: row.name,
    location: row.location || '',
    responsibleUserId: row.responsibleUserId || '',
    remark: row.remark || '',
  })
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
      const payload = { code: form.code, name: form.name }
      if (form.location) payload.location = form.location
      if (form.remark) payload.remark = form.remark
      if (form.responsibleUserId) payload.responsibleUserId = form.responsibleUserId
      const { data } = await createLab(payload, csrf)
      actionText.value = '已新增实验室 ' + data.code + '（' + data.name + '）'
    } else {
      const payload = { name: form.name }
      if (form.location) payload.location = form.location
      if (form.remark) payload.remark = form.remark
      if (form.responsibleUserId) payload.responsibleUserId = form.responsibleUserId
      const { data } = await updateLab(editingId.value, payload, csrf)
      actionText.value = '已保存实验室 ' + data.code
    }
    dialog.value = null
    await reload(page.value)
  } catch (error) {
    dialogError.value = errorTextOf(error)
    dialogCode.value = ''
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(row) {
  const target = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  errorText.value = ''
  actionText.value = ''
  try {
    const { data } = await setLabStatus(row.id, target, session.csrfToken)
    actionText.value = data.code + ' 已' + (data.status === 'ENABLED' ? '启用' : '停用')
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}

async function remove(row) {
  if (!window.confirm(`确定要删除实验室「${row.name || row.code}」吗？此操作不可撤销。`)) return
  errorText.value = ''
  actionText.value = ''
  try {
    await removeLab(row.id, session.csrfToken)
    actionText.value = '已删除实验室 ' + row.code
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}
</script>
