<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">审核记录</span>
      </div>
      <div class="topbar__right">
        <span class="rolehint" data-test="audit-scope">{{ scopeHint }}</span>
      </div>
    </header>

    <main class="content">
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

      <AppPagination :page="page" :total="total" :size="size" test-prefix="audit" @change="reload"><template v-if="hiddenPending">（另有 {{ hiddenPending }} 条待审核，未有结论，未计入）</template></AppPagination>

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
import { useListPage } from '../composables/useListPage'
import { shortTime } from '../utils/format'

const route = useRoute()
const router = useRouter()

const {
  items: rows,
  total,
  totalPages,
  page,
  size,
  loading,
  errorText,
  errorCode,
  requestId,
  fail: showError,
  applyPage,
  clearRows,
} = useListPage(20)
const hiddenPending = ref(0)
const labOptions = ref([])
const focusedId = ref('')
const focusedLabel = ref('')
const focusedType = ref('DEVICE')
const applyDialog = ref(null)

const filters = reactive({ applyType: 'DEVICE', applyNo: '', labId: '', decision: '', from: '', to: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN' || role.value === 'SYSTEM_ADMIN')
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
    clearRows()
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
</script>