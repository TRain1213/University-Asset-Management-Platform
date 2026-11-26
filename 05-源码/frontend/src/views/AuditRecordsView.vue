<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">审核记录（P23）</span>
      </div>
      <div class="topbar__right">
        <span class="rolehint" data-test="audit-scope">{{ scopeHint }}</span>
      </div>
    </header>

    <main class="content">
      <p class="notice">
        这一页按单据看审核结论：<strong>待审核不伪造审核人、不伪造意见</strong>，所以还没结论的单不会出现在列表里。
        结论（通过 / 驳回）、意见、审核人与审核时刻都来自单据的审核记录，一条申请只有一条审核。
        设备申请与耗材申请各查各自的单据列表（本版没有独立的审核记录查询接口），结论与意见字段同源。
      </p>

      <form class="filters" @submit.prevent="submitFilters">
        <label class="filters__field">
          <span>申请类型</span>
          <select v-model="filters.applyType" data-test="filter-apply-type">
            <option value="DEVICE">设备申请</option>
            <option value="CONSUMABLE">耗材申请</option>
          </select>
        </label>
        <label class="filters__field">
          <span>申请号</span>
          <input v-model.trim="filters.applyNo" data-test="filter-apply-no" placeholder="DA-YYYYMMDD-NNNN" />
        </label>
        <label v-if="!isAssetAdmin" class="filters__field">
          <span>实验室</span>
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="lab.id">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          <span>结论</span>
          <select v-model="filters.decision" data-test="filter-decision">
            <option value="">全部</option>
            <option value="APPROVED">通过</option>
            <option value="REJECTED">驳回</option>
          </select>
        </label>
        <label class="filters__field">
          <span>审核时间从</span>
          <input v-model="filters.from" type="datetime-local" data-test="filter-from" />
        </label>
        <label class="filters__field">
          <span>审核时间到</span>
          <input v-model="filters.to" type="datetime-local" data-test="filter-to" />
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
      <p v-if="focusedLabel" class="banner banner--ok" data-test="audit-focused">
        正在看单张单据的审核记录：{{ focusedLabel }}（<button class="link" data-test="clear-focused" @click="clearFocused">看全部</button>）
      </p>

      <table class="table" data-test="audit-table">
        <thead>
          <tr>
            <th>申请类型</th>
            <th>申请号</th>
            <th>实验室</th>
            <th>申请人</th>
            <th>审核人</th>
            <th>结论</th>
            <th>意见</th>
            <th>审核时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="8" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!rows.length">
            <td colspan="8" class="table__empty" data-test="audit-empty">暂无审核记录</td>
          </tr>
          <tr v-for="row in rows" :key="row.id" :data-test="'audit-row-' + row.applyNo">
            <td>{{ row.applyTypeLabel }}</td>
            <td><button class="link" data-test="audit-open-apply" @click="openApply(row)">{{ row.applyNo }}</button></td>
            <td>{{ row.labNameSnapshot }}</td>
            <td>{{ row.applicant && row.applicant.name }}</td>
            <td>{{ row.audit.reviewer && row.audit.reviewer.name }}</td>
            <td>
              <span class="pill" :class="row.audit.decision === 'APPROVED' ? 'pill--on' : 'pill--off'">
                {{ row.audit.decision === 'APPROVED' ? '通过' : '驳回' }}
              </span>
            </td>
            <td class="ellipsis" :title="row.audit.opinion">{{ row.audit.opinion }}</td>
            <td class="mono">{{ shortTime(row.audit.reviewedAt) }}</td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="audit-total">
          共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页
          <template v-if="hiddenPending">（另有 {{ hiddenPending }} 条待审核，未有结论，未计入）</template>
        </span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="audit-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="audit-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>

      <div v-if="applyDialog" class="mask" @click.self="applyDialog = null">
        <div class="dialog dialog--wide" data-test="audit-apply-panel">
          <h2 class="dialog__title">{{ applyDialog.applyNo }}</h2>
          <dl class="kv">
            <div class="kv__row"><dt>实验室</dt><dd>{{ applyDialog.labNameSnapshot }}</dd></div>
            <div class="kv__row"><dt>申请人</dt><dd>{{ applyDialog.applicant && applyDialog.applicant.name }}</dd></div>
            <div class="kv__row"><dt>用途</dt><dd>{{ applyDialog.purpose }}</dd></div>
            <div class="kv__row"><dt>件数</dt><dd>{{ applyDialog.itemCount !== undefined ? applyDialog.itemCount : (applyDialog.items ? applyDialog.items.length : '—') }}</dd></div>
            <div class="kv__row"><dt>提交时间</dt><dd class="mono">{{ shortTime(applyDialog.submittedAt) }}</dd></div>
            <div class="kv__row"><dt>审核结论</dt><dd>{{ applyDialog.audit ? (applyDialog.audit.decision === 'APPROVED' ? '通过' : '驳回') : '尚无结论' }}</dd></div>
            <div class="kv__row"><dt>审核意见</dt><dd>{{ (applyDialog.audit && applyDialog.audit.opinion) || '—' }}</dd></div>
            <div class="kv__row"><dt>审核人 / 时刻</dt><dd>{{ (applyDialog.audit && applyDialog.audit.reviewer && applyDialog.audit.reviewer.name) || '—' }} · {{ shortTime(applyDialog.audit && applyDialog.audit.reviewedAt) || '—' }}</dd></div>
          </dl>
          <div class="dialog__actions">
            <button class="secondary" type="button" data-test="audit-apply-close" @click="applyDialog = null">关闭</button>
          </div>
        </div>
      </div>
    </main>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getDeviceApplication, listDeviceApplications } from '../api/deviceApplications'
import { getConsumableApplication, listConsumableApplications } from '../api/consumableApplications'
import { listLabOptions } from '../api/labs'
import { describeError } from '../api/errors'
import { session } from '../stores/session'

const route = useRoute()
const router = useRouter()

const rows = ref([])
const total = ref(0)
const totalPages = ref(0)
const page = ref(1)
const size = 20
const hiddenPending = ref(0)
const loading = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const labOptions = ref([])
const focusedId = ref('')
const focusedLabel = ref('')
const focusedType = ref('DEVICE')
const applyDialog = ref(null)

const filters = reactive({ applyType: 'DEVICE', applyNo: '', labId: '', decision: '', from: '', to: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const scopeHint = computed(() => {
  if (role.value === 'USER') return '只看本人申请的审核结论'
  if (isAssetAdmin.value) return '本实验室申请的审核结论'
  return '全量只读'
})

onMounted(async () => {
  await loadLabOptions()
  if (route.query.applyId) {
    focusedId.value = String(route.query.applyId)
    focusedLabel.value = String(route.query.applyNo || '#' + route.query.applyId)
    if (route.query.applyType === 'CONSUMABLE') {
      focusedType.value = 'CONSUMABLE'
      filters.applyType = 'CONSUMABLE'
    }
    await reload(1)
    if (!rows.value.length) await loadFocused()
    return
  }
  await reload(1)
})

async function loadLabOptions() {
  try {
    const { data } = await listLabOptions({ page: 1, size: 100 })
    labOptions.value = data.items
  } catch (error) {
    labOptions.value = []
  }
}

function submitFilters() {
  reload(1)
}

function resetFilters() {
  filters.applyType = 'DEVICE'
  filters.applyNo = ''
  filters.labId = ''
  filters.decision = ''
  filters.from = ''
  filters.to = ''
  clearFocused()
}

function clearFocused() {
  focusedId.value = ''
  focusedLabel.value = ''
  reload(1)
}

async function reload(target) {
  loading.value = true
  errorText.value = ''
  try {
    const params = {
      q: filters.applyNo,
      labId: filters.labId,
      reviewStatus: filters.decision,
      page: target,
      size,
    }
    const { data } = filters.applyType === 'CONSUMABLE'
      ? await listConsumableApplications(params)
      : await listDeviceApplications(params)
    const label = filters.applyType === 'CONSUMABLE' ? '耗材申请' : '设备申请'
    const all = (data.items || []).map((row) => ({ ...row, applyType: filters.applyType, applyTypeLabel: label }))
    const withAudit = all.filter((row) => row.audit)
    hiddenPending.value = all.length - withAudit.length
    const from = filters.from ? new Date(filters.from).getTime() : null
    const to = filters.to ? new Date(filters.to).getTime() : null
    rows.value = withAudit.filter((row) => {
      if (from === null && to === null) return true
      const at = row.audit && row.audit.reviewedAt ? new Date(row.audit.reviewedAt).getTime() : NaN
      if (Number.isNaN(at)) return false
      if (from !== null && at < from) return false
      if (to !== null && at > to) return false
      return true
    })
    total.value = data.total
    totalPages.value = data.totalPages
    page.value = data.page
  } catch (error) {
    rows.value = []
    total.value = 0
    totalPages.value = 0
    showError(error)
  } finally {
    loading.value = false
  }
}

async function loadFocused() {
  try {
    const { data } = focusedType.value === 'CONSUMABLE'
      ? await getConsumableApplication(focusedId.value)
      : await getDeviceApplication(focusedId.value)
    applyDialog.value = data
  } catch (error) {
    const info = describeError(error)
    errorText.value = info.message + '（该单据可能不在你的可见范围内）'
    errorCode.value = info.code
    requestId.value = info.requestId
  }
}

async function openApply(row) {
  applyDialog.value = row
  try {
    const { data } = row.applyType === 'CONSUMABLE'
      ? await getConsumableApplication(row.id)
      : await getDeviceApplication(row.id)
    applyDialog.value = data
  } catch (error) {
    showError(error)
  }
}

function showError(error) {
  const info = describeError(error)
  errorText.value = info.message
  errorCode.value = info.code
  requestId.value = info.requestId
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
.ellipsis { max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mono { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: 12px; color: var(--muted); }
.pill { display: inline-block; padding: 1px 8px; border-radius: 10px; font-size: 12px; }
.pill--on { background: #eef7ee; color: #2f6b3a; }
.pill--off { background: #f4f4f5; color: #6b7280; }
.link { background: none; border: none; padding: 0; font-size: 12px; color: var(--accent); cursor: pointer; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 26, .38); display: grid; place-items: center; padding: 20px; }
.dialog { width: 100%; max-width: 520px; background: #fff; border-radius: var(--radius); padding: 22px; display: grid; gap: 12px; }
.dialog--wide { max-width: 620px; }
.dialog__title { margin: 0 0 4px; font-size: 17px; font-weight: 600; color: #1d2129; }
.dialog__actions { display: flex; gap: 10px; margin-top: 4px; }
.kv { margin: 0; display: grid; gap: 6px; }
.kv__row { display: flex; gap: 10px; font-size: 13px; }
.kv__row dt { flex: 0 0 96px; color: var(--muted); font-size: 12px; }
.kv__row dd { flex: 1 1 auto; margin: 0; color: #1d2129; word-break: break-all; }
</style>