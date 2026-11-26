<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">设备台账（P24）</span>
        <span class="rolehint" data-test="ledger-device-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <p class="notice">
        台账行是设备登记时<strong>同事务自动创建</strong>的，这一页不新增也不删除。只能改<strong>责任人</strong>与
        <strong>台账备注</strong>；保管位置与当前状态是设备主数据的只读引用，改它们请去设备资料。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          设备编号 / 名称
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="S37C-D1 或 示波器" />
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

      <div class="pager">
        <span data-test="ledger-device-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="ledger-device-prev" @click="reload(page - 1)">
            上一页
          </button>
          <button class="secondary" :disabled="page >= totalPages" data-test="ledger-device-next" @click="reload(page + 1)">
            下一页
          </button>
        </div>
      </div>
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

const route = useRoute()
const items = ref([])
const total = ref(0)
const page = ref(1)
const totalPages = ref(0)
const size = 20
const filters = reactive({ q: '', labId: '', categoryId: '' })
const labOptions = ref([])
const categoryOptions = ref([])
const keeperOptions = ref([])
const dialog = ref(false)
const form = reactive({ id: null, assetNo: '', deviceName: '', keeperId: '', note: '' })
const formError = ref('')
const formCode = ref('')
const saving = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const actionText = ref('')

const isAssetAdmin = computed(() => session.user && session.user.role === 'ASSET_ADMIN')
const isSystemAdmin = computed(() => session.user && session.user.role === 'SYSTEM_ADMIN')
const roleHint = computed(() =>
  isAssetAdmin.value ? '资产管理员：本实验室可维护' : isSystemAdmin.value ? '系统管理员：全量只读' : '使用人员无台账权限',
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

function timeText(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

function clearMessages() {
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  actionText.value = ''
}

async function reload(next = page.value) {
  clearMessages()
  try {
    const { data } = await listLedgerEntries({
      page: next,
      size,
      q: filters.q,
      labId: filters.labId,
      assetType: 'DEVICE',
      categoryId: filters.categoryId,
    })
    items.value = data.items
    total.value = data.total
    page.value = data.page
    totalPages.value = data.totalPages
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

<style scoped>
.frame { min-height: 100vh; background: #fff; color: #23262d; }
.topbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 14px 28px; border-bottom: 1px solid var(--line, #e8ebf0); }
.topbar__left { display: flex; align-items: center; gap: 14px; }
.topbar__title { font-size: 16px; font-weight: 600; }
.back { color: var(--muted, #606978); font-size: 13px; text-decoration: none; }
.rolehint { color: var(--muted, #606978); font-size: 12px; }
.content { padding: 20px 28px 40px; display: grid; gap: 14px; }
.notice { margin: 0; padding: 10px 12px; background: var(--tint, #f0f0f2); border-radius: var(--radius, 2px); font-size: 13px; line-height: 1.6; }
.filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-end; }
.filters__field { display: grid; gap: 4px; font-size: 12px; color: var(--muted, #606978); }
.filters__field input, .filters__field select { min-width: 160px; padding: 6px 8px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; background: #fff; }
.filters__actions { display: flex; gap: 8px; }
.primary { padding: 7px 14px; border: 1px solid var(--accent, #353841); background: var(--accent, #353841); color: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.secondary { padding: 7px 14px; border: 1px solid var(--line, #e8ebf0); background: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.banner { margin: 0; padding: 8px 12px; border-radius: var(--radius, 2px); font-size: 13px; }
.banner--error { background: #fdf2f2; color: #a12622; }
.banner--ok { background: #f1f8f2; color: #1f6b3a; }
.banner__rid { margin-left: 8px; color: var(--muted, #606978); }
.table { width: 100%; border-collapse: collapse; font-size: 13px; }
.table th, .table td { padding: 8px 10px; border-bottom: 1px solid var(--line, #e8ebf0); text-align: left; vertical-align: middle; }
.table th { background: var(--tint, #f0f0f2); font-weight: 600; font-size: 12px; color: var(--muted, #606978); }
.table__actions { white-space: nowrap; }
.table__empty { text-align: center; color: var(--muted, #606978); padding: 24px 0; }
.clamp { max-width: 200px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.link { margin-right: 8px; padding: 0; border: 0; background: none; color: #2f5fd0; font-size: 13px; cursor: pointer; text-decoration: none; }
.pill { display: inline-block; padding: 1px 8px; border-radius: 999px; font-size: 12px; background: var(--tint, #f0f0f2); }
.pill--warn { background: #fdf6ec; color: #8a5a00; }
.pill--ok { background: #f1f8f2; color: #1f6b3a; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted, #606978); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 27, 0.32); display: flex; align-items: center; justify-content: center; padding: 24px; }
.dialog { width: 460px; max-height: 88vh; overflow: auto; background: #fff; border-radius: var(--radius, 2px); padding: 18px 20px; display: grid; gap: 12px; }
.dialog__title { margin: 0; font-size: 15px; }
.dialog__hint { margin: 0; font-size: 12px; color: var(--muted, #606978); line-height: 1.6; }
.dialog__actions { display: flex; justify-content: flex-end; gap: 8px; }
.field { display: grid; gap: 4px; font-size: 12px; color: var(--muted, #606978); }
.field input, .field select, .field textarea { padding: 7px 9px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; }
.detail { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 8px 18px; font-size: 13px; }
.detail dt { color: var(--muted, #606978); font-size: 12px; }
.detail dd { margin: 2px 0 0; }
</style>