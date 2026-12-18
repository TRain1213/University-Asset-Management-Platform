<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">设备申请与审核</span>
      </div>
      <div class="topbar__right">
<span v-if="isAssetAdmin" class="rolehint" data-test="apply-admin-hint">全校实验室申请审核；审核不占设备，整单借出后生效</span>
        <span v-else class="rolehint" data-test="apply-readonly">只读（系统管理员全量）</span>
      </div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="submitFilters">
        <label class="filters__field">
          <span>申请号</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="DA-YYYYMMDD-NNNN" />
        </label>
        <label v-if="!isAssetAdmin" class="filters__field">
          <span>实验室</span>
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="lab.id">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          <span>审核状态</span>
          <select v-model="filters.reviewStatus" data-test="filter-review">
            <option value="">全部</option>
            <option value="PENDING">待审核</option>
            <option value="APPROVED">已通过</option>
            <option value="REJECTED">已驳回</option>
          </select>
        </label>
        <label class="filters__field">
          <span>执行状态</span>
          <select v-model="filters.executionStatus" data-test="filter-execution">
            <option value="">全部</option>
            <option value="NOT_LENT">未借出</option>
            <option value="LENT">已借出</option>
          </select>
        </label>
        <label class="filters__field">
          <span>进度</span>
          <select v-model="filters.progress" data-test="filter-progress">
            <option value="">全部</option>
            <option v-for="(label, key) in PROGRESS_LABEL" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">查询</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
        </div>
              <div class="filters__end">
          <button type="button" v-if="isUser" class="primary" data-test="apply-create-open" @click="openCreate()">新建申请</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <table class="table" data-test="apply-table">
        <thead>
          <tr>
            <th>申请号</th>
            <th>申请人</th>
            <th>实验室</th>
            <th>用途</th>
            <th>件数</th>
            <th>预计归还</th>
            <th>审核</th>
            <th>执行</th>
            <th>进度</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="10" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!items.length">
            <td colspan="10" class="table__empty" data-test="apply-empty">没有符合条件的申请单</td>
          </tr>
          <tr v-for="row in items" :key="row.id" :data-test="'apply-row-' + row.applyNo">
            <td class="mono">{{ row.applyNo }}</td>
            <td>{{ row.applicant && row.applicant.name }}</td>
            <td>{{ row.labNameSnapshot }}</td>
            <td class="ellipsis" :title="row.purpose">{{ row.purpose }}</td>
            <td>{{ row.itemCount }}</td>
            <td class="mono">{{ shortTime(row.expectedReturnAt) }}</td>
            <td>
              <span class="pill" :class="reviewClass(row.reviewStatus)">{{ REVIEW_LABEL[row.reviewStatus] }}</span>
            </td>
            <td>{{ row.executionStatus === 'LENT' ? '已借出' : '未借出' }}</td>
            <td>
              {{ PROGRESS_LABEL[row.progress] || row.progress }}
              <span v-if="pendingConfirm(row) > 0" class="pending-hint" data-test="apply-pending-confirm">
                （待确认 {{ pendingConfirm(row) }} 件）
              </span>
            </td>
            <td class="table__actions">
              <button class="link" data-test="apply-detail" @click="openDetail(row)">详情</button>
              <button
                v-if="isAssetAdmin && row.reviewStatus === 'PENDING'"
                class="link"
                data-test="apply-review-open"
                @click="openReview(row)"
              >审核</button>
              <button
                v-if="isAssetAdmin && row.reviewStatus === 'APPROVED' && row.executionStatus === 'NOT_LENT'"
                class="link"
                data-test="apply-lend-open"
                @click="openLend(row)"
              >整单借出</button>
              <button
                v-if="row.executionStatus === 'LENT'"
                class="link"
                data-test="apply-go-borrows"
                @click="goBorrows(row)"
              >查看借用</button>
              <button
                v-if="row.executionStatus === 'LENT'"
                class="link"
                data-test="apply-go-returns"
                @click="goReturns(row)"
              >查看归还</button>
              <button
                v-if="row.audit"
                class="link"
                data-test="apply-audit-record"
                @click="openAuditRecords(row)"
              >审核记录</button>
            </td>
          </tr>
        </tbody>
      </table>

      <AppPagination :page="page" :total="total" :size="size" test-prefix="apply" @change="reload" />
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <!-- 新建申请 -->
      <form v-if="dialog === 'create'" class="dialog dialog--wide" @submit.prevent="submitCreate">
        <h2 class="dialog__title">新建设备申请</h2>
        <p class="dialog__hint">一张单只能选同一间实验室的设备，且不能重复；提交后是待审核，不占设备。</p>

        <label class="field">
          <span>实验室</span>
          <select v-model="pick.labId" data-test="pick-lab" @change="searchDevices(1)">
            <option value="">全部启用实验室</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="lab.id">{{ lab.name }}</option>
          </select>
        </label>
        <label class="field">
          <span>筛可借设备</span>
          <input v-model.trim="pick.q" data-test="pick-q" placeholder="资产编号或名称" @keyup.enter.prevent="searchDevices(1)" />
        </label>

        <button type="button" class="secondary" @click="searchDevices(1)">查询可借设备</button>
        <p v-if="pickError" class="banner banner--error" data-test="pick-error">{{ pickError }}</p>

        <table class="table table--compact" data-test="pick-table">
          <thead>
            <tr>
              <th class="table__check"></th>
              <th>资产编号</th>
              <th>名称</th>
              <th>实验室</th>
              <th>类别 / 型号</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="pickLoading">
              <td colspan="5" class="table__empty">加载中…</td>
            </tr>
            <tr v-else-if="!pickItems.length">
              <td colspan="5" class="table__empty" data-test="pick-empty">没有可借设备（只列当前可借的）</td>
            </tr>
            <tr v-for="device in pickItems" :key="device.id" :data-test="'pick-row-' + device.assetNo">
              <td class="table__check">
                <input
                  type="checkbox"
                  :disabled="restoring || (picked.length >= 100 && !picked.some(d => d.id === device.id))"
                  :checked="picked.some((d) => String(d.id) === String(device.id))"
                  :data-test="'pick-' + device.assetNo"
                  @change="togglePick(device)"
                />
              </td>
              <td class="mono">{{ device.assetNo }}</td>
              <td>{{ device.name }}</td>
              <td>{{ device.labName }}</td>
              <td>{{ device.categoryName }} / {{ device.modelName }}</td>
            </tr>
          </tbody>
        </table>

        <AppPagination v-if="pickTotal > 20" :page="pickPage" :total="pickTotal" test-prefix="pick" @change="searchDevices" />
        <p class="dialog__hint" data-test="picked-summary">{{ restoring ? '正在核对设备…' : '已选 ' + picked.length + ' 件' }} · 限同一实验室，最多 100 件</p>
        <button v-for="device in picked" :key="device.id" type="button" class="secondary"
          :aria-label="'移除 ' + device.assetNo" @click="togglePick(device)">{{ device.assetNo }} ×</button>

        <label class="field">
          <span>用途（1—500 字）</span>
          <input v-model.trim="create.purpose" data-test="create-purpose" />
        </label>
        <label class="field">
          <span>预计归还时间（必填，晚于提交时刻）</span>
          <input v-model="create.expectedReturnAt" type="datetime-local" data-test="create-return-at" />
        </label>

        <p v-if="createError" class="banner banner--error" data-test="create-error">
          {{ createError }}<span v-if="createCode"> · {{ createCode }}</span>
        </p>

        <div class="dialog__actions">
          <button class="primary" type="submit" :disabled="submitting || restoring || !picked.length" data-test="create-submit">
            {{ submitting ? '提交中…' : '提交申请' }}
          </button>
          <button class="secondary" type="button" @click="dialog = null">取消</button>
        </div>
      </form>

      <!-- 审核 -->
      <form v-else-if="dialog === 'review'" class="dialog" @submit.prevent="submitReview">
        <h2 class="dialog__title">审核 {{ reviewTarget && reviewTarget.applyNo }}</h2>
        <p class="dialog__hint">
          {{ reviewTarget && reviewTarget.itemCount }} 件 · 申请人 {{ reviewTarget && reviewTarget.applicant && reviewTarget.applicant.name }} ·
          只能处理待审核申请。提交后无法修改审核结论。
        </p>
        <label class="field">
          <span>结论</span>
          <select v-model="review.decision" data-test="review-decision">
            <option value="APPROVED">通过</option>
            <option value="REJECTED">驳回</option>
          </select>
        </label>
        <label class="field">
          <span>意见（必填，1—500 字）</span>
          <input v-model.trim="review.opinion" data-test="review-opinion" />
        </label>
        <p v-if="reviewError" class="banner banner--error" data-test="review-error">
          {{ reviewError }}<span v-if="reviewCode"> · {{ reviewCode }}</span>
        </p>
        <div class="dialog__actions">
          <button class="primary" type="submit" :disabled="submitting" data-test="review-submit">
            {{ submitting ? '提交中…' : '提交结论' }}
          </button>
          <button class="secondary" type="button" @click="dialog = null">取消</button>
        </div>
      </form>

      <!-- 整单借出 -->
      <div v-if="dialog === 'lend' && lendTarget" class="dialog">
        <h2 class="dialog__title">整单借出</h2>
        <p class="dialog__hint">
          审核通过并不占设备，真正占设备在这一步：服务端会锁实验室行、申请头和每一台设备，
          逐件重验「无有效借用、无维修限制、预计归还时刻仍晚于本次借出」。<strong>任一件不满足，整单不借出</strong>。
        </p>
        <p class="kv"><span>申请号</span><strong class="mono">{{ lendTarget.applyNo }}</strong></p>
        <p class="kv"><span>件数</span><strong>{{ lendTarget.itemCount }}</strong></p>
        <p class="kv"><span>预计归还</span><strong class="mono">{{ shortTime(lendTarget.expectedReturnAt) }}</strong></p>
        <p v-if="lendError" class="banner banner--error" data-test="lend-error">
          {{ lendError }}<span v-if="lendCode"> · {{ lendCode }}</span>
        </p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="lend-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="button" :disabled="submitting" data-test="lend-submit" @click="submitLend">
            {{ submitting ? '借出中…' : '确认整单借出' }}
          </button>
        </div>
      </div>

      <!-- 详情 -->
      <div v-else class="dialog dialog--wide" data-test="apply-detail-panel">
        <h2 class="dialog__title">{{ detail.applyNo }}</h2>
        <dl class="kv">
          <div class="kv__row"><dt>实验室</dt><dd>{{ detail.labNameSnapshot }}</dd></div>
          <div class="kv__row"><dt>申请人</dt><dd>{{ detail.applicant && detail.applicant.name }}</dd></div>
          <div class="kv__row"><dt>用途</dt><dd>{{ detail.purpose }}</dd></div>
          <div class="kv__row"><dt>提交时间</dt><dd class="mono">{{ shortTime(detail.submittedAt) }}</dd></div>
          <div class="kv__row"><dt>预计归还</dt><dd class="mono">{{ shortTime(detail.expectedReturnAt) }}</dd></div>
          <div class="kv__row"><dt>审核状态</dt><dd>{{ REVIEW_LABEL[detail.reviewStatus] }}</dd></div>
          <div class="kv__row"><dt>执行 / 进度</dt><dd>{{ detail.executionStatus === 'LENT' ? '已借出' : '未借出' }} · {{ PROGRESS_LABEL[detail.progress] || detail.progress }}</dd></div>
          <div class="kv__row"><dt>借出时间</dt><dd class="mono">{{ shortTime(detail.lentAt) || '未借出' }}</dd></div>
        </dl>

        <p v-if="detail.progress === 'WAIT_LEND'" class="dialog__hint">审核已通过，等待管理员办理借出。借出时将重新确认每台设备的可借状态。</p>
        <p v-if="detail.executionStatus === 'LENT' && detail.items?.length" class="dialog__hint">
          已确认归还 {{ detail.items.filter(item => item.status === 'RETURNED').length }} / {{ detail.items.length }} 件
        </p>
        <table class="table table--compact" data-test="detail-items">
          <thead>
            <tr><th>资产编号</th><th>名称</th><th>类别 / 型号</th><th>逐件状态</th></tr>
          </thead>
          <tbody>
            <tr v-for="item in detail.items || []" :key="item.id">
              <td class="mono">{{ item.device && item.device.assetNo }}</td>
              <td>{{ item.device && item.device.deviceName }}</td>
              <td>{{ item.device && item.device.categoryName }} / {{ item.device && item.device.modelName }}</td>
              <td>{{ ITEM_STATUS_LABEL[item.status] || item.status }}</td>
            </tr>
          </tbody>
        </table>

        <div class="audit" data-test="detail-audit">
          <template v-if="detail.audit">
            <p class="audit__line"><strong>{{ detail.audit.decision === 'APPROVED' ? '已通过' : '已驳回' }}</strong> · {{ detail.audit.opinion }}</p>
            <p class="audit__meta">
              审核人 {{ detail.audit.reviewer && detail.audit.reviewer.name }} · {{ shortTime(detail.audit.reviewedAt) }}
            </p>
          </template>
          <p v-else class="audit__meta">尚无审核结论（待审核）。</p>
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
import {
  createDeviceApplication,
  getDeviceApplication,
  lendDeviceApplication,
  listDeviceApplications,
  reviewDeviceApplication,
} from '../api/deviceApplications'
import { listDevices, getDevice } from '../api/devices'
import { listLabOptions } from '../api/labs'
import { describeError } from '../api/errors'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { shortTime } from '../utils/format'

const REVIEW_LABEL = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const PROGRESS_LABEL = {
  WAIT_REVIEW: '待审核',
  REJECTED: '已驳回',
  WAIT_LEND: '待借出',
  BORROWED: '借用中',
  PARTIALLY_RETURNED: '部分已还',
  RETURNED: '已全部归还',
}
const ITEM_STATUS_LABEL = {
  WAIT_LEND: '待借出',
  BORROWED: '借用中',
  RETURN_PENDING: '待归还确认',
  RETURNED: '已归还',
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

const filters = reactive({ q: '', labId: '', reviewStatus: '', executionStatus: '', progress: '' })

const dialog = ref(null)
const detail = ref({})
const submitting = ref(false)

// 新建申请
const pick = reactive({ labId: '', q: '' })
const pickItems = ref([])
const pickPage = ref(1)
const pickTotal = ref(0)
let searchSequence = 0
const pickLoading = ref(false)
const pickError = ref('')
const picked = ref([])
const create = reactive({ purpose: '', expectedReturnAt: '' })
const createError = ref('')
const createCode = ref('')

// 整单借出
const lendTarget = ref(null)
const lendError = ref('')
const lendCode = ref('')

// 审核
const reviewTarget = ref(null)
const review = reactive({ decision: 'APPROVED', opinion: '' })
const reviewError = ref('')
const reviewCode = ref('')

const role = computed(() => (session.user && session.user.role) || '')
const isUser = computed(() => role.value === 'USER')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')

onMounted(async () => {
  // 首页快捷入口与动态行带进来的筛选，先落进 filters 再首次加载；
  // 晚一步设置会让用户先看到未过滤的全表闪一下。
  if (route.query.q) filters.q = String(route.query.q)
  if (route.query.applyNo) filters.q = String(route.query.applyNo)
  if (route.query.reviewStatus) filters.reviewStatus = String(route.query.reviewStatus)
  await Promise.all([loadLabOptions(), reload(1)])
  if (isUser.value && route.query.open === 'create') {
    openCreate(route.query.deviceIds)
  }
})

async function loadLabOptions() {
  try {
    const { data } = await listLabOptions({ page: 1, size: 100 })
    labOptions.value = data.items
  } catch (error) {
    labOptions.value = []
  }
}

function reviewClass(status) {
  if (status === 'APPROVED') return 'pill--on'
  if (status === 'REJECTED') return 'pill--off'
  return 'pill--warn'
}

function submitFilters() {
  actionText.value = ''
  reload(1)
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  filters.reviewStatus = ''
  filters.executionStatus = ''
  filters.progress = ''
  reload(1)
}

async function reload(target) {
  loading.value = true
  errorText.value = ''
  try {
    const { data } = await listDeviceApplications({
      q: filters.q,
      labId: filters.labId,
      reviewStatus: filters.reviewStatus,
      executionStatus: filters.executionStatus,
      progress: filters.progress,
      page: target,
      size,
    })
    applyPage(data, target)
  } catch (error) {
    clearRows()
    showError(error)
  } finally {
    loading.value = false
  }
}

async function openDetail(row) {
  detail.value = row
  dialog.value = 'detail'
  try {
    const { data } = await getDeviceApplication(row.id)
    detail.value = data
  } catch (error) {
    showError(error)
  }
}

function openAuditRecords(row) {
  router.push({ path: '/audit-records', query: { applyType: 'DEVICE', applyId: String(row.id), applyNo: row.applyNo } })
}

function pendingConfirm(row) {
  if (!row || !Array.isArray(row.items)) return 0
  return row.items.filter((item) => item.status === 'RETURN_PENDING').length
}

function openLend(row) {
  lendTarget.value = row
  lendError.value = ''
  lendCode.value = ''
  dialog.value = 'lend'
}

async function submitLend() {
  submitting.value = true
  lendError.value = ''
  lendCode.value = ''
  try {
    const { data } = await lendDeviceApplication(lendTarget.value.id, session.csrfToken)
    actionText.value = data.applyNo + ' 已整单借出（' + data.itemCount + ' 件），设备已占用'
    dialog.value = null
    await reload(page.value)
  } catch (error) {
    const info = describeError(error)
    lendError.value = info.message
    lendCode.value = info.code
    // 借出失败时整单未落库，页面照实提示，不假装成功
    actionText.value = ''
  } finally {
    submitting.value = false
  }
}

function goBorrows(row) {
  router.push({ path: '/device-borrows', query: { q: row.applyNo } })
}

function goReturns(row) {
  router.push({ path: '/device-returns', query: { q: row.applyNo } })
}

function openReview(row) {
  reviewTarget.value = row
  review.decision = 'APPROVED'
  review.opinion = ''
  reviewError.value = ''
  reviewCode.value = ''
  dialog.value = 'review'
}

async function submitReview() {
  submitting.value = true
  reviewError.value = ''
  reviewCode.value = ''
  try {
    const { data } = await reviewDeviceApplication(
      reviewTarget.value.id,
      { decision: review.decision, opinion: review.opinion },
      session.csrfToken,
    )
    actionText.value = data.applyNo + ' 已' + (data.reviewStatus === 'APPROVED' ? '通过' : '驳回')
    dialog.value = null
    await reload(page.value)
  } catch (error) {
    const info = describeError(error)
    reviewError.value = info.message
    reviewCode.value = info.code
  } finally {
    submitting.value = false
  }
}

let createSequence = 0
const restoring = ref(false)
async function openCreate(deviceIds = '') {
  const current = ++createSequence
  restoring.value = Boolean(deviceIds)
  dialog.value = 'create'
  pick.labId = ''
  pick.q = ''
  picked.value = []
  create.purpose = ''
  create.expectedReturnAt = ''
  createError.value = ''
  createCode.value = ''
  pickError.value = ''
  searchDevices(1)
  const ids = [...new Set(String(deviceIds).split(',').filter(id => /^[1-9]\d{0,18}$/.test(id)))].slice(0, 100)
  // 分批核对目录选择，避免旧弹窗的请求覆盖新选择。
  const found = []
  for (let offset = 0; offset < ids.length; offset += 5) {
    const results = await Promise.allSettled(ids.slice(offset, offset + 5).map(id => getDevice(id)))
    if (current !== createSequence || dialog.value !== 'create') return
    for (const result of results) {
      const row = result.value?.data
      if (row?.canBorrow && (!found.length || found[0].labId === row.labId)) found.push(row)
    }
  }
  picked.value = found
  restoring.value = false
  if (found.length !== ids.length) createError.value = '部分设备无法加载、不可借或不属于同一实验室，请核对已选清单。'
}

async function searchDevices(target) {
  const sequence = ++searchSequence
  pickLoading.value = true
  pickError.value = ''
  try {
    const { data } = await listDevices({
      q: pick.q,
      labId: pick.labId,
      canBorrow: 'true',
      page: target,
      size: 20,
    })
    if (sequence !== searchSequence) return
    pickPage.value = target
    pickTotal.value = data.total
    pickItems.value = data.items
  } catch (error) {
    if (sequence !== searchSequence) return
    pickTotal.value = 0
    pickItems.value = []
    const info = describeError(error)
    pickError.value = info.message
  } finally {
    if (sequence === searchSequence) pickLoading.value = false
  }
}

function togglePick(device) {
  const at = picked.value.findIndex((d) => String(d.id) === String(device.id))
  if (at >= 0) picked.value.splice(at, 1)
  else if (picked.value.length && picked.value[0].labId !== device.labId) {
    pickError.value = '请选择同一实验室的设备，或先移除已选设备。'
    return
  } else picked.value.push(device)
  pickError.value = ''
}

function toIso(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return date.toISOString()
}

async function submitCreate() {
  submitting.value = true
  createError.value = ''
  createCode.value = ''
  try {
    const { data } = await createDeviceApplication(
      {
        deviceIds: picked.value.map((d) => String(d.id)),
        purpose: create.purpose,
        expectedReturnAt: toIso(create.expectedReturnAt),
      },
      session.csrfToken,
    )
    actionText.value = '已提交申请 ' + data.applyNo + '（待审核，未占设备）'
    dialog.value = null
    await reload(1)
  } catch (error) {
    const info = describeError(error)
    createError.value = info.message
    createCode.value = info.code
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.pending-hint {
  color: var(--warn-text);
  font-size: 12px;
}
</style>