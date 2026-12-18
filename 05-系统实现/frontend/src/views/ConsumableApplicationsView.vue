<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">耗材领用申请与审核</span>
      </div>
      <div class="topbar__right">
        <span v-if="isAssetAdmin" class="rolehint" data-test="capply-admin-hint">全校实验室申请审核；审核不扣库，扣库在发放</span>
        <span v-else-if="isUser" class="rolehint">我的申请与办理进度</span>
        <span v-else class="rolehint" data-test="capply-readonly">只读（系统管理员全量）</span>
      </div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          <span>申请单号</span>
          <input v-model.trim="filters.q" data-test="capply-filter-q" placeholder="CA-YYYYMMDD-NNNN" />
        </label>
        <label v-if="!isAssetAdmin" class="filters__field">
          <span>实验室</span>
          <OptionSelect v-model="filters.labId" data-test="capply-filter-lab" :options="labOptions" label="实验室" placeholder="全部" />
        </label>
        <label class="filters__field">
          <span>审核状态</span>
          <select v-model="filters.reviewStatus" data-test="capply-filter-review">
            <option value="">全部</option>
            <option value="PENDING">待审核</option>
            <option value="APPROVED">已通过</option>
            <option value="REJECTED">已驳回</option>
          </select>
        </label>
        <label class="filters__field">
          <span>执行状态</span>
          <select v-model="filters.executionStatus" data-test="capply-filter-execution">
            <option value="">全部</option>
            <option value="NOT_ISSUED">未发放</option>
            <option value="ISSUED">已发放</option>
          </select>
        </label>
        <label class="filters__field">
          <span>进度</span>
          <select v-model="filters.progress" data-test="capply-filter-progress">
            <option value="">全部</option>
            <option v-for="(label, key) in PROGRESS_LABEL" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="capply-filter-submit">查询</button>
          <button class="secondary" type="button" data-test="capply-filter-reset" @click="resetFilters">重置</button>
        </div>
              <div class="filters__end">
          <button type="button" v-if="isUser" class="primary" data-test="capply-create-open" @click="openCreate">新建申请</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="capply-page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="capply-page-action">{{ actionText }}</p>

      <div class="table-scroll" tabindex="0">
      <table class="table" data-test="capply-table">
        <thead>
          <tr>
            <th>申请单号</th>
            <th>品目</th>
            <th>数量</th>
            <th>申请人</th>
            <th>实验室</th>
            <th>审核</th>
            <th>执行</th>
            <th>进度</th>
            <th>提交时间</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id" :data-test="'capply-row-' + row.applyNo">
            <td>{{ row.applyNo }}</td>
            <td>
              {{ row.items[0].consumable.name }}
              <span class="muted">（{{ row.items[0].consumable.specification }}）</span>
            </td>
            <td data-test="capply-quantity">{{ row.items[0].appliedQuantity }} {{ row.items[0].consumable.unit }}</td>
            <td>{{ row.applicant.name }}</td>
            <td>{{ row.labNameSnapshot }}</td>
            <td data-test="capply-review-status">{{ REVIEW_LABEL[row.reviewStatus] || row.reviewStatus }}</td>
            <td>{{ row.executionStatus === 'ISSUED' ? '已发放' : '未发放' }}</td>
            <td data-test="capply-progress">{{ PROGRESS_LABEL[row.progress] || row.progress }}</td>
            <td>{{ shortTime(row.submittedAt) }}</td>
            <td class="table__actions">
              <button class="link" data-test="capply-detail" @click="openDetail(row)">详情</button>
              <button
                v-if="canReview(row)"
                class="link"
                data-test="capply-review-open"
                @click="openReview(row)"
              >
                审核
              </button>
              <button
                v-if="canIssue(row)"
                class="link"
                data-test="capply-issue-open"
                @click="openIssue(row)"
              >
                发放
              </button>
              <router-link
                v-if="row.executionStatus === 'ISSUED'"
                class="link"
                :to="{ path: '/stock-issue-orders', query: { q: row.applyNo } }"
                data-test="capply-go-issue"
              >
                查看发放单
              </router-link>
            </td>
          </tr>
          <tr v-if="!rows.length">
            <td colspan="10" class="empty" data-test="capply-empty">
              暂无领用申请；待审核的单据不会伪造审核人或意见。
            </td>
          </tr>
        </tbody>
      </table>
      </div>

      <div class="pager">
        <button class="secondary" :disabled="page <= 1" data-test="capply-prev" @click="reload(page - 1)">上一页</button>
        <span data-test="capply-pageinfo">第 {{ page }} / {{ totalPages || 1 }} 页 · 共 {{ total }} 条</span>
        <button class="secondary" :disabled="page >= totalPages" data-test="capply-next" @click="reload(page + 1)">下一页</button>
      </div>
    </main>

    <div v-if="createDialog" class="mask" @click.self="createDialog = null">
      <div class="dialog" data-test="capply-create-dialog">
        <h3>新建耗材领用申请</h3>
        <ConsumableSelector v-model="createForm.consumableId" test-id="capply-item-select" @select="selectedUnit = $event?.unit || ''" />
        <label class="field">
          <span>数量（{{ selectedUnit || '单位随品目' }}）</span>
          <input v-model.number="createForm.quantity" type="number" min="1" data-test="capply-quantity-input" />
        </label>
        <label class="field">
          <span>领用用途</span>
          <textarea v-model="createForm.purpose" rows="3" data-test="capply-purpose"></textarea>
        </label>
        <p v-if="dialogError" class="banner banner--error" data-test="capply-dialog-error">{{ dialogError }}</p>
        <p class="hint">提交和审核不会预留库存，实际发放时扣减。</p>
        <div class="dialog__actions">
          <button class="secondary" data-test="capply-cancel" @click="createDialog = null">取消</button>
          <button class="primary" data-test="capply-submit" :disabled="submitting" @click="submitCreate">提交申请</button>
        </div>
      </div>
    </div>

    <div v-if="reviewDialog" class="mask" @click.self="reviewDialog = null">
      <div class="dialog" data-test="capply-review-dialog">
        <h3>审核 {{ reviewDialog.applyNo }}</h3>
        <p class="hint">
          {{ reviewDialog.items[0].consumable.name }} × {{ reviewDialog.items[0].appliedQuantity }}
          {{ reviewDialog.items[0].consumable.unit }}
        </p>
        <label class="field">
          <span>结论</span>
          <select v-model="reviewForm.decision" data-test="capply-decision">
            <option value="APPROVED">通过（全额批准）</option>
            <option value="REJECTED">驳回</option>
          </select>
        </label>
        <label class="field">
          <span>审核意见</span>
          <textarea v-model="reviewForm.opinion" rows="3" data-test="capply-review-opinion"></textarea>
        </label>
        <p v-if="dialogError" class="banner banner--error" data-test="capply-dialog-error">{{ dialogError }}</p>
        <p class="hint">审核只给一次结论，不给批准量；通过也不扣库，扣库在发放。</p>
        <div class="dialog__actions">
          <button class="secondary" data-test="capply-cancel" @click="reviewDialog = null">取消</button>
          <button class="primary" data-test="capply-review-submit" :disabled="submitting" @click="submitReview">提交结论</button>
        </div>
      </div>
    </div>

    <div v-if="issueDialog" class="mask" @click.self="issueDialog = null">
      <div class="dialog" data-test="capply-issue-dialog">
        <h3>发放 {{ issueDialog.applyNo }}</h3>
        <p class="hint">
          {{ issueDialog.items[0].consumable.name }} × {{ issueDialog.items[0].appliedQuantity }}
          {{ issueDialog.items[0].consumable.unit }}（按批准量全额发放，数量不可改）
        </p>
        <label class="field">
          <span>发放备注（可空）</span>
          <textarea v-model="issueForm.remark" rows="2" data-test="capply-issue-remark"></textarea>
        </label>
        <p v-if="dialogError" class="banner banner--error" data-test="capply-dialog-error">{{ dialogError }}</p>
        <p class="hint"><template v-if="issueStock">
          当前库存 {{ issueStock.stock }} {{ issueStock.unit }} · 预警阈值 {{ issueStock.warningThreshold }} {{ issueStock.unit }}<br>
          <strong v-if="remaining < 0">库存不足，还差 {{ -remaining }} {{ issueStock.unit }}</strong>
          <template v-else>预计剩余 {{ remaining }} {{ issueStock.unit }}
            <strong v-if="remaining < issueStock.warningThreshold"> · 将低于预警阈值</strong>
          </template><br>
        </template>
        实际发放时会重新核对库存，库存不足时整单不扣减。</p>
        <div class="dialog__actions">
          <button class="secondary" data-test="capply-cancel" @click="issueDialog = null">取消</button>
          <button class="primary" data-test="capply-issue-submit" :disabled="submitting" @click="submitIssue">
            确认发放
          </button>
        </div>
      </div>
    </div>

    <div v-if="detailDialog" class="mask" @click.self="detailDialog = null">
      <div class="dialog dialog--wide" data-test="capply-detail-dialog">
        <h3>{{ detailDialog.applyNo }}</h3>
        <dl class="detail">
          <dt>品目</dt>
          <dd>{{ detailDialog.items[0].consumable.name }}（{{ detailDialog.items[0].consumable.specification }}）</dd>
          <dt>申请量 / 批准量</dt>
          <dd>
            {{ detailDialog.items[0].appliedQuantity }} {{ detailDialog.items[0].consumable.unit }} /
            {{ detailDialog.items[0].approvedQuantity === null ? '未批准' : detailDialog.items[0].approvedQuantity }}
          </dd>
          <dt>用途</dt>
          <dd>{{ detailDialog.purpose }}</dd>
          <dt>申请人 / 实验室</dt>
          <dd>{{ detailDialog.applicant.name }} · {{ detailDialog.labNameSnapshot }}</dd>
          <dt>审核</dt>
          <dd>{{ detailDialog.audit ? (detailDialog.audit.decision === 'APPROVED' ? '已通过' : '已驳回') + ' · ' + detailDialog.audit.opinion + ' · ' + detailDialog.audit.reviewer.name + ' · ' + shortTime(detailDialog.audit.reviewedAt) : '待审核' }}</dd>
          <dt>执行</dt>
          <dd>{{ detailDialog.executionStatus === 'ISSUED' ? '已发放 ' + shortTime(detailDialog.issuedAt) : '未发放' }}</dd>
        </dl>
        <div class="dialog__actions">
          <button class="secondary" data-test="capply-close" @click="detailDialog = null">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { quantityError, textError } from '../utils/formValidation'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import {
  createConsumableApplication,
  getConsumableApplication,
  listConsumableApplications,
  reviewConsumableApplication,
} from '../api/consumableApplications'
import ConsumableSelector from '../components/ConsumableSelector.vue'
import { getConsumable } from '../api/consumables'
import { issueConsumableApplication } from '../api/issueOrders'
import { listLabOptions } from '../api/labs'
import { describeError, errorTextOf } from '../api/errors'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { REVIEW_LABEL, shortTime } from '../utils/format'

const PROGRESS_LABEL = {
  WAIT_REVIEW: '待审核',
  REJECTED: '已驳回',
  WAIT_ISSUE: '待发放',
  ISSUED: '已发放',
}

const route = useRoute()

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
  actionText,
  fail: showError,
  applyPage,
  clearRows,
} = useListPage(20)
const submitting = ref(false)
const labOptions = ref([])

const createDialog = ref(false)
const reviewDialog = ref(null)
const issueDialog = ref(null)
const detailDialog = ref(null)
const dialogError = ref('')

const filters = reactive({ q: '', labId: '', reviewStatus: '', executionStatus: '', progress: '' })
const createForm = reactive({ consumableId: '', quantity: 1, purpose: '' })
const reviewForm = reactive({ decision: 'APPROVED', opinion: '' })
const issueForm = reactive({ remark: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isUser = computed(() => role.value === 'USER')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const selectedUnit = ref('')
const issueStock = ref(null)
const remaining = computed(() => issueStock.value && issueDialog.value
  ? issueStock.value.stock - issueDialog.value.items[0].appliedQuantity : null)

onMounted(async () => {
  // 首页入口带来的筛选先落进 filters 再首次加载；status 是旧链接的别名。
  if (route.query.q) filters.q = String(route.query.q)
  const reviewRaw = route.query.reviewStatus || route.query.status
  if (reviewRaw) filters.reviewStatus = String(reviewRaw)
  await loadLabOptions()
  await reload(1)
})

async function loadLabOptions() {
  try {
    const { data } = await listLabOptions()
    labOptions.value = data.items
  } catch (error) {
    labOptions.value = []
  }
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
    const { data } = await listConsumableApplications({
      page: Math.max(1, target),
      size,
      q: filters.q,
      labId: filters.labId,
      reviewStatus: filters.reviewStatus,
      executionStatus: filters.executionStatus,
      progress: filters.progress,
    })
    applyPage(data, target)
  } catch (error) {
    clearRows()
    showError(error)
  } finally {
    loading.value = false
  }
}

function canReview(row) {
  return isAssetAdmin.value && row.reviewStatus === 'PENDING'
}

function canIssue(row) {
  return isAssetAdmin.value && row.reviewStatus === 'APPROVED' && row.executionStatus === 'NOT_ISSUED'
}

async function openIssue(row) {
  dialogError.value = ''
  issueForm.remark = ''
  issueStock.value = null
  issueDialog.value = row
  try {
    const { data } = await getConsumable(row.items[0].consumable.consumableId)
    if (issueDialog.value?.id === row.id) issueStock.value = data
  } catch {
    // 预览不可用时仍由发放事务校验实时库存。
  }
}

async function submitIssue() {
  dialogError.value = ''
  submitting.value = true
  try {
    const { data } = await issueConsumableApplication(
      issueDialog.value.id,
      { remark: issueForm.remark.trim() || null },
      session.csrfToken,
    )
    issueDialog.value = null
    await reload(page.value)
    actionText.value = '已发放 ' + data.orderNo + '（库存已扣减，可在库存流水中查看）'
  } catch (error) {
    dialogError.value = errorTextOf(error)
  } finally {
    submitting.value = false
  }
}

function openCreate() {
  dialogError.value = ''
  createForm.consumableId = ''
  createForm.quantity = 1
  createForm.purpose = ''
  selectedUnit.value = ''
  createDialog.value = true
}

async function submitCreate() {
  dialogError.value = ''
  if (!createForm.consumableId) {
    dialogError.value = '请先选择品目'
    return
  }
  dialogError.value = quantityError(createForm.quantity) || textError(createForm.purpose, '领用用途')
  if (dialogError.value || submitting.value) return
  submitting.value = true
  try {
    const { data } = await createConsumableApplication(
      {
        consumableId: createForm.consumableId,
        quantity: Number(createForm.quantity),
        purpose: createForm.purpose.trim(),
      },
      session.csrfToken,
    )
    createDialog.value = false
    await reload(1)
    actionText.value = '已提交领用申请 ' + data.applyNo + '（待审核，未扣库）'
  } catch (error) {
    dialogError.value = errorTextOf(error)
  } finally {
    submitting.value = false
  }
}

function openReview(row) {
  dialogError.value = ''
  reviewForm.decision = 'APPROVED'
  reviewForm.opinion = ''
  reviewDialog.value = row
}

async function submitReview() {
  dialogError.value = ''
  dialogError.value = textError(reviewForm.opinion, '审核意见')
  if (dialogError.value || submitting.value) return
  submitting.value = true
  try {
    const { data } = await reviewConsumableApplication(
      reviewDialog.value.id,
      { decision: reviewForm.decision, opinion: reviewForm.opinion.trim() },
      session.csrfToken,
    )
    reviewDialog.value = null
    await reload(page.value)
    actionText.value = data.reviewStatus === 'APPROVED'
      ? '已通过 ' + data.applyNo + '（全额批准，尚未扣库）'
      : '已驳回 ' + data.applyNo
  } catch (error) {
    dialogError.value = errorTextOf(error)
  } finally {
    submitting.value = false
  }
}

async function openDetail(row) {
  detailDialog.value = row
  try {
    const { data } = await getConsumableApplication(row.id)
    detailDialog.value = data
  } catch (error) {
    showError(error)
  }
}
</script>