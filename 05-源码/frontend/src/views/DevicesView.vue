<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">单件设备目录（P12）</span>
      </div>
      <div class="topbar__right">
        <button v-if="canWrite" class="primary" data-test="device-create-open" @click="openCreate">登记设备</button>
        <template v-else-if="isUser">
          <span class="rolehint" data-test="device-selected-count">已选 {{ selected.length }} 件</span>
          <button class="primary" :disabled="!selected.length" data-test="device-apply" @click="applySelected">
            申请所选设备
          </button>
        </template>
        <span v-else class="rolehint" data-test="device-readonly">只读（系统管理员全量）</span>
      </div>
    </header>

    <main class="content">
      <p class="notice">
        显示状态由「有效借用 + 未闭合报修」两条事实推导，不落库；可借另外看主数据是否有效（实验室、类别、型号都启用）。
        有申请、借还、报修或维修历史的设备，型号被冻结；无真实引用的设备才能删，删除会连同它的唯一台账一起清掉。
      </p>

      <form class="filters" @submit.prevent="submitFilters">
        <label class="filters__field">
          <span>资产编号 / 名称</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="资产编号或名称" />
        </label>
        <label class="filters__field">
          <span>实验室</span>
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="lab.id">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          <span>设备类别</span>
          <select v-model="filters.deviceCategoryId" data-test="filter-category">
            <option value="">全部</option>
            <option v-for="cat in categoryOptions" :key="cat.id" :value="cat.id">{{ cat.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          <span>显示状态</span>
          <select v-model="filters.displayStatus" data-test="filter-status">
            <option value="">全部</option>
            <option v-for="(label, key) in STATUS_LABEL" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <label class="filters__field">
          <span>保管位置</span>
          <input v-model.trim="filters.storageLocation" data-test="filter-location" placeholder="精确匹配" />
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

      <table class="table" data-test="device-table">
        <thead>
          <tr>
            <th v-if="isUser" class="table__check"></th>
            <th>资产编号</th>
            <th>名称</th>
            <th>实验室</th>
            <th>类别 / 型号</th>
            <th>保管位置</th>
            <th>显示状态</th>
            <th>可借</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td :colspan="isUser ? 9 : 8" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!items.length">
            <td :colspan="isUser ? 9 : 8" class="table__empty" data-test="device-empty">没有符合条件的设备</td>
          </tr>
          <tr v-for="row in items" :key="row.id" :data-test="'device-row-' + row.assetNo">
            <td v-if="isUser" class="table__check">
              <input
                type="checkbox"
                :checked="selected.includes(String(row.id))"
                :disabled="!row.canBorrow"
                :data-test="'device-pick-' + row.assetNo"
                @change="togglePick(row)"
              />
            </td>
            <td class="mono">{{ row.assetNo }}</td>
            <td>{{ row.name }}</td>
            <td>{{ row.labName }}</td>
            <td>{{ row.categoryName }} / {{ row.modelName }}</td>
            <td>{{ row.storageLocation || '未维护' }}</td>
            <td>
              <span class="pill" :class="statusClass(row.displayStatus)">{{ STATUS_LABEL[row.displayStatus] }}</span>
            </td>
            <td>
              <span class="pill" :class="row.canBorrow ? 'pill--on' : 'pill--off'">{{ row.canBorrow ? '可借' : '不可借' }}</span>
            </td>
            <td class="table__actions">
              <button class="link" data-test="device-detail" @click="openDetail(row)">详情</button>
              <template v-if="canWrite">
                <button class="link" data-test="device-edit" @click="openEdit(row)">编辑</button>
                <button class="link link--danger" data-test="device-delete" @click="remove(row)">删除</button>
              </template>
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="device-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="device-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="device-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <form v-if="dialog !== 'detail'" class="dialog" @submit.prevent="submitDialog">
        <h2 class="dialog__title">{{ dialog === 'create' ? '登记设备' : '编辑设备' }}</h2>

        <label v-if="dialog === 'create'" class="field">
          <span>资产编号（唯一，创建后不可改）</span>
          <input v-model.trim="form.assetNo" data-test="dlg-asset-no" />
        </label>
        <p v-else class="dialog__hint">资产编号 {{ editing && editing.assetNo }} 不可修改。</p>

        <label class="field"><span>设备名称</span><input v-model.trim="form.name" data-test="dlg-name" /></label>
        <p class="dialog__hint">实验室：{{ editing ? editing.labName : (labLabel || '由当前管理员负责的实验室决定') }}（不可改归属）</p>
        <label class="field">
          <span>设备型号（型号所属类别自动带入）</span>
          <select v-model="form.deviceModelId" data-test="dlg-model">
            <option value="">请选择</option>
            <option v-for="model in modelOptions" :key="model.id" :value="String(model.id)">
              {{ model.name }}（类别 #{{ model.deviceCategoryId }}）
            </option>
          </select>
        </label>
        <p v-if="dialog === 'edit' && modelFrozen" class="dialog__hint dialog__hint--warn" data-test="dlg-model-frozen">
          该设备已有申请/借还/报修或维修历史，型号与派生类别已冻结，只能改其余主数据。
        </p>
        <label class="field"><span>保管位置（可空，留空列表显示「未维护」）</span><input v-model.trim="form.storageLocation" data-test="dlg-location" /></label>
        <label class="field"><span>出厂序列号（可空）</span><input v-model.trim="form.serialNo" data-test="dlg-serial" /></label>
        <label class="field"><span>购置/登记时间（可空，带时区）</span><input v-model.trim="form.acquiredAt" data-test="dlg-acquired" placeholder="2026-11-25T08:00:00Z" /></label>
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

      <div v-else class="dialog dialog--wide" data-test="device-detail-panel">
        <h2 class="dialog__title">设备详情</h2>
        <dl class="kv">
          <div class="kv__row"><dt>资产编号</dt><dd class="mono">{{ detail.assetNo }}</dd></div>
          <div class="kv__row"><dt>名称</dt><dd>{{ detail.name }}</dd></div>
          <div class="kv__row"><dt>实验室</dt><dd>{{ detail.labName }}</dd></div>
          <div class="kv__row"><dt>类别 / 型号</dt><dd>{{ detail.categoryName }} / {{ detail.modelName }}</dd></div>
          <div class="kv__row"><dt>保管位置</dt><dd>{{ detail.storageLocation || '未维护' }}</dd></div>
          <div class="kv__row"><dt>出厂序列号</dt><dd>{{ detail.serialNo || '—' }}</dd></div>
          <div class="kv__row"><dt>购置/登记时间</dt><dd class="mono">{{ shortTime(detail.acquiredAt) || '—' }}</dd></div>
          <div class="kv__row"><dt>显示状态</dt><dd>{{ STATUS_LABEL[detail.displayStatus] }}（{{ detail.displayStatus ?? '—' }}）</dd></div>
          <div class="kv__row"><dt>借用状态</dt><dd>{{ detail.borrowState ?? '—' }}</dd></div>
          <div class="kv__row"><dt>维修限制</dt><dd>{{ detail.repairRestricted ? '受限（有未闭合报修）' : '无' }}</dd></div>
          <div class="kv__row"><dt>当前可借</dt><dd>{{ detail.canBorrow ? '可借' : '不可借' }}</dd></div>
          <div class="kv__row"><dt>备注</dt><dd>{{ detail.remark || '—' }}</dd></div>
          <div class="kv__row"><dt>创建 / 更新</dt><dd class="mono">{{ shortTime(detail.createdAt) }} / {{ shortTime(detail.updatedAt) }}</dd></div>
        </dl>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="detail-close" @click="dialog = null">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createDevice, getDevice, listDevices, removeDevice, updateDevice } from '../api/devices'
import { listDeviceCategoryOptions, listDeviceModelOptions } from '../api/catalog'
import { listLabOptions } from '../api/labs'
import { describeError } from '../api/errors'
import { session } from '../stores/session'

const STATUS_LABEL = {
  AVAILABLE: '可借',
  REPAIRING: '维修中',
  BORROWED: '借用中',
  BORROWED_REPAIRING: '借用中·维修受限',
  RETURN_PENDING: '待归还确认',
  RETURN_PENDING_REPAIRING: '待归还·维修受限',
}

const route = useRoute()
const router = useRouter()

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

const labOptions = ref([])
const categoryOptions = ref([])
const modelOptions = ref([])
const selected = ref([])

const filters = reactive({ q: '', labId: '', deviceCategoryId: '', displayStatus: '', storageLocation: '' })

const dialog = ref(null)
const dialogError = ref('')
const dialogCode = ref('')
const submitting = ref(false)
const editing = ref(null)
const detail = ref({})
const modelFrozen = ref(false)
const form = reactive({
  assetNo: '',
  name: '',
  deviceModelId: '',
  storageLocation: '',
  serialNo: '',
  acquiredAt: '',
  remark: '',
})

const role = computed(() => (session.user && session.user.role) || '')
const isUser = computed(() => role.value === 'USER')
const canWrite = computed(() => role.value === 'ASSET_ADMIN')
const labLabel = computed(() => {
  const labId = session.user && session.user.labId
  if (!labId) return ''
  const hit = labOptions.value.find((lab) => String(lab.id) === String(labId))
  return hit ? hit.name : '#' + labId
})

onMounted(async () => {
  if (route.query.labId) filters.labId = String(route.query.labId)
  if (route.query.displayStatus) filters.displayStatus = String(route.query.displayStatus)
  if (route.query.q) filters.q = String(route.query.q)
  if (route.query.deviceCategoryId) filters.deviceCategoryId = String(route.query.deviceCategoryId)
  await Promise.all([loadOptions(), reload(1)])
  if (route.query.id) {
    // 台账页的「设备资料」用 ?id= 直接落到该设备详情，而不是让用户再搜一遍
    try {
      const { data } = await getDevice(String(route.query.id))
      openDetail(data)
    } catch (error) {
      errorText.value = error.message
      errorCode.value = error.code
    }
  }
})

async function loadOptions() {
  const wants = []
  wants.push(listLabOptions({ page: 1, size: 100 }).then(({ data }) => { labOptions.value = data.items }).catch(() => {}))
  wants.push(listDeviceCategoryOptions({ page: 1, size: 100 }).then(({ data }) => { categoryOptions.value = data.items }).catch(() => {}))
  if (canWrite.value) {
    wants.push(listDeviceModelOptions({ page: 1, size: 100 }).then(({ data }) => { modelOptions.value = data.items }).catch(() => {}))
  }
  await Promise.all(wants)
}

function statusClass(status) {
  if (status === 'AVAILABLE') return 'pill--on'
  if (status === 'REPAIRING') return 'pill--warn'
  return 'pill--busy'
}

function submitFilters() {
  actionText.value = ''
  reload(1)
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  filters.deviceCategoryId = ''
  filters.displayStatus = ''
  filters.storageLocation = ''
  selected.value = []
  reload(1)
}

async function reload(target) {
  loading.value = true
  errorText.value = ''
  try {
    const { data } = await listDevices({
      q: filters.q,
      labId: filters.labId,
      deviceCategoryId: filters.deviceCategoryId,
      displayStatus: filters.displayStatus,
      storageLocation: filters.storageLocation,
      page: target,
      size,
    })
    items.value = data.items
    total.value = data.total
    totalPages.value = data.totalPages
    page.value = data.page
    selected.value = selected.value.filter((id) => data.items.some((row) => String(row.id) === id))
  } catch (error) {
    items.value = []
    total.value = 0
    totalPages.value = 0
    showError(error)
  } finally {
    loading.value = false
  }
}

function showError(error) {
  const info = describeError(error)
  errorText.value = info.message
  errorCode.value = info.code
  requestId.value = info.requestId
}

function togglePick(row) {
  const id = String(row.id)
  const at = selected.value.indexOf(id)
  if (at >= 0) selected.value.splice(at, 1)
  else selected.value.push(id)
}

function applySelected() {
  if (!selected.value.length) return
  router.push({ path: '/device-applications', query: { deviceIds: selected.value.join(','), open: 'create' } })
}

function openCreate() {
  dialog.value = 'create'
  editing.value = null
  modelFrozen.value = false
  Object.assign(form, { assetNo: '', name: '', deviceModelId: '', storageLocation: '', serialNo: '', acquiredAt: '', remark: '' })
  dialogError.value = ''
  dialogCode.value = ''
}

function openEdit(row) {
  dialog.value = 'edit'
  editing.value = row
  modelFrozen.value = false
  Object.assign(form, {
    assetNo: row.assetNo,
    name: row.name,
    deviceModelId: String(row.deviceModelId),
    storageLocation: row.storageLocation || '',
    serialNo: row.serialNo || '',
    acquiredAt: row.acquiredAt || '',
    remark: row.remark || '',
  })
  dialogError.value = ''
  dialogCode.value = ''
}

function openDetail(row) {
  detail.value = row
  dialog.value = 'detail'
}

async function submitDialog() {
  submitting.value = true
  dialogError.value = ''
  dialogCode.value = ''
  try {
    const csrf = session.csrfToken
    const payload = { name: form.name, deviceModelId: form.deviceModelId }
    if (form.storageLocation) payload.storageLocation = form.storageLocation
    if (form.serialNo) payload.serialNo = form.serialNo
    if (form.acquiredAt) payload.acquiredAt = form.acquiredAt
    if (form.remark) payload.remark = form.remark

    if (dialog.value === 'create') {
      payload.assetNo = form.assetNo
      const { data } = await createDevice(payload, csrf)
      actionText.value = '已登记设备 ' + data.assetNo + '，并生成唯一台账'
    } else {
      const { data } = await updateDevice(editing.value.id, payload, csrf)
      actionText.value = '已保存设备 ' + data.assetNo
    }
    dialog.value = null
    await reload(page.value)
  } catch (error) {
    const info = describeError(error)
    dialogError.value = info.message
    dialogCode.value = info.code
    if (info.code === 'IMMUTABLE_HISTORY') modelFrozen.value = true
  } finally {
    submitting.value = false
  }
}

async function remove(row) {
  errorText.value = ''
  actionText.value = ''
  try {
    await removeDevice(row.id, session.csrfToken)
    actionText.value = '已删除设备 ' + row.assetNo + '（含唯一台账）'
    await reload(page.value)
  } catch (error) {
    showError(error)
  }
}

// 服务端时间一律是 UTC（…Z）；界面按浏览器本地时区显示，避免把 UTC 当成提交时刻讲。
function shortTime(value) {
  if (typeof value !== 'string' || !value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n) => String(n).padStart(2, '0')
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate())
    + ' ' + pad(date.getHours()) + ':' + pad(date.getMinutes())
}
</script>

<style scoped>
.frame { display: flex; flex-direction: column; min-height: 100vh; background: #fff; }
.topbar { display: flex; align-items: center; justify-content: space-between; height: 56px; flex: 0 0 56px; padding: 0 20px; border-bottom: 1px solid var(--line); }
.topbar__left { display: flex; align-items: center; gap: 14px; }
.topbar__right { display: flex; align-items: center; gap: 12px; }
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
.table__check { width: 30px; text-align: center; }
.mono { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: 12px; color: var(--muted); }
.pill { display: inline-block; padding: 1px 8px; border-radius: 10px; font-size: 12px; }
.pill--on { background: #eef7ee; color: #2f6b3a; }
.pill--off { background: #f4f4f5; color: #6b7280; }
.pill--warn { background: #fdf4e7; color: #8a5a12; }
.pill--busy { background: #eef2fb; color: #33477d; }
.link { background: none; border: none; padding: 0 6px; font-size: 12px; color: var(--accent); cursor: pointer; }
.link--danger { color: #b23b3b; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 26, .38); display: grid; place-items: center; padding: 20px; }
.dialog { width: 100%; max-width: 460px; background: #fff; border-radius: var(--radius); padding: 22px; display: grid; gap: 12px; }
.dialog--wide { max-width: 620px; }
.dialog__title { margin: 0 0 4px; font-size: 17px; font-weight: 600; color: #1d2129; }
.dialog__hint { margin: 0; font-size: 12px; color: var(--muted); line-height: 1.6; }
.dialog__hint--warn { color: #8a5a12; }
.dialog__actions { display: flex; gap: 10px; margin-top: 4px; }
.field { display: grid; gap: 5px; font-size: 12px; color: var(--muted); }
.field input, .field select { height: 32px; padding: 0 9px; border: 1px solid var(--line); border-radius: var(--radius); font-size: 13px; outline: none; }
.field input:focus, .field select:focus { border-color: var(--accent); }
.kv { margin: 0; display: grid; gap: 6px; }
.kv__row { display: flex; gap: 10px; font-size: 13px; }
.kv__row dt { flex: 0 0 112px; color: var(--muted); font-size: 12px; }
.kv__row dd { flex: 1 1 auto; margin: 0; color: #1d2129; word-break: break-all; }
</style>