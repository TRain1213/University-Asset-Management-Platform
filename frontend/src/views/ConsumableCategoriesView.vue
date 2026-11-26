<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">耗材类别管理</span>
      </div>
      <div class="topbar__right">
        <button v-if="canWrite" class="primary" data-test="cc-create-open" @click="openCreate">新增类别</button>
        <span v-else class="rolehint" data-test="cc-readonly">只读（维护仅资产管理员）</span>
      </div>
    </header>

    <main class="content">
      <p class="notice">耗材类别是耗材品目的上级，和「设备类别」是两套完全独立的表与接口——同一个编码在两边各存一份，互不影响。编码一经创建不可修改；被耗材引用的类别不能删除，只能停用。</p>

      <form class="filters" @submit.prevent="submitFilters">
        <label class="filters__field">
          <span>关键字</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="编码 / 名称" />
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
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <table class="table" data-test="cc-table">
        <thead>
          <tr>
            <th>编码</th>
            <th>名称</th>
            <th>状态</th>
            <th>备注</th>
            <th>创建时间</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="6" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!items.length">
            <td colspan="6" class="table__empty" data-test="cc-empty">没有符合条件的类别</td>
          </tr>
          <tr v-for="row in items" :key="row.id" :data-test="'cc-row-' + row.code">
            <td class="mono">{{ row.code }}</td>
            <td>{{ row.name }}</td>
            <td>
              <span class="pill" :class="row.status === 'ENABLED' ? 'pill--on' : 'pill--off'">
                {{ row.status === 'ENABLED' ? '启用' : '停用' }}
              </span>
            </td>
            <td>{{ row.remark || '—' }}</td>
            <td class="mono">{{ shortTime(row.createdAt) }}</td>
            <td class="table__actions">
              <template v-if="canWrite">
                <button class="link" data-test="cc-edit" @click="openEdit(row)">编辑</button>
                <button class="link" data-test="cc-toggle" @click="toggleStatus(row)">
                  {{ row.status === 'ENABLED' ? '停用' : '启用' }}
                </button>
                <button class="link link--danger" data-test="cc-delete" @click="remove(row)">删除</button>
              </template>
              <span v-else class="mono">—</span>
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="cc-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="cc-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="cc-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <form class="dialog" @submit.prevent="submitDialog">
        <h2 class="dialog__title">{{ dialog === 'create' ? '新增类别' : '编辑类别' }}</h2>

        <label v-if="dialog === 'create'" class="field">
          <span>编码（字母数字下划线连字符，创建后不可改）</span>
          <input v-model.trim="form.code" data-test="dlg-code" />
        </label>
        <p v-else class="dialog__hint">编码 {{ editingCode }} 不可修改。</p>

        <label class="field"><span>名称</span><input v-model.trim="form.name" data-test="dlg-name" /></label>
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
import { computed, onMounted, reactive, ref } from 'vue'
import {
  createConsumableCategory,
  listConsumableCategories,
  removeConsumableCategory,
  setConsumableCategoryStatus,
  updateConsumableCategory,
} from '../api/catalog'
import { session } from '../stores/session'

const items = ref([])
const total = ref(0)
const totalPages = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const actionText = ref('')

const filters = reactive({ q: '', status: '' })

const dialog = ref(null)
const dialogError = ref('')
const dialogCode = ref('')
const submitting = ref(false)
const editingId = ref(null)
const editingCode = ref('')
const form = reactive({ code: '', name: '', remark: '' })

const canWrite = computed(() => session.user && session.user.role === 'ASSET_ADMIN')

onMounted(() => reload(1))

async function reload(target) {
  loading.value = true
  errorText.value = ''
  try {
    const { data } = await listConsumableCategories({ ...filters, page: target, size })
    items.value = data.items
    total.value = data.total
    totalPages.value = data.totalPages
    page.value = data.page
  } catch (error) {
    items.value = []
    total.value = 0
    totalPages.value = 0
    showError(error)
  } finally {
    loading.value = false
  }
}

function submitFilters() {
  actionText.value = ''
  errorText.value = ''
  reload(1)
}

function resetFilters() {
  filters.q = ''
  filters.status = ''
  reload(1)
}

function showError(error) {
  errorText.value = error.message || '请求失败'
  errorCode.value = error.code || ''
  requestId.value = error.requestId || ''
}

function openCreate() {
  dialog.value = 'create'
  Object.assign(form, { code: '', name: '', remark: '' })
  dialogError.value = ''
  dialogCode.value = ''
}

function openEdit(row) {
  dialog.value = 'edit'
  editingId.value = row.id
  editingCode.value = row.code
  Object.assign(form, { code: row.code, name: row.name, remark: row.remark || '' })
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
      if (form.remark) payload.remark = form.remark
      const { data } = await createConsumableCategory(payload, csrf)
      actionText.value = '已新增类别 ' + data.code + '（' + data.name + '）'
    } else {
      const payload = { name: form.name }
      if (form.remark) payload.remark = form.remark
      const { data } = await updateConsumableCategory(editingId.value, payload, csrf)
      actionText.value = '已保存类别 ' + data.code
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
    const { data } = await setConsumableCategoryStatus(row.id, target, session.csrfToken)
    actionText.value = data.code + ' 已' + (data.status === 'ENABLED' ? '启用' : '停用')
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}

async function remove(row) {
  errorText.value = ''
  actionText.value = ''
  try {
    await removeConsumableCategory(row.id, session.csrfToken)
    actionText.value = '已删除类别 ' + row.code
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}

function shortTime(value) {
  return typeof value === 'string' ? value.replace('T', ' ').slice(0, 19) : ''
}
</script>

<style scoped>
.frame { display: flex; flex-direction: column; min-height: 100vh; background: #fff; }
.topbar { display: flex; align-items: center; justify-content: space-between; height: 56px; flex: 0 0 56px; padding: 0 20px; border-bottom: 1px solid var(--line); }
.topbar__left { display: flex; align-items: center; gap: 14px; }
.back { font-size: 12px; color: var(--muted); text-decoration: none; }
.topbar__title { font-size: 15px; font-weight: 600; color: #1d2129; }
.rolehint { font-size: 12px; color: var(--muted); }
.content { padding: 20px; display: grid; gap: 14px; align-content: start; }
.notice { margin: 0; padding: 10px 12px; border: 1px solid var(--line); background: var(--tint); color: var(--muted); font-size: 12px; line-height: 1.7; border-radius: var(--radius); }
.filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-end; }
.filters__field { display: grid; gap: 4px; font-size: 12px; color: var(--muted); }
.filters__field input, .filters__field select { height: 30px; padding: 0 8px; border: 1px solid var(--line); border-radius: var(--radius); font-size: 13px; outline: none; min-width: 140px; }
.filters__actions { display: flex; gap: 8px; }
.primary { height: 30px; padding: 0 14px; border: 1px solid var(--accent); border-radius: var(--radius); background: var(--accent); color: #fff; font-size: 13px; cursor: pointer; }
.primary:disabled { opacity: .6; cursor: default; }
.secondary { height: 30px; padding: 0 14px; border: 1px solid var(--line); border-radius: var(--radius); background: #fff; color: #444; font-size: 13px; cursor: pointer; }
.secondary:disabled { opacity: .5; cursor: default; }
.banner { margin: 0; padding: 8px 10px; font-size: 12px; line-height: 1.6; border-radius: var(--radius); }
.banner--error { border: 1px solid #f0c9c9; background: #fdf3f3; color: #b23b3b; }
.banner--ok { border: 1px solid #cfe6cf; background: #f4fbf4; color: #2f6b3a; }
.banner__rid { display: block; color: var(--muted); }
.table { width: 100%; border-collapse: collapse; font-size: 13px; }
.table th { text-align: left; font-weight: 600; color: var(--muted); font-size: 12px; padding: 8px 10px; border-bottom: 1px solid var(--line); background: var(--tint); }
.table td { padding: 9px 10px; border-bottom: 1px solid var(--line); color: #1d2129; }
.table__empty { text-align: center; color: var(--muted); padding: 24px 0; }
.table__actions { text-align: right; white-space: nowrap; }
.mono { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: 12px; color: var(--muted); }
.pill { display: inline-block; padding: 1px 8px; border-radius: 10px; font-size: 12px; }
.pill--on { background: #eef7ee; color: #2f6b3a; }
.pill--off { background: #f4f4f5; color: #6b7280; }
.link { background: none; border: none; padding: 0 6px; font-size: 12px; color: var(--accent); cursor: pointer; }
.link--danger { color: #b23b3b; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 26, .38); display: grid; place-items: center; padding: 20px; }
.dialog { width: 100%; max-width: 440px; background: #fff; border-radius: var(--radius); padding: 22px; display: grid; gap: 12px; }
.dialog__title { margin: 0 0 4px; font-size: 17px; font-weight: 600; color: #1d2129; }
.dialog__hint { margin: 0; font-size: 12px; color: var(--muted); line-height: 1.6; }
.dialog__actions { display: flex; gap: 10px; margin-top: 4px; }
.field { display: grid; gap: 5px; font-size: 12px; color: var(--muted); }
.field input, .field select { height: 32px; padding: 0 9px; border: 1px solid var(--line); border-radius: var(--radius); font-size: 13px; outline: none; }
.field input:focus, .field select:focus { border-color: var(--accent); }
</style>
