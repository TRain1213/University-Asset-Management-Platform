<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">设备台账</span>
        <span class="rolehint" data-test="ledger-device-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          设备编号 / 名称
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="设备编号或名称" />
        </label>
        <label class="filters__field">
          实验室
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          设备类别
          <select v-model="filters.categoryId" data-test="filter-category">
            <option value="">全部</option>
            <option v-for="category in categoryOptions" :key="category.id" :value="String(category.id)">
              {{ category.name }}
            </option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">查询</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
          <button class="secondary" type="button" :disabled="!items.length" data-test="export-excel" @click="exportExcel">导出本页 CSV</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <table class="table" data-test="ledger-device-table">
        <thead>
          <tr>
            <th>设备编号</th>
            <th>设备名称</th>
            <th>实验室</th>
            <th>设备类别</th>
            <th>保管位置</th>
            <th>当前状态</th>
            <th>责任人</th>
            <th>台账备注</th>
            <th>维护时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id" :data-test="'ledger-device-row-' + row.device.assetNo">
            <td class="mono">{{ row.device.assetNo }}</td>
            <td>{{ row.device.name }}</td>
            <td>{{ row.device.labName }}</td>
            <td>{{ row.device.categoryName }}</td>
            <td data-test="ledger-device-location">
              {{ row.device.storageLocation || '未维护' }}
            </td>
            <td>
              <span class="pill" :class="statusClass(row.device.displayStatus)" data-test="ledger-device-status">
                {{ statusLabel(row.device.displayStatus) }}
              </span>
            </td>
            <td data-test="ledger-device-keeper">{{ row.keeper ? row.keeper.name : '未维护' }}</td>
            <td class="clamp" data-test="ledger-device-remark">{{ row.remark || '未维护' }}</td>
            <td class="mono">{{ timeText(row.updatedAt) }}</td>
            <td class="table__actions">
              <button v-if="isAssetAdmin" class="link" data-test="ledger-device-maintain" @click="openForm(row)">
                维护责任人与备注
              </button>
              <router-link class="link" :to="'/devices?id=' + row.deviceId" data-test="ledger-device-open">
                设备资料
              </router-link>
            </td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="10" class="table__empty" data-test="ledger-device-empty">
              暂无设备台账或筛选无结果；台账随设备登记自动创建，未填责任人时显示「未维护」
            </td>
          </tr>
        </tbody>
      </table>

      <AppPagination :page="page" :total="total" test-prefix="ledger-device" @change="reload" />
    </div>

    <div v-if="dialog" class="mask">
      <form class="dialog" @submit.prevent="submitForm">
        <h3 class="dialog__title">维护设备台账</h3>
        <p class="dialog__hint">只修改责任人、备注；不改位置、状态或借用关联。</p>
        <dl class="detail">
          <div><dt>设备编号</dt><dd class="mono">{{ form.assetNo }}</dd></div>
          <div><dt>设备名称</dt><dd>{{ form.deviceName }}</dd></div>
        </dl>
        <label class="field">
          责任人（可不指定）
          <select v-model="form.keeperId" data-test="ledger-keeper">
            <option value="">不指定</option>
            <option v-for="user in keeperOptions" :key="user.id" :value="String(user.id)">
              {{ user.name }}
            </option>
          </select>
        </label>
        <label class="field">
          台账备注（可空，最多 500 字）
          <textarea v-model="form.note" rows="3" maxlength="500" data-test="ledger-note"></textarea>
        </label>
        <p v-if="formError" class="banner banner--error" data-test="ledger-form-error">
          {{ formError }}<span v-if="formCode"> · {{ formCode }}</span>
        </p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="ledger-cancel" @click="dialog = false">取消</button>
          <button class="primary" type="submit" data-test="ledger-submit" :disabled="saving">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { listLedgerEntries, updateLedgerEntry } from '../api/ledger'
import { listLabOptions } from '../api/labs'
import { listUserOptions } from '../api/users'
import { listDeviceCategoryOptions } from '../api/catalog'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { formatDateTime as timeText } from '../utils/format'
import { exportToExcelCsv } from '../utils/exportCsv'

function exportExcel() {
  exportToExcelCsv(
    '设备台账',
    ['设备编号', '设备名称', '实验室', '设备类别', '保管位置', '当前状态', '责任人', '台账备注', '维护时间'],
    items.value.map((row) => [
      row.device?.assetNo || '',
      row.device?.name || '',
      row.device?.labName || '',
      row.device?.categoryName || '',
      row.device?.storageLocation || '',
      row.device?.displayStatus || '',
      row.keeper?.name || '',
      row.remark || '',
      row.updatedAt ? timeText(row.updatedAt) : '',
    ]),
  )
}

const route = useRoute()
const {
  items,
  total,
  page,
  totalPages,
  size,
  errorText,
  errorCode,
  requestId,
  actionText,
  clearMessages,
  applyPage,
} = useListPage(20)
const filters = reactive({ q: '', labId: '', categoryId: '' })
const labOptions = ref([])
const categoryOptions = ref([])
const keeperOptions = ref([])
const dialog = ref(false)
const form = reactive({ id: null, assetNo: '', deviceName: '', keeperId: '', note: '' })
const formError = ref('')
const formCode = ref('')
const saving = ref(false)

const isAssetAdmin = computed(() => session.user && session.user.role === 'ASSET_ADMIN')
const isSystemAdmin = computed(() => false)
const roleHint = computed(() =>
  isAssetAdmin.value ? '可维护全校实验室台账' : isSystemAdmin.value ? '系统管理员：全量只读' : '使用人员无台账权限',
)

const STATUS_LABELS = {
  AVAILABLE: '可借',
  REPAIRING: '维修中',
  BORROWED: '借用中',
  BORROWED_REPAIRING: '借用中·维修受限',
  RETURN_PENDING: '待确认归还',
  RETURN_PENDING_REPAIRING: '待确认归还·维修受限',
}

function statusLabel(value) {
  return STATUS_LABELS[value] || value
}

function statusClass(value) {
  if (!value) return ''
  if (value === 'AVAILABLE') return 'pill--ok'
  if (value === 'REPAIRING' || value.endsWith('_REPAIRING')) return 'pill--warn'
  return ''
}

async function reload(next = page.value) {
  clearMessages(true)
  try {
    const { data } = await listLedgerEntries({
      page: next,
      size,
      q: filters.q,
      labId: filters.labId,
      assetType: 'DEVICE',
      categoryId: filters.categoryId,
    })
    applyPage(data, next)
  } catch (error) {
    errorText.value = error.message
    errorCode.value = error.code
    requestId.value = error.requestId
  }
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  filters.categoryId = ''
  reload(1)
}

async function openForm(row) {
  form.id = row.id
  form.assetNo = row.device.assetNo
  form.deviceName = row.device.name
  form.keeperId = row.keeper ? String(row.keeper.userId) : ''
  form.note = row.remark || ''
  formError.value = ''
  formCode.value = ''
  dialog.value = true
  if (!keeperOptions.value.length) {
    try {
      const { data } = await listUserOptions({ labId: row.labId })
      keeperOptions.value = data.items || []
    } catch (error) {
      formError.value = '责任人候选加载失败：' + error.message
      formCode.value = error.code
    }
  }
}

async function submitForm() {
  saving.value = true
  formError.value = ''
  formCode.value = ''
  try {
    await updateLedgerEntry(
      form.id,
      { keeperId: form.keeperId || null, remark: form.note.trim() || null },
      session.csrfToken,
    )
    dialog.value = false
    await reload(page.value)
    actionText.value = '已保存台账：责任人 ' + (form.keeperId ? keeperOptions.value.find((u) => String(u.id) === form.keeperId)?.name || '已指定' : '不指定') +
      '，备注 ' + (form.note.trim() ? '已填写' : '已清空')
  } catch (error) {
    formError.value = error.message
    formCode.value = error.code
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  if (route.query.q) filters.q = String(route.query.q)
  try {
    const [labs, categories] = await Promise.all([listLabOptions(), listDeviceCategoryOptions()])
    labOptions.value = labs.data.items || []
    categoryOptions.value = categories.data.items || []
  } catch {
    // 下拉加载失败不影响列表本身，错误由列表请求统一提示
  }
  await reload(1)
})
</script>