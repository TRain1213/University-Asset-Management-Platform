<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">单件设备目录</span>
      </div>
      <div class="topbar__right">
<template v-if="isUser">
          <span class="rolehint" data-test="device-selected-count">已选 {{ selected.length }} / 100 件 · 限同一实验室</span>
          <button v-if="selected.length" type="button" class="secondary" @click="selected = []">清空选择</button>
          <button class="primary" :disabled="!selected.length" data-test="device-apply" @click="applySelected">
            申请所选设备
          </button>
        </template>
        <span v-else class="rolehint" data-test="device-readonly">只读（系统管理员全量）</span>
      </div>
    </header>

    <main class="content">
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
              <div class="filters__end">
          <button type="button" v-if="canWrite" class="primary" data-test="device-create-open" @click="openCreate">登记设备</button>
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
                :checked="selected.some(item => item.id === row.id)"
                :disabled="!row.canBorrow || (selected.length > 0 && selected[0].labId !== row.labId) || (selected.length >= 100 && !selected.some(item => item.id === row.id))"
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

      <AppPagination :page="page" :total="total" :size="size" test-prefix="device" @change="reload" />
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
import { useListPage } from '../composables/useListPage'
import { shortTime } from '../utils/format'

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
    applyPage(data, target)
    // 翻页保留其他页的选择，已失效的当前页设备取消勾选。
    selected.value = selected.value.filter(item => !data.items.some(row =>
      row.id === item.id && (!row.canBorrow || row.labId !== item.labId)))
  } catch (error) {
    clearRows()
    showError(error)
  } finally {
    loading.value = false
  }
}

function togglePick(row) {
  const at = selected.value.findIndex(item => item.id === row.id)
  if (at >= 0) selected.value.splice(at, 1)
  else selected.value.push({ id: row.id, labId: row.labId })
}

function applySelected() {
  if (!selected.value.length) return
  router.push({ path: '/device-applications', query: { deviceIds: selected.value.map(item => item.id).join(','), open: 'create' } })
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
  if (!window.confirm(`确定要删除设备「${row.name || row.assetNo}」吗？此操作不可撤销。`)) return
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
</script>