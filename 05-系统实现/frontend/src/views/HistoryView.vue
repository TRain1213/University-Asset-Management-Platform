<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">本人历史</span>
        <span class="rolehint" data-test="history-role">{{ roleLabel }}</span>
      </div>
    </div>

    <div class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          业务对象
          <select v-model="filters.recordType" data-test="history-filter-type">
            <option value="">全部</option>
            <option v-for="type in recordTypes" :key="type" :value="type">{{ typeLabel(type) }}</option>
          </select>
        </label>
        <label class="filters__field">
          单号 / 对象ID
          <input v-model.trim="filters.q" data-test="history-filter-q" placeholder="如 DA-20261126-0001" />
        </label>
        <label class="filters__field">
          动作
          <input v-model.trim="filters.action" data-test="history-filter-action" placeholder="如 DEVICE_APPLY_LENT" />
        </label>
        <label class="filters__field">
          起始时间
          <input v-model="filters.startAt" type="datetime-local" data-test="history-filter-start" />
        </label>
        <label class="filters__field">
          结束时间
          <input v-model="filters.endAt" type="datetime-local" data-test="history-filter-end" />
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="history-submit">查询</button>
          <button class="secondary" type="button" data-test="history-reset" @click="resetFilters">重置</button>
        </div>
      </form>

      <p v-if="rangeError" class="banner banner--error" data-test="history-range-error">{{ rangeError }}</p>
      <p v-if="errorText" class="banner banner--error" data-test="history-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>

      <div class="summary" data-test="history-summary">
        共 <strong data-test="history-total">{{ total }}</strong> 条
        <span class="muted">· 只统计本人可看的事件</span>
      </div>

      <div class="table-scroll" tabindex="0">
      <table class="table" data-test="history-table">
        <thead>
          <tr>
            <th>业务对象</th>
            <th>源单号 / 对象</th>
            <th>动作</th>
            <th>状态</th>
            <th>操作人</th>
            <th>业务时间</th>
            <th>摘要</th>
            <th>源对象</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.eventId" :data-test="'history-row-' + row.eventId">
            <td data-test="history-type">{{ recordTypeText(row.recordType) }}</td>
            <td data-test="history-document">{{ row.documentNo || row.sourceLabelSnapshot || '#' + row.resourceId }}</td>
            <td data-test="history-action">{{ actionLabelText(row.action) }}</td>
            <td data-test="history-state">{{ row.displayState || '—' }}</td>
            <td data-test="history-operator">{{ row.operatorSnapshot ? row.operatorSnapshot.name : '—' }}</td>
            <td data-test="history-event-at">{{ shortTime(row.eventAt) }}</td>
            <td class="summary-cell" data-test="history-summary-cell">{{ row.summary }}</td>
            <td>
              <button class="link" data-test="history-detail" @click="openDetail(row)">详情</button>
              <router-link
                v-if="row.detailPath"
                class="link"
                :to="targetOf(row)"
                :data-test="'history-open-' + row.eventId"
              >打开</router-link>
              <span v-else class="muted" data-test="history-no-link">已删除</span>
            </td>
          </tr>
          <tr v-if="!rows.length">
            <td colspan="8" class="empty">暂无本人记录；他人记录不会出现在这里</td>
          </tr>
        </tbody>
      </table>
      </div>

      <div class="pager">
        <button class="secondary" :disabled="page <= 1 || loading" data-test="history-prev" @click="reload(page - 1)">上一页</button>
        <span data-test="history-page">第 {{ page }} / {{ Math.max(totalPages, 1) }} 页</span>
        <button class="secondary" :disabled="page >= totalPages || loading" data-test="history-next" @click="reload(page + 1)">下一页</button>
      </div>

      <div v-if="detail" class="mask" data-test="history-detail-mask">
        <div class="dialog">
          <h3>历史事件详情</h3>
          <dl class="detail">
            <dt>业务对象</dt><dd>{{ recordTypeText(detail.recordType) }}</dd>
            <dt>源单号</dt><dd>{{ detail.documentNo || '—' }}</dd>
            <dt>对象标签快照</dt><dd data-test="history-detail-label">{{ detail.sourceLabelSnapshot || '—' }}</dd>
            <dt>源对象ID</dt><dd>{{ detail.resourceId }}</dd>
            <dt>动作</dt><dd>{{ actionLabelText(detail.action) }}</dd>
            <dt>状态 / 结果</dt><dd>{{ detail.displayState || '—' }}</dd>
            <dt>操作人</dt><dd>{{ detail.operatorSnapshot ? detail.operatorSnapshot.name : '—' }}</dd>
            <dt>业务时间</dt><dd>{{ shortTime(detail.eventAt) }}</dd>
            <dt>摘要</dt><dd>{{ detail.summary }}</dd>
            <dt>变更前后值</dt>
            <dd>
              <template v-if="detail.beforeAfter && detail.beforeAfter.length">
                <div v-for="change in detail.beforeAfter" :key="change.field" data-test="history-change">
                  {{ change.field }}：{{ change.before || '—' }} → {{ change.after || '—' }}
                </div>
              </template>
              <span v-else class="muted">不适用（非管理类事件或字段不在白名单）</span>
            </dd>
            <dt>跳转</dt>
            <dd>
              <router-link v-if="detail.detailPath" class="link" :to="targetOf(detail)">打开源对象</router-link>
              <span v-else class="muted">源对象已删除或当前无权访问</span>
            </dd>
          </dl>
          <div class="dialog__actions">
            <button class="secondary" data-test="history-detail-close" @click="detail = null">关闭</button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { describeError } from '../api/errors'
import { computed, onMounted, reactive, ref } from 'vue'
import { session } from '../stores/session'
import { ApiError } from '../api/http'
import { listMyRecords } from '../api/home'
import { actionLabelText, recordTypeText, shortTimeDash as shortTime } from '../utils/format'

const recordTypes = [
  'DEVICE_APPLY', 'BORROW', 'DEVICE_RETURN', 'REPAIR_REPORT', 'REPAIR_RECORD',
  'CONSUMABLE_APPLY', 'ISSUE_ORDER', 'AUDIT', 'INBOUND_ORDER', 'DEVICE', 'CONSUMABLE',
  'LEDGER', 'DEVICE_CATEGORY', 'CONSUMABLE_CATEGORY', 'DEVICE_MODEL', 'USER', 'LAB',
]

const roleLabel = computed(() => {
  const role = session.user && session.user.role
  if (role === 'SYSTEM_ADMIN') return '系统管理员 · 本人管理记录'
  if (role === 'ASSET_ADMIN') return '资产管理员 · 本人办理'
  return '使用人员 · 本人业务链'
})

const filters = reactive({ recordType: '', q: '', action: '', startAt: '', endAt: '' })
const rows = ref([])
const total = ref(0)
const totalPages = ref(0)
const page = ref(1)
const loading = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const rangeError = ref('')
const detail = ref(null)

function typeLabel(type) {
  const labels = {
    DEVICE_APPLY: '设备申请', BORROW: '设备借用', DEVICE_RETURN: '设备归还',
    REPAIR_REPORT: '设备报修', REPAIR_RECORD: '维修记录', CONSUMABLE_APPLY: '耗材领用',
    ISSUE_ORDER: '耗材发放', AUDIT: '审核', INBOUND_ORDER: '耗材入库', DEVICE: '设备',
    CONSUMABLE: '耗材品目', LEDGER: '台账', DEVICE_CATEGORY: '设备类别',
    CONSUMABLE_CATEGORY: '耗材类别', DEVICE_MODEL: '设备型号', USER: '人员', LAB: '实验室',
  }
  return labels[type] || type
}

// 服务端给的是相对 API 路径；这里只翻成前端路由，不拼查询参数之外的东西。
function targetOf(row) {
  const path = (row.detailPath || '').replace(/^\/api\/v1/, '')
  if (path.startsWith('/device-applications/')) return { path: '/device-applications', query: { id: path.split('/').pop() } }
  if (path.startsWith('/consumable-applications/')) return { path: '/consumable-applications', query: { id: path.split('/').pop() } }
  if (path.startsWith('/device-returns/')) return { path: '/device-returns', query: { id: path.split('/').pop() } }
  if (path.startsWith('/repair-reports/')) return { path: '/repair-reports', query: { id: path.split('/').pop() } }
  if (path.startsWith('/repair-records/')) return { path: '/repair-records', query: { id: path.split('/').pop() } }
  if (path.startsWith('/devices/')) return { path: '/devices', query: { id: path.split('/').pop() } }
  if (path.startsWith('/consumables/')) return { path: '/consumables', query: { id: path.split('/').pop() } }
  if (path.startsWith('/ledger-entries/')) return { path: '/ledgers/devices', query: { id: path.split('/').pop() } }
  if (path.startsWith('/users/')) return { path: '/users' }
  if (path.startsWith('/labs/')) return { path: '/labs' }
  return { path: '/history' }
}

function toIsoLocal(value) {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : date.toISOString()
}

function openDetail(row) {
  detail.value = row
}

function resetFilters() {
  filters.recordType = ''
  filters.q = ''
  filters.action = ''
  filters.startAt = ''
  filters.endAt = ''
  rangeError.value = ''
  reload(1)
}

async function reload(target = 1) {
  rangeError.value = ''
  const startAt = toIsoLocal(filters.startAt)
  const endAt = toIsoLocal(filters.endAt)
  if ((startAt && !endAt) || (!startAt && endAt)) {
    rangeError.value = '起始与结束时间要同时填，或者都不填。'
    return
  }
  if (startAt && endAt && startAt >= endAt) {
    rangeError.value = '开始时间必须早于结束时间。'
    return
  }

  loading.value = true
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  try {
    const { data } = await listMyRecords({
      page: target,
      size: 20,
      q: filters.q,
      recordType: filters.recordType,
      action: filters.action,
      startAt,
      endAt,
    })
    rows.value = data.items || []
    total.value = data.total || 0
    totalPages.value = data.totalPages || 0
    page.value = data.page || target
  } catch (error) {
    rows.value = []
    total.value = 0
    totalPages.value = 0
    errorText.value = describeError(error).message
    if (error instanceof ApiError) {
      errorCode.value = ''
      requestId.value = error.requestId || ''
    }
  } finally {
    loading.value = false
  }
}

onMounted(() => reload(1))
</script>