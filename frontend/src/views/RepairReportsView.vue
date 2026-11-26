<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">设备报修单（P16）</span>
        <span class="rolehint" data-test="repair-role-hint">{{ roleHint }}</span>
      </div>
      <button v-if="isUser" class="primary" type="button" data-test="repair-create-open" @click="openCreate">新建报修</button>
    </div>

    <div class="content">
      <p class="notice">
        报修提交即限制：设备从此不可借，已借出的设备**借用关系不变**（仍归原借用人）。
        维修限制的解除只发生在 P17「登记最终维修结果」，登记前谁也解不了。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          报修单号 / 资产编号
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="RN-YYYYMMDD-NNNN 或 S31C-D1" />
        </label>
        <label class="filters__field">
          实验室
          <select v-model="filters.labId" data-test="filter-lab" :disabled="isUser">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          状态
          <select v-model="filters.status" data-test="filter-status">
            <option value="">全部</option>
            <option value="REPORTED">已报修</option>
            <option value="PROCESSING">处理中</option>
            <option value="COMPLETED">已完结</option>
          </select>
        </label>
        <label class="filters__field">
          只看未完结
          <select v-model="filters.unfinished" data-test="filter-unfinished">
            <option value="">否</option>
            <option value="1">是</option>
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

      <table class="table" data-test="repair-table">
        <thead>
          <tr>
            <th>报修单号</th>
            <th>设备</th>
            <th>实验室</th>
            <th>申报人</th>
            <th>报修时间</th>
            <th>状态</th>
            <th>维修限制</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id" :data-test="'repair-row-' + row.reportNo">
            <td class="mono">{{ row.reportNo }}</td>
            <td>{{ row.device.deviceName }}</td>
            <td>{{ row.device.labName }}</td>
            <td>{{ row.reporter ? row.reporter.name : '—' }}</td>
            <td>{{ shortTime(row.reportedAt) }}</td>
            <td><span class="pill" :class="statusClass(row.status)" data-test="repair-status">{{ STATUS_LABEL[row.status] || row.status }}</span></td>
            <td data-test="repair-restriction">{{ restrictionLabel(row) }}</td>
            <td class="table__actions">
              <button class="link" data-test="repair-detail" @click="openDetail(row)">详情</button>
              <button v-if="canStart(row)" class="link" data-test="repair-start-open" @click="openStart(row)">开始处理</button>
              <button v-if="canFinish(row)" class="link" data-test="repair-finish-open" @click="goFinish(row)">登记最终维修结果</button>
              <button v-if="row.finalRecord" class="link" data-test="repair-result" @click="goRecord(row)">查看维修结果</button>
            </td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="8" class="table__empty" data-test="repair-empty">
              暂无本人/本lab报修；列表为空不代表设备没有其他人不可读的报修
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="repair-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="repair-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="repair-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
    </div>

    <div v-if="dialog === 'create'" class="mask">
      <form class="dialog" @submit.prevent="submitCreate">
        <h3 class="dialog__title">新建报修</h3>
        <p class="dialog__hint">设备已借出时只有当前借用人能报；同设备已有未完结报修、或上次维修未修复，都会拒绝。</p>
        <label class="field">
          设备（资产编号 / 名称）
          <select v-model="form.deviceId" data-test="report-device">
            <option value="">请选择设备</option>
            <option v-for="device in deviceOptions" :key="device.id" :value="String(device.id)">
              {{ device.assetNo }} · {{ device.name }}
            </option>
          </select>
        </label>
        <label class="field">
          故障描述
          <textarea v-model.trim="form.faultDescription" rows="3" data-test="report-fault" placeholder="例如：开机无反应"></textarea>
        </label>
        <p v-if="formError" class="banner banner--error" data-test="report-error">{{ formError }}</p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="report-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="submit" :disabled="submitting" data-test="report-submit">提交报修</button>
        </div>
      </form>
    </div>

    <div v-if="dialog === 'start'" class="mask">
      <form class="dialog" @submit.prevent="submitStart">
        <h3 class="dialog__title">开始处理</h3>
        <p class="dialog__hint">报修单转为「处理中」，维修限制保持不变。</p>
        <label class="field">
          处理备注
          <textarea v-model.trim="form.remark" rows="3" data-test="process-remark" placeholder="例如：已送外修"></textarea>
        </label>
        <p v-if="formError" class="banner banner--error" data-test="process-error">{{ formError }}</p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="process-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="submit" :disabled="submitting" data-test="process-submit">确认开始</button>
        </div>
      </form>
    </div>

    <div v-if="dialog === 'detail' && pick" class="mask">
      <div class="dialog dialog--wide">
        <h3 class="dialog__title">{{ pick.reportNo }}</h3>
        <dl class="detail">
          <div><dt>设备</dt><dd>{{ pick.device.deviceName }}</dd></div>
          <div><dt>实验室</dt><dd>{{ pick.device.labName }}</dd></div>
          <div><dt>申报人</dt><dd>{{ pick.reporter ? pick.reporter.name : '—' }}</dd></div>
          <div><dt>报修时间</dt><dd class="mono">{{ pick.reportedAt }}</dd></div>
          <div><dt>状态</dt><dd>{{ STATUS_LABEL[pick.status] || pick.status }}</dd></div>
          <div><dt>维修限制</dt><dd>{{ restrictionLabel(pick) }}</dd></div>
          <div><dt>处理备注</dt><dd>{{ pick.processRemark || '—' }}</dd></div>
          <div><dt>开始处理</dt><dd class="mono">{{ pick.processingAt || '—' }}</dd></div>
          <div><dt>故障描述</dt><dd>{{ pick.faultDescription }}</dd></div>
          <div><dt>来源归还记录</dt><dd class="mono">{{ pick.sourceReturnId || '—' }}</dd></div>
        </dl>
        <div v-if="pick.finalRecord">
          <h4 class="dialog__title">最终维修结果</h4>
          <dl class="detail">
            <div><dt>结果</dt><dd>{{ RESULT_LABEL[pick.finalRecord.result] }}</dd></div>
            <div><dt>维修人</dt><dd>{{ pick.finalRecord.repairerName }}</dd></div>
            <div><dt>费用</dt><dd class="mono">{{ pick.finalRecord.cost }}</dd></div>
            <div><dt>完结时间</dt><dd class="mono">{{ pick.finalRecord.completedAt }}</dd></div>
            <div><dt>说明</dt><dd>{{ pick.finalRecord.resultDescription }}</dd></div>
            <div><dt>记录人</dt><dd>{{ pick.finalRecord.recorder ? pick.finalRecord.recorder.name : '—' }}</dd></div>
          </dl>
        </div>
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
import { ApiError } from '../api/http'
import { listDevices } from '../api/devices'
import { listLabOptions } from '../api/labs'
import { createRepairReport, listRepairReports, startRepairProcessing } from '../api/repairs'
import { session } from '../stores/session'

const STATUS_LABEL = { REPORTED: '已报修', PROCESSING: '处理中', COMPLETED: '已完结' }
const RESULT_LABEL = { REPAIRED: '已修复', UNREPAIRED: '未修复' }
const route = useRoute()
const router = useRouter()

const items = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const totalPages = ref(0)
const loading = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const actionText = ref('')
const labOptions = ref([])
const deviceOptions = ref([])

const dialog = ref(null)
const pick = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({ deviceId: '', faultDescription: '', remark: '' })
const filters = reactive({ q: '', labId: '', status: '', unfinished: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isUser = computed(() => role.value === 'USER')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const roleHint = computed(() => {
  if (isUser.value) return '只显示本人报修；新建报修在本页'
  if (isAssetAdmin.value) return '本实验室全部报修；可开始处理，完结在 P17'
  return '全部实验室只读；不能报修或处理'
})

function shortTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n) => String(n).padStart(2, '0')
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate()) +
    ' ' + pad(date.getHours()) + ':' + pad(date.getMinutes())
}

function statusClass(status) {
  if (status === 'REPORTED') return 'pill--warn'
  if (status === 'PROCESSING') return 'pill--info'
  if (status === 'COMPLETED') return 'pill--ok'
  return ''
}

function restrictionLabel(row) {
  if (row.status === 'REPORTED') return '受限（已报修）'
  if (row.status === 'PROCESSING') return '受限（处理中）'
  if (row.finalRecord && row.finalRecord.result === 'REPAIRED') return '已解除'
  if (row.finalRecord && row.finalRecord.result === 'UNREPAIRED') return '仍受限（不修复结案）'
  return '—'
}

function canStart(row) {
  return isAssetAdmin.value && row.status === 'REPORTED'
}

function canFinish(row) {
  return isAssetAdmin.value && row.status === 'PROCESSING' && !row.finalRecord
}

function clearMessages() {
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
}

function fail(error) {
  const api = error instanceof ApiError ? error : null
  errorText.value = api ? api.message : String(error)
  errorCode.value = api ? api.code : ''
  requestId.value = api ? api.requestId : ''
}

async function loadLabs() {
  if (isUser.value) return
  try {
    const result = await listLabOptions()
    labOptions.value = result.data.items || []
  } catch (error) {
    labOptions.value = []
  }
}

async function loadDevices() {
  try {
    const result = await listDevices({ page: 1, size: 50 })
    deviceOptions.value = result.data.items || []
  } catch (error) {
    deviceOptions.value = []
  }
}

async function reload(nextPage) {
  loading.value = true
  clearMessages()
  actionText.value = ''
  const target = nextPage || page.value
  try {
    // 「只看未完结」由服务端过滤（R3-01）：前端只许置一个开关，不再对当前页二次过滤，
    // 否则超过一页时后面的未完结记录会被漏掉、total 也会被改成本页行数。
    const result = await listRepairReports({
      page: target,
      size: size.value,
      q: filters.q || undefined,
      labId: isUser.value ? undefined : filters.labId || undefined,
      status: filters.unfinished === '1' ? undefined : (filters.status || undefined),
      unfinished: filters.unfinished === '1' ? 'true' : undefined,
    })
    items.value = result.data.items || []
    total.value = result.data.total || 0
    totalPages.value = result.data.totalPages || 0
    page.value = result.data.page || target
    requestId.value = result.requestId
  } catch (error) {
    items.value = []
    total.value = 0
    totalPages.value = 0
    fail(error)
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  filters.status = ''
  filters.unfinished = ''
  reload(1)
}

async function openCreate() {
  form.deviceId = ''
  form.faultDescription = ''
  formError.value = ''
  await loadDevices()
  dialog.value = 'create'
}

async function submitCreate() {
  submitting.value = true
  formError.value = ''
  clearMessages()
  try {
    await createRepairReport(
      { deviceId: form.deviceId, faultDescription: form.faultDescription },
      session.csrfToken,
    )
    dialog.value = null
    await reload(page.value)
    actionText.value = '已提交报修，设备已受限，等待管理员处理'
  } catch (error) {
    fail(error)
    formError.value = errorText.value + (errorCode.value ? ' · ' + errorCode.value : '')
  } finally {
    submitting.value = false
  }
}

function openStart(row) {
  pick.value = row
  form.remark = ''
  formError.value = ''
  dialog.value = 'start'
}

async function submitStart() {
  submitting.value = true
  formError.value = ''
  clearMessages()
  try {
    await startRepairProcessing(pick.value.id, { remark: form.remark }, session.csrfToken)
    dialog.value = null
    await reload(page.value)
    actionText.value = '已开始处理，维修限制保持不变'
  } catch (error) {
    fail(error)
    formError.value = errorText.value + (errorCode.value ? ' · ' + errorCode.value : '')
  } finally {
    submitting.value = false
  }
}

async function openDetail(row) {
  pick.value = row
  dialog.value = 'detail'
}

function goFinish(row) {
  router.push({ path: '/repair-records', query: { reportId: String(row.id), open: 'form' } })
}

function goRecord(row) {
  router.push({ path: '/repair-records', query: { reportId: String(row.id), open: 'detail' } })
}

onMounted(async () => {
  // 首页入口带来的筛选先落进 filters 再首次加载。
  if (route.query.q) filters.q = String(route.query.q)
  if (route.query.status) filters.status = String(route.query.status)
  if (route.query.unfinished === '1') filters.unfinished = '1'
  await loadLabs()
  if (isUser.value) {
    await loadDevices()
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
.filters__field input, .filters__field select { min-width: 180px; padding: 6px 8px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; background: #fff; }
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
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.link { margin-right: 8px; padding: 0; border: 0; background: none; color: #2f5fd0; font-size: 13px; cursor: pointer; }
.pill { display: inline-block; padding: 1px 8px; border-radius: 999px; font-size: 12px; background: var(--tint, #f0f0f2); }
.pill--warn { background: #fdf6ec; color: #8a5a00; }
.pill--info { background: #eef3fd; color: #2f5fd0; }
.pill--ok { background: #f1f8f2; color: #1f6b3a; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted, #606978); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 27, 0.32); display: flex; align-items: center; justify-content: center; padding: 24px; }
.dialog { width: 460px; max-height: 88vh; overflow: auto; background: #fff; border-radius: var(--radius, 2px); padding: 18px 20px; display: grid; gap: 12px; }
.dialog--wide { width: 640px; }
.dialog__title { margin: 0; font-size: 15px; }
.dialog__hint { margin: 0; font-size: 12px; color: var(--muted, #606978); line-height: 1.6; }
.dialog__actions { display: flex; justify-content: flex-end; gap: 8px; }
.field { display: grid; gap: 4px; font-size: 12px; color: var(--muted, #606978); }
.field input, .field select, .field textarea { padding: 7px 9px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; }
.kv { margin: 0; display: flex; gap: 8px; font-size: 13px; }
.detail { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 8px 18px; font-size: 13px; }
.detail dt { color: var(--muted, #606978); font-size: 12px; }
.detail dd { margin: 2px 0 0; }
</style>