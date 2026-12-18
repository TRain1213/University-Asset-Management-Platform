<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">设备型号管理</span>
      </div>
      <div class="topbar__right">
<span v-if="!canWrite" class="rolehint" data-test="dm-readonly">只读（维护仅资产管理员）</span>
      </div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="submitFilters">
        <label class="filters__field">
          <span>关键字</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="编码 / 名称 / 厂商" />
        </label>
        <label class="filters__field">
          <span>设备类别</span>
          <OptionSelect v-model="filters.deviceCategoryId" data-test="filter-category" :options="categoryOptions" label="类别" placeholder="全部" />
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
          <button type="button" v-if="canWrite" class="primary" data-test="dm-create-open" @click="openCreate">新增型号</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <div class="table-scroll" tabindex="0">
      <table class="table" data-test="dm-table">
        <thead>
          <tr>
            <th>编码</th>
            <th>名称</th>
            <th>设备类别</th>
            <th>厂商</th>
            <th>规格</th>
            <th>状态</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="7" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!items.length">
            <td colspan="7" class="table__empty" data-test="dm-empty">没有符合条件的型号</td>
          </tr>
          <tr v-for="row in items" :key="row.id" :data-test="'dm-row-' + row.code">
            <td class="mono">{{ row.code }}</td>
            <td>{{ row.name }}</td>
            <td>{{ categoryName(row.deviceCategoryId) }}</td>
            <td>{{ row.manufacturer || '—' }}</td>
            <td>{{ row.specification || '—' }}</td>
            <td>
              <span class="pill" :class="row.status === 'ENABLED' ? 'pill--on' : 'pill--off'">
                {{ row.status === 'ENABLED' ? '启用' : '停用' }}
              </span>
            </td>
            <td class="table__actions">
              <template v-if="canWrite">
                <button class="link" data-test="dm-edit" @click="openEdit(row)">编辑</button>
                <button class="link" data-test="dm-toggle" @click="toggleStatus(row)">
                  {{ row.status === 'ENABLED' ? '停用' : '启用' }}
                </button>
                <button class="link link--danger" data-test="dm-delete" @click="remove(row)">删除</button>
              </template>
              <span v-else class="mono">—</span>
            </td>
          </tr>
        </tbody>
      </table>
      </div>

      <AppPagination :page="page" :total="total" :size="size" test-prefix="dm" @change="reload" />
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <form class="dialog" @submit.prevent="submitDialog">
        <h2 class="dialog__title">{{ dialog === 'create' ? '新增型号' : '编辑型号' }}</h2>

        <label v-if="dialog === 'create'" class="field">
          <span>编码（字母数字下划线连字符，创建后不可改）</span>
          <input v-model.trim="form.code" data-test="dlg-code" />
        </label>
        <p v-else class="dialog__hint">编码 {{ editingCode }} 不可修改。</p>

        <label class="field">
          <span>设备类别（必选，只能选启用类别）</span>
          <OptionSelect v-model="form.deviceCategoryId" data-test="dlg-category" :options="categoryOptions" label="类别" placeholder="请选择" />
        </label>
        <label class="field"><span>名称</span><input v-model.trim="form.name" data-test="dlg-name" /></label>
        <label class="field"><span>厂商（可空）</span><input v-model.trim="form.manufacturer" data-test="dlg-manufacturer" /></label>
        <label class="field"><span>规格（可空）</span><input v-model.trim="form.specification" data-test="dlg-specification" /></label>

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
import { textError } from '../utils/formValidation'
import { errorTextOf } from '../api/errors'
import { computed, onMounted, reactive, ref } from 'vue'
import {
  createDeviceModel,
  listDeviceCategoryOptions,
  listDeviceModels,
  removeDeviceModel,
  setDeviceModelStatus,
  updateDeviceModel,
} from '../api/catalog'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'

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
const categoryOptions = ref([])

const filters = reactive({ q: '', status: '', deviceCategoryId: '' })

const dialog = ref(null)
const dialogError = ref('')
const dialogCode = ref('')
const submitting = ref(false)
const editingId = ref(null)
const editingCode = ref('')
const form = reactive({ code: '', deviceCategoryId: '', name: '', manufacturer: '', specification: '' })

const canWrite = computed(() => session.user && session.user.role === 'ASSET_ADMIN')

onMounted(async () => {
  reload(1)
  await loadCategories()
})

async function loadCategories() {
  try {
    const { data } = await listDeviceCategoryOptions()
    categoryOptions.value = data.items
  } catch (error) {
    categoryOptions.value = []
  }
}

function categoryName(id) {
  if (!id) return '—'
  const hit = categoryOptions.value.find((cat) => String(cat.id) === String(id))
  return hit ? hit.name : '#' + id
}

async function reload(target) {
  loading.value = true
  errorText.value = ''
  try {
    const { data } = await listDeviceModels({ ...filters, page: target, size })
    applyPage(data, target)
  } catch (error) {
    clearRows()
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
  filters.deviceCategoryId = ''
  reload(1)
}

function openCreate() {
  dialog.value = 'create'
  Object.assign(form, { code: '', deviceCategoryId: '', name: '', manufacturer: '', specification: '' })
  dialogError.value = ''
  dialogCode.value = ''
}

function openEdit(row) {
  dialog.value = 'edit'
  editingId.value = row.id
  editingCode.value = row.code
  Object.assign(form, {
    code: row.code,
    deviceCategoryId: row.deviceCategoryId || '',
    name: row.name,
    manufacturer: row.manufacturer || '',
    specification: row.specification || '',
  })
  dialogError.value = ''
  dialogCode.value = ''
}

async function submitDialog() {
  dialogError.value = (dialog.value === 'create' && textError(form.code, '编号', 64))
    || (dialog.value === 'create' && !/^[A-Za-z0-9_-]+$/.test(form.code) && '编号只能包含英文字母、数字、下划线和短横线')
    || textError(form.name, '名称', 128)
    || (!form.deviceCategoryId && '请选择设备类别') || ''
  if (dialogError.value || submitting.value) return
  submitting.value = true
  dialogError.value = ''
  dialogCode.value = ''
  try {
    const csrf = session.csrfToken
    const payload = { name: form.name, deviceCategoryId: form.deviceCategoryId }
    if (form.manufacturer) payload.manufacturer = form.manufacturer
    if (form.specification) payload.specification = form.specification
    if (dialog.value === 'create') {
      payload.code = form.code
      const { data } = await createDeviceModel(payload, csrf)
      actionText.value = '已新增型号 ' + data.code + '（' + data.name + '）'
    } else {
      const { data } = await updateDeviceModel(editingId.value, payload, csrf)
      actionText.value = '已保存型号 ' + data.code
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
    const { data } = await setDeviceModelStatus(row.id, target, session.csrfToken)
    actionText.value = data.code + ' 已' + (data.status === 'ENABLED' ? '启用' : '停用')
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}

async function remove(row) {
  if (!window.confirm(`确定要删除设备型号「${row.name || row.code}」吗？此操作不可撤销。`)) return
  errorText.value = ''
  actionText.value = ''
  try {
    await removeDeviceModel(row.id, session.csrfToken)
    actionText.value = '已删除型号 ' + row.code
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}
</script>
